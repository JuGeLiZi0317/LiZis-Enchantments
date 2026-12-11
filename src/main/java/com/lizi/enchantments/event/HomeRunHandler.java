package com.lizi.enchantments.event;

import com.lizi.enchantments.attachment.BowlingMobAttachment;
import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.registry.ModAttachments;
import com.lizi.enchantments.registry.ModEnchantments;
import com.lizi.enchantments.util.LiziEntityHelper;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * 「怪物保龄球 (lizi_enchantments:home_run)」运行时事件处理器。
 * - 近战满蓄力命中目标时将其沿攻击者水平视线高速击飞，并附加 BowlingMobAttachment；
 * - 飞行/滑行期间适度抵消空气与地面阻力，撞击沿途怪物结算动能伤害并按 maxChainDepth 连锁传递击飞；
 * - 高速撞墙时触发额外撞墙重伤与碎屑粒子并结束保龄球状态。
 */
public final class HomeRunHandler {
    private static final int INITIAL_BOWLING_TICKS = 30;
    private static final int CHAIN_BOWLING_TICKS = 22;

    /** 服务端每攻击者击飞冷却截止时间戳 */
    private static final Map<UUID, Long> COOLDOWN_END_TICK = new ConcurrentHashMap<>();

    /** 防止保龄球撞击伤害重入 LivingDamageEvent.Post 触发新一轮挥砍击飞 */
    private static final ThreadLocal<Boolean> BOWLING_DAMAGING = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private HomeRunHandler() {
    }

    public static void onServerStopping(ServerStoppingEvent event) {
        COOLDOWN_END_TICK.clear();
    }

