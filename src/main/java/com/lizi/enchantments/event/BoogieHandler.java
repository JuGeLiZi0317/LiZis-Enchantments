package com.lizi.enchantments.event;

import com.lizi.enchantments.attachment.ArrowFlightData;
import com.lizi.enchantments.attachment.BoogieAttachment;
import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.entity.ThrownPickaxeEntity;
import com.lizi.enchantments.entity.ThrownSwordEntity;
import com.lizi.enchantments.registry.ModAttachments;
import com.lizi.enchantments.util.LiziEntityHelper;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * 「强制蹦迪 (lizi_enchantments:boogie)」运行时事件处理器。
 * - 降低蹦迪箭自身伤害，命中合法目标后附加 BoogieAttachment；
 * - 持续期间高频原地蹦跳、高速旋转、清空仇恨与导航、强制打断苦力怕自爆读条，并生成彩色音符粒子与节拍音效；
 * - 通过 LivingChangeTargetEvent 禁止蹦迪中的怪物重新锁定攻击目标。
 */
public final class BoogieHandler {
    /** 五声音阶半音偏移，使蹦迪音效呈现轻快律动而非刺耳杂音 */
    private static final int[] DISCO_NOTES = {0, 2, 4, 7, 9, 12, 14, 16, 19};

    private BoogieHandler() {
    }

    public static void onLivingDamagePre(LivingDamageEvent.Pre event) {
        if (event.getEntity().level().isClientSide() || !LiziEnchantmentsConfig.BOOGIE.isEnabled()) {
            return;
        }
        int level = getBoogieArrowLevel(event.getSource());
        if (level <= 0) {
            return;
        }
        double mult = LiziEnchantmentsConfig.BOOGIE_ARROW_DAMAGE_MULTIPLIER.get();
        event.setNewDamage((float) (event.getNewDamage() * mult));
    }

    public static void onLivingDamagePost(LivingDamageEvent.Post event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide() || !(target.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (!LiziEnchantmentsConfig.BOOGIE.isEnabled()) {
            return;
        }
        int level = getBoogieArrowLevel(event.getSource());
        if (level <= 0 || !isEligibleBoogieTarget(target)) {
            return;
        }

        int duration = LiziEnchantmentsConfig.BOOGIE_DURATION_BASE_TICKS.get()
                + (level - 1) * LiziEnchantmentsConfig.BOOGIE_DURATION_PER_LEVEL_TICKS.get();
        target.setData(ModAttachments.BOOGIE_DATA, new BoogieAttachment(duration, 0));

        // 立刻打断苦力怕自爆与怪物仇恨/导航
        if (target instanceof Creeper creeper) {
            creeper.setSwellDir(-1);
        }
        if (target instanceof Mob mob) {
            mob.setTarget(null);
            mob.getNavigation().stop();
        }

        spawnDiscoNoteParticle(serverLevel, target);
        serverLevel.playSound(null, target.getX(), target.getY(), target.getZ(),
                SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.PLAYERS, 0.9F, 1.4F);
    }

    /**
     * 处于蹦迪状态的 Mob 禁止重新锁定攻击目标，确保期间完全无法攻击或射箭。
     */
    public static void onLivingChangeTarget(LivingChangeTargetEvent event) {
        if (!(event.getEntity() instanceof Mob mob) || mob.level().isClientSide()) {
            return;
        }
        if (!mob.hasData(ModAttachments.BOOGIE_DATA) || !LiziEnchantmentsConfig.BOOGIE.isEnabled()) {
            return;
        }
        BoogieAttachment data = mob.getData(ModAttachments.BOOGIE_DATA);
        if (data.isActive() && event.getNewAboutToBeSetTarget() != null) {
            event.setNewAboutToBeSetTarget(null);
        }
    }

    public static void onEntityTickPost(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity entity) || entity.level().isClientSide()) {
            return;
        }
        if (!(entity.level() instanceof ServerLevel serverLevel) || !entity.hasData(ModAttachments.BOOGIE_DATA)) {
            return;
        }
        if (!entity.isAlive() || !LiziEnchantmentsConfig.BOOGIE.isEnabled()) {
            entity.removeData(ModAttachments.BOOGIE_DATA);
            return;
        }

