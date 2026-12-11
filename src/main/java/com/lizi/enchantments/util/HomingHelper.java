package com.lizi.enchantments.util;

import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 寻踪（homing）通用前方锥形索敌、友伤过滤与速度向量平滑插值工具。
 * 供「寻踪箭 (AbstractArrow)」与「万象投射 (ThrownBlockEntity / LaunchedMob / PrimedTnt)」共同复用。
 */
public final class HomingHelper {
    private HomingHelper() {
    }

    /**
     * 对飞行中的实体执行一次寻踪转向插值（保持原速率不变）。
     *
     * @param projectile     飞行实体（箭矢、方块、生物或点燃的 TNT）
     * @param owner          发射者实体（可为 null）
     * @param ownerUuid      发射者 UUID（用于 owner 暂未解析时的友伤排除）
     * @param homingLevel    寻踪附魔等级
     * @param updateRotation 是否按新速度同步实体 yaw/pitch 朝向角
     * @return 是否成功锁定目标并调整了速度向量
     */
    public static boolean applyHomingSteering(
            Entity projectile,
            @Nullable Entity owner,
            @Nullable UUID ownerUuid,
            int homingLevel,
            boolean updateRotation
    ) {
        if (homingLevel <= 0 || !LiziEnchantmentsConfig.HOMING.isEnabled()) {
            return false;
        }

        Vec3 velocity = projectile.getDeltaMovement();
        double speed = velocity.length();
        if (speed < 0.05D) {
            return false;
        }

        double range = LiziEnchantmentsConfig.HOMING_SEARCH_RANGE_BASE.get()
                + Math.max(0, homingLevel - 1) * LiziEnchantmentsConfig.HOMING_SEARCH_RANGE_PER_LEVEL.get();
        double turnRate = Mth.clamp(
                LiziEnchantmentsConfig.HOMING_TURN_RATE_BASE.get()
                        + Math.max(0, homingLevel - 1) * LiziEnchantmentsConfig.HOMING_TURN_RATE_PER_LEVEL.get(),
                0.01D,
                1.0D
        );
        double coneAngleDeg = LiziEnchantmentsConfig.HOMING_CONE_ANGLE_DEGREES.get();
        double minCos = Math.cos(Math.toRadians(coneAngleDeg));
        boolean hostileOnly = LiziEnchantmentsConfig.HOMING_HOSTILE_ONLY.get();

        Vec3 currentDir = velocity.scale(1.0D / speed);
        LivingEntity target = findBestTarget(projectile, owner, ownerUuid, currentDir, range, minCos, hostileOnly);
        if (target == null) {
            return false;
        }

        Vec3 targetCenter = target.getBoundingBox().getCenter();
        Vec3 toTarget = targetCenter.subtract(projectile.position());
        double distSqr = toTarget.lengthSqr();
        if (distSqr < 1.0E-6D) {
            return false;
        }

        Vec3 desiredDir = toTarget.scale(1.0D / Math.sqrt(distSqr));
        Vec3 blended = currentDir.scale(1.0D - turnRate).add(desiredDir.scale(turnRate));
        double blendedLen = blended.length();
        if (blendedLen < 1.0E-6D) {
            return false;
        }

        Vec3 newVelocity = blended.scale(speed / blendedLen);
        projectile.setDeltaMovement(newVelocity);

        if (updateRotation) {
            double horizontalDist = newVelocity.horizontalDistance();
            projectile.setYRot((float) (Mth.atan2(newVelocity.x, newVelocity.z) * Mth.RAD_TO_DEG));
            projectile.setXRot((float) (Mth.atan2(newVelocity.y, horizontalDist) * Mth.RAD_TO_DEG));
        }
        projectile.hasImpulse = true;
        projectile.hurtMarked = true;
        return true;
    }

    @Nullable
    private static LivingEntity findBestTarget(
            Entity projectile,
            @Nullable Entity owner,
            @Nullable UUID ownerUuid,
            Vec3 currentDir,
            double range,
            double minCos,
            boolean hostileOnly
    ) {
        Vec3 projectilePos = projectile.position();
        double rangeSqr = range * range;
        AABB searchBox = projectile.getBoundingBox().inflate(range);

        List<LivingEntity> candidates = projectile.level().getEntitiesOfClass(
                LivingEntity.class,
                searchBox,
                candidate -> isValidHomingTarget(projectile, owner, ownerUuid, candidate, hostileOnly)
        );

        LivingEntity bestTarget = null;
        double bestScore = Double.MAX_VALUE;

        for (LivingEntity candidate : candidates) {
            Vec3 targetCenter = candidate.getBoundingBox().getCenter();
            Vec3 toCandidate = targetCenter.subtract(projectilePos);
            double distSqr = toCandidate.lengthSqr();
            if (distSqr > rangeSqr || distSqr < 1.0E-4D) {
                continue;
            }

            double dist = Math.sqrt(distSqr);
            double cosAngle = currentDir.dot(toCandidate.scale(1.0D / dist));
            if (cosAngle < minCos) {
                continue;
            }

            double score = dist * (2.0D - cosAngle);
            if (score < bestScore && projectile.level().clip(new ClipContext(
                    projectilePos,
                    targetCenter,
                    ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE,
                    projectile
            )).getType() == HitResult.Type.MISS) {
                bestScore = score;
                bestTarget = candidate;
            }
        }

        return bestTarget;
    }

    private static boolean isValidHomingTarget(
            Entity projectile,
            @Nullable Entity owner,
            @Nullable UUID ownerUuid,
            LivingEntity candidate,
            boolean hostileOnly
    ) {
        if (candidate == projectile || !candidate.isAlive() || candidate.isRemoved()) {
            return false;
        }
        if (candidate.isSpectator() || candidate.isInvulnerable() || !candidate.isAttackable()) {
            return false;
        }
        if (candidate instanceof Player player && (player.isCreative() || player.isSpectator())) {
            return false;
        }
        if (ownerUuid != null && ownerUuid.equals(candidate.getUUID())) {
            return false;
        }
        if (owner != null) {
            if (candidate == owner || candidate.getUUID().equals(owner.getUUID())) {
                return false;
            }
            if (owner.isAlliedTo(candidate) || candidate.isAlliedTo(owner)) {
                return false;
            }
            if (owner instanceof Player ownerPlayer && candidate instanceof Player targetPlayer
                    && !ownerPlayer.canHarmPlayer(targetPlayer)) {
                return false;
            }
        }
        if (candidate instanceof OwnableEntity ownable && ownable.getOwnerUUID() != null) {
            return false;
        }
        if (hostileOnly && !(candidate instanceof Enemy)) {
            return false;
        }
        return true;
    }
}
