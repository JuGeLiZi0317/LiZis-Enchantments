package com.lizi.enchantments.event;

import com.lizi.enchantments.attachment.ArrowFlightData;
import com.lizi.enchantments.attachment.DiscordAttachment;
import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.entity.ThrownPickaxeEntity;
import com.lizi.enchantments.entity.ThrownSwordEntity;
import com.lizi.enchantments.registry.ModAttachments;
import com.lizi.enchantments.util.LiziEntityHelper;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * 「离间计 (lizi_enchantments:discord)」运行时事件处理器。
 * - 降低离间箭自身伤害（arrowDamageMultiplier），避免一箭击杀目标；
 * - 命中合法 Mob 后为其附加 DiscordAttachment 并寻找最近同行互相锁定仇恨；
 * - 通过 LivingChangeTargetEvent 阻止受离间怪物在持续期间把仇恨切回玩家，目标死亡后自动续接下一只怪物。
 */
public final class DiscordHandler {
    private DiscordHandler() {
    }

    /**
     * 伤害结算前缩放离间箭伤害，保留目标足够血量参与内讧。
     */
    public static void onLivingDamagePre(LivingDamageEvent.Pre event) {
        if (event.getEntity().level().isClientSide() || !LiziEnchantmentsConfig.DISCORD.isEnabled()) {
            return;
        }
        int discordLevel = getDiscordArrowLevel(event.getSource());
        if (discordLevel <= 0) {
            return;
        }
        double mult = LiziEnchantmentsConfig.DISCORD_ARROW_DAMAGE_MULTIPLIER.get();
        event.setNewDamage((float) (event.getNewDamage() * mult));
    }

    /**
     * 命中后施加离间状态并促成与附近最近合法怪物互殴。
     */
    public static void onLivingDamagePost(LivingDamageEvent.Post event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide() || !(target.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (!LiziEnchantmentsConfig.DISCORD.isEnabled()) {
            return;
        }
        int discordLevel = getDiscordArrowLevel(event.getSource());
        if (discordLevel <= 0) {
            return;
        }
        if (!(target instanceof Mob hitMob) || !isEligibleDiscordMob(hitMob)) {
            return;
        }

        int duration = LiziEnchantmentsConfig.DISCORD_DURATION_BASE_TICKS.get()
                + (discordLevel - 1) * LiziEnchantmentsConfig.DISCORD_DURATION_PER_LEVEL_TICKS.get();
        double searchRadius = LiziEnchantmentsConfig.DISCORD_SEARCH_RADIUS_BASE.get()
                + (discordLevel - 1) * LiziEnchantmentsConfig.DISCORD_SEARCH_RADIUS_PER_LEVEL.get();

        Mob rival = findNearestRival(serverLevel, hitMob, searchRadius);
        DiscordAttachment attachment = new DiscordAttachment(
                duration,
                rival != null ? rival.getUUID() : null,
                searchRadius
        );
        hitMob.setData(ModAttachments.DISCORD_DATA, attachment);

        if (rival != null) {
            engageMutualFight(hitMob, rival);
        }

        serverLevel.sendParticles(ParticleTypes.ANGRY_VILLAGER,
                hitMob.getX(), hitMob.getEyeY() + 0.35D, hitMob.getZ(),
                6, 0.35D, 0.25D, 0.35D, 0.05D);
        serverLevel.playSound(null, hitMob.getX(), hitMob.getY(), hitMob.getZ(),
                SoundEvents.WITCH_CELEBRATE, SoundSource.PLAYERS, 0.7F, 1.35F);
    }

    /**
     * 锁定仇恨防脱靶：受离间期间若强制目标仍存活，阻止怪物把仇恨切回玩家或清空。
     */
    public static void onLivingChangeTarget(LivingChangeTargetEvent event) {
        if (!(event.getEntity() instanceof Mob mob) || mob.level().isClientSide()) {
            return;
        }
        if (!(mob.level() instanceof ServerLevel serverLevel) || !mob.hasData(ModAttachments.DISCORD_DATA)) {
            return;
        }

        DiscordAttachment data = mob.getData(ModAttachments.DISCORD_DATA);
        if (!data.isActive() || !LiziEnchantmentsConfig.DISCORD.isEnabled()) {
            return;
        }

        Mob forcedTarget = resolveLivingMob(serverLevel, data.getForcedTargetUuid());
        if (forcedTarget != null && forcedTarget != mob) {
            if (event.getNewAboutToBeSetTarget() != forcedTarget) {
                event.setNewAboutToBeSetTarget(forcedTarget);
            }
        }
    }

    /**
     * 每 Tick 推进离间倒计时、维持/续接仇恨目标并定期生成愤怒粒子提示。
     */
    public static void onEntityTickPost(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Mob mob) || mob.level().isClientSide()) {
            return;
        }
        if (!(mob.level() instanceof ServerLevel serverLevel) || !mob.hasData(ModAttachments.DISCORD_DATA)) {
            return;
        }
        if (!mob.isAlive() || !LiziEnchantmentsConfig.DISCORD.isEnabled()) {
            mob.removeData(ModAttachments.DISCORD_DATA);
            return;
        }