        BoogieAttachment data = entity.getData(ModAttachments.BOOGIE_DATA);
        if (data.tickAndDecrement() <= 0) {
            entity.removeData(ModAttachments.BOOGIE_DATA);
            return;
        }

        int elapsed = data.getElapsedTicks();

        // 1. 高频原地蹦跳（每约 6 Tick 落地即起跳，同时抑制水平乱跑）
        Vec3 vel = entity.getDeltaMovement();
        if (entity.onGround() && elapsed % 6 == 0) {
            entity.setDeltaMovement(vel.x * 0.25D, 0.42D, vel.z * 0.25D);
            entity.hurtMarked = true;
        } else {
            entity.setDeltaMovement(vel.x * 0.55D, vel.y, vel.z * 0.55D);
            if (entity instanceof Player) {
                entity.hurtMarked = true;
            }
        }

        // 2. 高速自转（同步身体与头部朝向）
        float nextYaw = Mth.wrapDegrees(entity.getYRot() + 24.0F);
        entity.setYRot(nextYaw);
        entity.setYHeadRot(nextYaw);
        entity.setYBodyRot(nextYaw);

        // 3. 持续打断苦力怕自爆与怪物攻击/移动
        if (entity instanceof Creeper creeper) {
            creeper.setSwellDir(-1);
        }
        if (entity instanceof Mob mob) {
            if (mob.getTarget() != null) {
                mob.setTarget(null);
            }
            mob.getNavigation().stop();
        }

        // 4. 每 4 Tick 生成彩色音符粒子，每 8 Tick 播放五声音阶节拍音效
        if (elapsed % 4 == 0) {
            spawnDiscoNoteParticle(serverLevel, entity);
        }
        if (elapsed % 8 == 0) {
            int note = DISCO_NOTES[serverLevel.random.nextInt(DISCO_NOTES.length)];
            float pitch = (float) Math.pow(2.0D, (note - 12.0D) / 12.0D);
            SoundEvent beatSound = (elapsed % 16 == 0)
                    ? SoundEvents.NOTE_BLOCK_BASS.value()
                    : SoundEvents.NOTE_BLOCK_PLING.value();
            serverLevel.playSound(null, entity.getX(), entity.getY(), entity.getZ(),
                    beatSound, SoundSource.PLAYERS, 0.75F, pitch);
        }
    }

    private static void spawnDiscoNoteParticle(ServerLevel level, LivingEntity entity) {
        double colorParam = level.random.nextInt(25) / 24.0D;
        double ox = (level.random.nextDouble() - 0.5D) * 0.7D;
        double oz = (level.random.nextDouble() - 0.5D) * 0.7D;
        // 原版 NoteBlock 约定：count=0 时 xDist 作为音符粒子颜色参数传入 (0.0..1.0)
        level.sendParticles(
                ParticleTypes.NOTE,
                entity.getX() + ox,
                entity.getEyeY() + 0.45D,
                entity.getZ() + oz,
                0,
                colorParam,
                0.0D,
                0.0D,
                1.0D
        );
    }

    private static boolean isEligibleBoogieTarget(LivingEntity target) {
        if (!target.isAlive() || target.isRemoved() || target.isInvulnerable() || target.isSpectator()) {
            return false;
        }
        if (target instanceof Player player) {
            return LiziEnchantmentsConfig.BOOGIE_ALLOW_PLAYERS.get()
                    && !player.isCreative()
                    && !player.isSpectator();
        }
        if (!(target instanceof Mob)) {
            return false;
        }
        if (LiziEntityHelper.isBossOrProtected(target) && !LiziEnchantmentsConfig.BOOGIE_ALLOW_BOSSES.get()) {
            return false;
        }
        return true;
    }

    private static int getBoogieArrowLevel(DamageSource source) {
        if (!(source.getDirectEntity() instanceof AbstractArrow arrow)
                || arrow instanceof ThrownSwordEntity
                || arrow instanceof ThrownPickaxeEntity) {
            return 0;
        }
        if (!arrow.hasData(ModAttachments.ARROW_FLIGHT_DATA)) {
            return 0;
        }
        return arrow.getData(ModAttachments.ARROW_FLIGHT_DATA).getBoogieLevel();
    }
}
