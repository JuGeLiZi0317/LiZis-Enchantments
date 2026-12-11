package com.lizi.enchantments.event;

import com.lizi.enchantments.attachment.ArrowFlightData;
import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.entity.ThrownPickaxeEntity;
import com.lizi.enchantments.entity.ThrownSwordEntity;
import com.lizi.enchantments.registry.ModAttachments;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;

/**
 * 「跳弹 (lizi_enchantments:ricochet)」运行时事件处理器。
 * 在 ProjectileImpactEvent（HIGH 优先级）拦截命中方块的箭矢：
 * - 按撞击面法线向量计算反射速度并保留 speedRetention；
 * - 沿法线外推 0.12 格防止二次卡墙；
 * - 可选在反射方向锥形视野与无遮挡视线内微吸索敌最近合法目标；
 * - 累计提升箭矢基础伤害，并在跳弹耗尽前阻止 ArrowEnchantmentHandler 与 GravityWellHandler 提前落地/引爆。
 */
public final class RicochetHandler {
    private static final double MIN_BOUNCE_SPEED = 0.15D;

    private RicochetHandler() {
    }

    public static void onProjectileImpact(ProjectileImpactEvent event) {
        if (!(event.getProjectile() instanceof AbstractArrow arrow)
                || arrow instanceof ThrownSwordEntity
                || arrow instanceof ThrownPickaxeEntity) {
            return;
        }
        if (arrow.level().isClientSide() || !(arrow.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (!LiziEnchantmentsConfig.RICOCHET.isEnabled() || !arrow.hasData(ModAttachments.ARROW_FLIGHT_DATA)) {
            return;
        }
        if (!(event.getRayTraceResult() instanceof BlockHitResult blockHit)) {
            return;
        }

        ArrowFlightData data = arrow.getData(ModAttachments.ARROW_FLIGHT_DATA);
        if (data.getRemainingBounces() <= 0) {
            return;
        }

        Vec3 vel = arrow.getDeltaMovement();
        if (vel.lengthSqr() < 1.0E-4D) {
            return;
        }

        Vec3 normal = Vec3.atLowerCornerOf(blockHit.getDirection().getNormal());
        double retention = LiziEnchantmentsConfig.RICOCHET_SPEED_RETENTION.get();
        Vec3 reflected = vel.subtract(normal.scale(2.0D * vel.dot(normal))).scale(retention);
        double reflectedSpeed = reflected.length();
        if (reflectedSpeed < MIN_BOUNCE_SPEED) {
            return;
        }

        // 取消本次插墙撞击，保持箭矢继续飞行
        event.setCanceled(true);

        // 沿法线外推 0.12 格防止下 Tick 原地二次卡死
        Vec3 bouncePos = blockHit.getLocation().add(normal.scale(0.12D));
        arrow.setPos(bouncePos);

        // 反弹微吸索敌：在反射锥形视野且无方块遮挡的范围内偏向最近合法目标
        Vec3 finalVel = reflected;
        double assistRange = LiziEnchantmentsConfig.RICOCHET_ASSIST_RANGE.get();
        if (assistRange > 0.0D) {
            Vec3 reflectedDir = reflected.scale(1.0D / reflectedSpeed);
            LivingEntity assistTarget = findBounceAssistTarget(serverLevel, arrow, bouncePos, reflectedDir, assistRange);
            if (assistTarget != null) {
                Vec3 toTarget = assistTarget.getBoundingBox().getCenter().subtract(bouncePos);
                if (toTarget.lengthSqr() > 1.0E-5D) {
                    Vec3 targetDir = toTarget.normalize();
                    Vec3 blendedDir = reflectedDir.scale(0.20D).add(targetDir.scale(0.80D)).normalize();
                    finalVel = blendedDir.scale(reflectedSpeed);
                }
            }
        }

        data.consumeBounce();
        data.setLanded(false);

        double damageBonus = LiziEnchantmentsConfig.RICOCHET_DAMAGE_BONUS_PER_BOUNCE.get();
        if (damageBonus > 0.0D) {
            arrow.setBaseDamage(arrow.getBaseDamage() * (1.0D + damageBonus));
        }

        arrow.setDeltaMovement(finalVel);
        arrow.hasImpulse = true;
        arrow.hurtMarked = true;
        updateArrowFacing(arrow, finalVel);

        float pitch = Math.min(2.0F, 1.25F + data.getBouncesDone() * 0.12F);
        serverLevel.playSound(null, bouncePos.x, bouncePos.y, bouncePos.z,
                SoundEvents.AMETHYST_BLOCK_HIT, SoundSource.PLAYERS, 0.9F, pitch);
        serverLevel.playSound(null, bouncePos.x, bouncePos.y, bouncePos.z,
                SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.22F, Math.min(2.0F, 1.7F + data.getBouncesDone() * 0.08F));
        serverLevel.sendParticles(ParticleTypes.CRIT, bouncePos.x, bouncePos.y, bouncePos.z,
                10, 0.18D, 0.18D, 0.18D, 0.12D);
    }

    @Nullable
    private static LivingEntity findBounceAssistTarget(
            ServerLevel level,
            AbstractArrow arrow,
            Vec3 origin,
            Vec3 reflectedDir,
            double assistRange
    ) {
        double rangeSqr = assistRange * assistRange;
        double cosLimit = Math.cos(Math.toRadians(LiziEnchantmentsConfig.RICOCHET_ASSIST_CONE_DEGREES.get()));
        Entity owner = arrow.getOwner();
        AABB searchBox = new AABB(origin, origin).inflate(assistRange);

        List<LivingEntity> candidates = level.getEntitiesOfClass(
                LivingEntity.class,
                searchBox,
                candidate -> candidate.distanceToSqr(origin) <= rangeSqr && isValidAssistTarget(owner, candidate)
        );

        LivingEntity best = null;
        double bestDistSqr = Double.MAX_VALUE;
        for (LivingEntity candidate : candidates) {
            Vec3 targetCenter = candidate.getBoundingBox().getCenter();
            Vec3 toTarget = targetCenter.subtract(origin);
            double distSqr = toTarget.lengthSqr();
            if (distSqr < 1.0E-4D || distSqr >= bestDistSqr) {
                continue;
            }
            if (toTarget.normalize().dot(reflectedDir) < cosLimit) {
                continue;
            }

            // 射线检测确认无实心方块遮挡
            HitResult los = level.clip(new ClipContext(
                    origin, targetCenter, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, arrow
            ));
            if (los.getType() != HitResult.Type.MISS) {
                continue;
            }

            bestDistSqr = distSqr;
            best = candidate;
        }
        return best;
    }

    private static boolean isValidAssistTarget(@Nullable Entity owner, LivingEntity candidate) {
        if (!candidate.isAlive() || candidate.isRemoved()) {
            return false;
        }
        if (candidate.isSpectator() || candidate.isInvulnerable() || !candidate.isAttackable()) {
            return false;
        }
        if (candidate instanceof Player player && (player.isCreative() || player.isSpectator())) {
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
        if (LiziEnchantmentsConfig.RICOCHET_HOSTILE_ONLY.get() && !(candidate instanceof Enemy)) {
            return false;
        }
        return true;
    }

    private static void updateArrowFacing(AbstractArrow arrow, Vec3 vel) {
        double horiz = vel.horizontalDistance();
        if (horiz > 1.0E-5D || Math.abs(vel.y) > 1.0E-5D) {
            arrow.setYRot((float) (Mth.atan2(vel.x, vel.z) * Mth.RAD_TO_DEG));
            arrow.setXRot((float) (Mth.atan2(vel.y, horiz) * Mth.RAD_TO_DEG));
            arrow.yRotO = arrow.getYRot();
            arrow.xRotO = arrow.getXRot();
        }
    }
}