        DiscordAttachment data = mob.getData(ModAttachments.DISCORD_DATA);
        if (data.decrementRemainingTicks() <= 0) {
            mob.removeData(ModAttachments.DISCORD_DATA);
            return;
        }

        if (mob.tickCount % 10 == 0) {
            serverLevel.sendParticles(ParticleTypes.ANGRY_VILLAGER,
                    mob.getX(), mob.getEyeY() + 0.35D, mob.getZ(),
                    2, 0.25D, 0.15D, 0.25D, 0.02D);
        }

        double maxKeepDist = data.getSearchRadius() * 1.4D;
        Mob forcedTarget = resolveLivingMob(serverLevel, data.getForcedTargetUuid());
        boolean needsNewTarget = forcedTarget == null
                || forcedTarget == mob
                || forcedTarget.distanceToSqr(mob) > maxKeepDist * maxKeepDist;

        if (needsNewTarget) {
            // 每 5 Tick 或当前目标失效时重新搜索最近同行续接互殴
            if (forcedTarget != null || mob.tickCount % 5 == 0) {
                Mob nextRival = findNearestRival(serverLevel, mob, data.getSearchRadius());
                data.setForcedTargetUuid(nextRival != null ? nextRival.getUUID() : null);
                if (nextRival != null) {
                    engageMutualFight(mob, nextRival);
                }
            }
        } else if (mob.getTarget() != forcedTarget) {
            mob.setTarget(forcedTarget);
        }
    }

    private static void engageMutualFight(Mob hitMob, Mob rival) {
        hitMob.setTarget(rival);
        hitMob.setLastHurtByMob(rival);
        LivingEntity rivalTarget = rival.getTarget();
        if (rivalTarget == null || rivalTarget instanceof Player) {
            rival.setTarget(hitMob);
            rival.setLastHurtByMob(hitMob);
        }
    }

    @Nullable
    private static Mob findNearestRival(ServerLevel level, Mob sourceMob, double searchRadius) {
        double radiusSqr = searchRadius * searchRadius;
        AABB box = sourceMob.getBoundingBox().inflate(searchRadius);
        List<Mob> candidates = level.getEntitiesOfClass(
                Mob.class,
                box,
                candidate -> candidate != sourceMob
                        && candidate.distanceToSqr(sourceMob) <= radiusSqr
                        && isEligibleRival(candidate)
        );
        if (candidates.isEmpty()) {
            return null;
        }

        // 优先选择敌对生物 (Enemy)，同类别按距离升序
        candidates.sort(Comparator
                .comparingInt((Mob m) -> m instanceof Enemy ? 0 : 1)
                .thenComparingDouble(m -> m.distanceToSqr(sourceMob)));
        return candidates.get(0);
    }

    private static boolean isEligibleDiscordMob(Mob mob) {
        if (!mob.isAlive() || mob.isRemoved() || mob.isInvulnerable()) {
            return false;
        }
        if (LiziEntityHelper.isBossOrProtected(mob) && !LiziEnchantmentsConfig.DISCORD_ALLOW_BOSSES.get()) {
            return false;
        }
        if (mob instanceof OwnableEntity ownable && ownable.getOwnerUUID() != null) {
            return false;
        }
        return true;
    }

    private static boolean isEligibleRival(Mob candidate) {
        if (!candidate.isAlive() || candidate.isRemoved() || candidate.isInvulnerable() || !candidate.isAttackable()) {
            return false;
        }
        if (candidate instanceof OwnableEntity ownable && ownable.getOwnerUUID() != null) {
            return false;
        }
        return true;
    }

    @Nullable
    private static Mob resolveLivingMob(ServerLevel level, @Nullable UUID uuid) {
        if (uuid == null) {
            return null;
        }
        Entity entity = level.getEntity(uuid);
        return entity instanceof Mob mob && mob.isAlive() && !mob.isRemoved() ? mob : null;
    }

    private static int getDiscordArrowLevel(DamageSource source) {
        if (!(source.getDirectEntity() instanceof AbstractArrow arrow)
                || arrow instanceof ThrownSwordEntity
                || arrow instanceof ThrownPickaxeEntity) {
            return 0;
        }
        if (!arrow.hasData(ModAttachments.ARROW_FLIGHT_DATA)) {
            return 0;
        }
        return arrow.getData(ModAttachments.ARROW_FLIGHT_DATA).getDiscordLevel();
    }
}