    /**
     * 监听近战有效命中（1.21.1 NeoForge 中 resetAttackStrengthTicker 已移至 attack() 末尾，
     * 因此此处 player.getAttackStrengthScale(0.5F) 返回准确的当前挥砍蓄力值）。
     */
    public static void onLivingDamagePost(LivingDamageEvent.Post event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide() || !(target.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (Boolean.TRUE.equals(BOWLING_DAMAGING.get())
                || !LiziEnchantmentsConfig.HOME_RUN.isEnabled()
                || event.getNewDamage() <= 0.0F) {
            return;
        }

        DamageSource source = event.getSource();
        if (source.getDirectEntity() != source.getEntity() || !(source.getEntity() instanceof LivingEntity attacker)) {
            return;
        }
        if (attacker == target || !isLaunchableTarget(target)) {
            return;
        }

        int level = ModEnchantments.getEnchantmentLevel(attacker.getMainHandItem(), ModEnchantments.HOME_RUN);
        if (level <= 0) {
            return;
        }

        if (attacker instanceof Player player
                && LiziEnchantmentsConfig.HOME_RUN_REQUIRE_FULL_CHARGE.get()
                && player.getAttackStrengthScale(0.5F) < 0.9F) {
            return;
        }

        long now = serverLevel.getGameTime();
        if (now < COOLDOWN_END_TICK.getOrDefault(attacker.getUUID(), 0L)) {
            return;
        }
        int cooldown = LiziEnchantmentsConfig.HOME_RUN_COOLDOWN_TICKS.get();
        if (cooldown > 0) {
            COOLDOWN_END_TICK.put(attacker.getUUID(), now + cooldown);
        }

        // 沿攻击者水平视线方向高速击飞（若垂直俯仰接近正上下则回退至攻击者指向目标的水平向量）
        Vec3 look = attacker.getLookAngle();
        Vec3 launchDir = new Vec3(look.x, 0.0D, look.z);
        if (launchDir.lengthSqr() < 1.0E-4D) {
            Vec3 away = target.position().subtract(attacker.position());
            launchDir = new Vec3(away.x, 0.0D, away.z);
        }
        if (launchDir.lengthSqr() < 1.0E-4D) {
            launchDir = new Vec3(0.0D, 0.0D, 1.0D);
        } else {
            launchDir = launchDir.normalize();
        }

        double speed = LiziEnchantmentsConfig.HOME_RUN_LAUNCH_SPEED_BASE.get()
                + (level - 1) * LiziEnchantmentsConfig.HOME_RUN_LAUNCH_SPEED_PER_LEVEL.get();
        Vec3 launchHoriz = launchDir.scale(speed);
        target.setDeltaMovement(launchHoriz.x, 0.38D, launchHoriz.z);
        target.hurtMarked = true;

        BowlingMobAttachment attachment = new BowlingMobAttachment(
                attacker.getUUID(),
                INITIAL_BOWLING_TICKS,
                level,
                0,
                launchHoriz
        );
        target.setData(ModAttachments.BOWLING_MOB_DATA, attachment);

        serverLevel.playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 1.0F, 0.85F);
        serverLevel.playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.MACE_SMASH_AIR, SoundSource.PLAYERS, 0.85F, 1.25F);
        serverLevel.sendParticles(ParticleTypes.CRIT,
                target.getX(), target.getY() + target.getBbHeight() * 0.5D, target.getZ(),
                12, 0.35D, 0.35D, 0.35D, 0.18D);
    }

    /**
     * 每 Tick 接管飞行中怪物：维持滑行冲力、检测撞墙额外伤害与沿途怪物保龄球连锁碰撞。
     */
    public static void onEntityTickPost(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity mob) || mob.level().isClientSide()) {
            return;
        }
        if (!(mob.level() instanceof ServerLevel serverLevel) || !mob.hasData(ModAttachments.BOWLING_MOB_DATA)) {
            return;
        }
        if (!mob.isAlive() || !LiziEnchantmentsConfig.HOME_RUN.isEnabled()) {
            mob.removeData(ModAttachments.BOWLING_MOB_DATA);
            return;
        }

        BowlingMobAttachment data = mob.getData(ModAttachments.BOWLING_MOB_DATA);
        LivingEntity attacker = resolveLiving(serverLevel, data.getAttackerUuid());

        // 1. 撞墙检测：利用上一 Tick 水平速度判定高速撞墙重击
        double prevHorizSpeed = data.getLastHorizontalVel().horizontalDistance();
        if (mob.horizontalCollision && prevHorizSpeed > 0.6D) {
            double baseImpact = LiziEnchantmentsConfig.HOME_RUN_IMPACT_DAMAGE_BASE.get()
                    + (data.getLevel() - 1) * LiziEnchantmentsConfig.HOME_RUN_IMPACT_DAMAGE_PER_LEVEL.get();
            double speedFactor = Mth.clamp(prevHorizSpeed / 1.5D, 0.6D, 2.0D);
            float wallDamage = (float) (baseImpact
                    * LiziEnchantmentsConfig.HOME_RUN_WALL_SLAM_DAMAGE_MULTIPLIER.get()
                    * speedFactor);
            if (wallDamage > 0.0F) {
                applyBowlingDamage(serverLevel, mob, attacker, wallDamage);
            }
            spawnWallSlamEffects(serverLevel, mob, data.getLastHorizontalVel());
            mob.removeData(ModAttachments.BOWLING_MOB_DATA);
            return;
        }

        if (data.decrementRemainingTicks() <= 0) {
            mob.removeData(ModAttachments.BOWLING_MOB_DATA);
            return;
        }

        // 2. 适度抵消原版水平空气/地面阻力，保持保龄球滑行冲力
        Vec3 currentVel = mob.getDeltaMovement();
        Vec3 retainedHoriz = data.getLastHorizontalVel().scale(0.93D);
        Vec3 currentHoriz = new Vec3(currentVel.x, 0.0D, currentVel.z);
        Vec3 blendedHoriz = currentHoriz.lengthSqr() > retainedHoriz.lengthSqr()
                ? currentHoriz
                : currentHoriz.scale(0.25D).add(retainedHoriz.scale(0.75D));
        double horizSpeed = blendedHoriz.horizontalDistance();

        if (horizSpeed < 0.25D) {
            mob.removeData(ModAttachments.BOWLING_MOB_DATA);
            return;
        }

        mob.setDeltaMovement(blendedHoriz.x, currentVel.y, blendedHoriz.z);
        mob.hurtMarked = true;
        data.setLastHorizontalVel(blendedHoriz);

        // 尾部气浪轨迹粒子
        serverLevel.sendParticles(ParticleTypes.CLOUD,
                mob.getX(), mob.getY() + mob.getBbHeight() * 0.45D, mob.getZ(),
                2, 0.2D, 0.15D, 0.2D, 0.02D);

        // 3. 保龄球沿途碰撞检测与连锁传递
        List<LivingEntity> victims = serverLevel.getEntitiesOfClass(
                LivingEntity.class,
                mob.getBoundingBox().inflate(0.35D),
                candidate -> isValidBowlingVictim(mob, attacker, data, candidate)
        );
        if (victims.isEmpty()) {
            return;
        }

        double baseImpact = LiziEnchantmentsConfig.HOME_RUN_IMPACT_DAMAGE_BASE.get()
                + (data.getLevel() - 1) * LiziEnchantmentsConfig.HOME_RUN_IMPACT_DAMAGE_PER_LEVEL.get();
        double speedFactor = Mth.clamp(horizSpeed / 1.5D, 0.5D, 2.0D);
        float impactDamage = (float) (baseImpact * speedFactor);
        Vec3 forwardDir = blendedHoriz.normalize();
        int maxChainDepth = LiziEnchantmentsConfig.HOME_RUN_MAX_CHAIN_DEPTH.get();

        for (LivingEntity victim : victims) {
            data.getHitEntities().add(victim.getUUID());
            if (impactDamage > 0.0F) {
                applyBowlingDamage(serverLevel, victim, attacker, impactDamage);
            }

            // 同向偏外侧的撞飞向量（速率衰减 25%）
            Vec3 side = victim.position().subtract(mob.position());
            Vec3 sideHoriz = new Vec3(side.x, 0.0D, side.z);
            Vec3 knockDir = sideHoriz.lengthSqr() > 1.0E-4D
                    ? forwardDir.scale(0.65D).add(sideHoriz.normalize().scale(0.35D)).normalize()
                    : forwardDir;
            Vec3 victimHorizVel = knockDir.scale(horizSpeed * 0.75D);
            victim.setDeltaMovement(victimHorizVel.x, 0.34D, victimHorizVel.z);
            victim.hurtMarked = true;

            // 连锁传递（受 maxChainDepth 限制，防止永动机）
            if (data.getChainDepth() < maxChainDepth
                    && victim.isAlive()
                    && isLaunchableTarget(victim)
                    && victimHorizVel.horizontalDistance() >= 0.35D) {
                BowlingMobAttachment chained = new BowlingMobAttachment(
                        data.getAttackerUuid(),
                        CHAIN_BOWLING_TICKS,
                        data.getLevel(),
                        data.getChainDepth() + 1,
                        victimHorizVel
                );
                chained.getHitEntities().add(mob.getUUID());
                chained.getHitEntities().addAll(data.getHitEntities());
                victim.setData(ModAttachments.BOWLING_MOB_DATA, chained);
            }

            serverLevel.playSound(null, victim.getX(), victim.getY(), victim.getZ(),
                    SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 0.85F, 1.15F);
            serverLevel.sendParticles(ParticleTypes.CRIT,
                    victim.getX(), victim.getY() + victim.getBbHeight() * 0.5D, victim.getZ(),
                    8, 0.3D, 0.3D, 0.3D, 0.14D);
        }
    }

    private static void applyBowlingDamage(
            ServerLevel level,
            LivingEntity victim,
            @Nullable LivingEntity attacker,
            float amount
    ) {
        BOWLING_DAMAGING.set(Boolean.TRUE);
        try {
            DamageSource dmgSource;
            if (attacker instanceof Player player) {
                dmgSource = victim.damageSources().playerAttack(player);
            } else if (attacker != null) {
                dmgSource = victim.damageSources().mobAttack(attacker);
            } else {
                dmgSource = victim.damageSources().flyIntoWall();
            }
            victim.hurt(dmgSource, amount);
        } finally {
            BOWLING_DAMAGING.set(Boolean.FALSE);
        }
    }

    private static void spawnWallSlamEffects(ServerLevel level, LivingEntity mob, Vec3 lastHorizVel) {
        level.playSound(null, mob.getX(), mob.getY(), mob.getZ(),
                SoundEvents.MACE_SMASH_GROUND, SoundSource.PLAYERS, 0.8F, 1.15F);

        Vec3 dir = lastHorizVel.lengthSqr() > 1.0E-4D ? lastHorizVel.normalize() : Vec3.ZERO;
        BlockPos wallPos = BlockPos.containing(
                mob.getX() + dir.x * (mob.getBbWidth() * 0.5D + 0.5D),
                mob.getY() + mob.getBbHeight() * 0.5D,
                mob.getZ() + dir.z * (mob.getBbWidth() * 0.5D + 0.5D)
        );
        BlockState wallState = level.getBlockState(wallPos);
        if (!wallState.isAir()) {
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, wallState),
                    mob.getX(), mob.getY() + mob.getBbHeight() * 0.5D, mob.getZ(),
                    16, 0.35D, 0.35D, 0.35D, 0.18D);
        }
        level.sendParticles(ParticleTypes.CRIT,
                mob.getX(), mob.getY() + mob.getBbHeight() * 0.5D, mob.getZ(),
                10, 0.3D, 0.3D, 0.3D, 0.15D);
    }

    private static boolean isLaunchableTarget(LivingEntity target) {
        if (!target.isAlive() || target.isRemoved() || target.isInvulnerable()) {
            return false;
        }
        if (target instanceof Player player && (player.isCreative() || player.isSpectator())) {
            return false;
        }
        if (LiziEntityHelper.isBossOrProtected(target) && !LiziEnchantmentsConfig.HOME_RUN_ALLOW_BOSSES.get()) {
            return false;
        }
        return true;
    }

    private static boolean isValidBowlingVictim(
            LivingEntity bowlingMob,
            @Nullable LivingEntity attacker,
            BowlingMobAttachment data,
            LivingEntity candidate
    ) {
        if (candidate == bowlingMob || !candidate.isAlive() || candidate.isRemoved()) {
            return false;
        }
        if (candidate.isSpectator() || candidate.isInvulnerable() || !candidate.isAttackable()) {
            return false;
        }
        if (candidate instanceof Player targetPlayer && (targetPlayer.isCreative() || targetPlayer.isSpectator())) {
            return false;
        }
        if (data.getHitEntities().contains(candidate.getUUID())) {
            return false;
        }
        if (data.getAttackerUuid() != null && data.getAttackerUuid().equals(candidate.getUUID())) {
            return false;
        }
        if (attacker != null) {
            if (attacker.isAlliedTo(candidate) || candidate.isAlliedTo(attacker)) {
                return false;
            }
            if (attacker instanceof Player atkPlayer && candidate instanceof Player targetPlayer
                    && !atkPlayer.canHarmPlayer(targetPlayer)) {
                return false;
            }
        }
        if (candidate instanceof OwnableEntity ownable && ownable.getOwnerUUID() != null) {
            return false;
        }
        return true;
    }

    @Nullable
    private static LivingEntity resolveLiving(ServerLevel level, @Nullable UUID uuid) {
        if (uuid == null) {
            return null;
        }
        Entity entity = level.getEntity(uuid);
        return entity instanceof LivingEntity living && living.isAlive() ? living : null;
    }
}
