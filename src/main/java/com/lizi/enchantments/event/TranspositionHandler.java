package com.lizi.enchantments.event;

import com.lizi.enchantments.attachment.ArrowFlightData;
import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.entity.ThrownPickaxeEntity;
import com.lizi.enchantments.entity.ThrownSwordEntity;
import com.lizi.enchantments.registry.ModAttachments;
import com.lizi.enchantments.util.LiziEntityHelper;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/**
 * 「移形换影 (lizi_enchantments:transposition)」运行时事件处理器。
 * 监听 LivingDamageEvent.Post：仅在箭矢真正造成有效伤害（未被盾牌完全格挡或无敌免疫）时触发，
 * 执行骑乘解除、防卡墙碰撞箱校验、安全位置互换、发射者摔伤重置及粒子/音效反馈。
 */
public final class TranspositionHandler {
    private static final double[] SAFE_Y_OFFSETS = {0.0D, 0.5D, 1.0D};

    /** 服务端每发射者换位冷却截止时间戳（防止多重射击同 Tick 连续反复横跳） */
    private static final Map<UUID, Long> COOLDOWN_END_TICK = new ConcurrentHashMap<>();

    private TranspositionHandler() {
    }

    public static void onServerStopping(ServerStoppingEvent event) {
        COOLDOWN_END_TICK.clear();
    }

    public static void onLivingDamagePost(LivingDamageEvent.Post event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide() || !(target.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (!LiziEnchantmentsConfig.TRANSPOSITION.isEnabled() || event.getNewDamage() <= 0.0F) {
            return;
        }

        DamageSource source = event.getSource();
        if (!(source.getDirectEntity() instanceof AbstractArrow arrow)
                || arrow instanceof ThrownSwordEntity
                || arrow instanceof ThrownPickaxeEntity) {
            return;
        }
        if (!arrow.hasData(ModAttachments.ARROW_FLIGHT_DATA)) {
            return;
        }

        ArrowFlightData flightData = arrow.getData(ModAttachments.ARROW_FLIGHT_DATA);
        int level = flightData.getTranspositionLevel();
        if (level <= 0) {
            return;
        }

        if (!(arrow.getOwner() instanceof LivingEntity shooter) || shooter == target) {
            return;
        }
        if (!shooter.isAlive() || shooter.isSpectator() || shooter.level() != serverLevel) {
            return;
        }
        if (target.isRemoved() || target.isSpectator() || target.isInvulnerable()) {
            return;
        }
        if (target instanceof Player && !LiziEnchantmentsConfig.TRANSPOSITION_ALLOW_PLAYERS.get()) {
            return;
        }
        if (LiziEntityHelper.isBossOrProtected(target) && !LiziEnchantmentsConfig.TRANSPOSITION_ALLOW_BOSSES.get()) {
            return;
        }

        double maxRange = LiziEnchantmentsConfig.TRANSPOSITION_BASE_MAX_RANGE.get()
                + (level - 1) * LiziEnchantmentsConfig.TRANSPOSITION_RANGE_PER_LEVEL.get();
        if (shooter.distanceToSqr(target) > maxRange * maxRange) {
            return;
        }

        long now = serverLevel.getGameTime();
        if (now < COOLDOWN_END_TICK.getOrDefault(shooter.getUUID(), 0L)) {
            return;
        }

        Vec3 shooterOldPos = shooter.position();
        Vec3 targetOldPos = target.position();

        // 防卡墙校验：确保目标位置（含最多 +1.0 格上移尝试）能安全容纳发射者的碰撞箱
        Vec3 safeShooterDest = findSafeSwapPosition(serverLevel, shooter, targetOldPos);
        if (safeShooterDest == null) {
            if (shooter instanceof ServerPlayer serverPlayer) {
                serverPlayer.displayClientMessage(
                        Component.translatable("message.lizi_enchantments.transposition.blocked"),
                        true
                );
            }
            return;
        }

        // 同样尝试为目标在发射者原位置寻找无碰撞落点，若受限则回退至发射者原坐标
        Vec3 safeTargetDest = findSafeSwapPosition(serverLevel, target, shooterOldPos);
        if (safeTargetDest == null) {
            safeTargetDest = shooterOldPos;
        }

        // 先写入冷却，彻底杜绝同 Tick 多重射击触发二次换位
        COOLDOWN_END_TICK.put(shooter.getUUID(), now + LiziEnchantmentsConfig.TRANSPOSITION_COOLDOWN_TICKS.get());

        // 解除双方骑乘关系
        if (shooter.isPassenger()) {
            shooter.stopRiding();
        }
        if (target.isPassenger()) {
            target.stopRiding();
        }

        spawnSwapEffects(serverLevel, shooterOldPos);
        spawnSwapEffects(serverLevel, targetOldPos);

        // 使用 ServerLevel 签名 teleportTo 同步客户端位置，并仅按配置重置发射者的摔落高度
        shooter.teleportTo(
                serverLevel,
                safeShooterDest.x,
                safeShooterDest.y,
                safeShooterDest.z,
                Set.of(),
                shooter.getYRot(),
                shooter.getXRot()
        );
        target.teleportTo(
                serverLevel,
                safeTargetDest.x,
                safeTargetDest.y,
                safeTargetDest.z,
                Set.of(),
                target.getYRot(),
                target.getXRot()
        );

        if (LiziEnchantmentsConfig.TRANSPOSITION_RESET_SHOOTER_FALL_DISTANCE.get()) {
            shooter.resetFallDistance();
        }

        spawnSwapEffects(serverLevel, safeShooterDest);
        spawnSwapEffects(serverLevel, safeTargetDest);
    }

    /**
     * 在 basePos 处及其上方最多 1 格范围内测试实体碰撞箱，返回首个无方块碰撞的安全落点；若均碰撞则返回 null。
     */
    @Nullable
    private static Vec3 findSafeSwapPosition(ServerLevel level, LivingEntity entity, Vec3 basePos) {
        for (double dy : SAFE_Y_OFFSETS) {
            Vec3 candidate = basePos.add(0.0D, dy, 0.0D);
            AABB candidateBox = entity.getDimensions(entity.getPose()).makeBoundingBox(candidate);
            if (level.noCollision(entity, candidateBox)) {
                return candidate;
            }
        }
        return null;
    }

    private static void spawnSwapEffects(ServerLevel level, Vec3 pos) {
        level.sendParticles(ParticleTypes.PORTAL, pos.x, pos.y + 0.9D, pos.z,
                24, 0.45D, 0.7D, 0.45D, 0.15D);
        level.playSound(null, pos.x, pos.y, pos.z,
                SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.9F, 1.05F);
    }
}
