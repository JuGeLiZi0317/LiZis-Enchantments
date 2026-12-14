package com.lizi.enchantments.api;

import com.lizi.enchantments.util.HomingHelper;
import com.lizi.enchantments.util.LiziEntityHelper;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 通用战斗保护、防卡墙安全传送与弹道寻踪公共 API（双端/服务端安全）。
 * <p>
 * 附属模组可直接复用本体维护的全局 Boss/准 Boss 保护名单、友军过滤、
 * 安全防卡墙传送与平滑锥形弹道转向逻辑，保证系列模组行为统一且遵循玩家在本体中的平衡配置。
 */
public final class LiziCombatApi {
    private static final double[] SAFE_TELEPORT_Y_OFFSETS = {0.0D, 0.25D, 0.5D, 0.75D, 1.0D};

    private LiziCombatApi() {
    }

    /**
     * 判断目标实体是否属于 Boss 或受本体全局保护的高阶生物。
     * <p>
     * 当目标命中 NeoForge {@code #c:bosses} 标签，或其注册 ID 位于本体配置
     * {@code general.globalBossLikeEntities}（默认包含监守者与远古守卫者）中时返回 {@code true}。
     *
     * @param target 待判定生物
     * @return 若为 Boss 或受保护准 Boss 返回 {@code true}
     */
    public static boolean isBossOrProtected(@Nullable LivingEntity target) {
        return LiziEntityHelper.isBossOrProtected(target);
    }

    /**
     * 判断指定实体类型是否属于 Boss 或受本体全局保护的高阶生物类型。
     *
     * @param entityType 待判定实体类型
     * @return 若为 Boss 或受保护准 Boss 类型返回 {@code true}
     */
    public static boolean isBossOrProtected(@Nullable EntityType<?> entityType) {
        return LiziEntityHelper.isBossOrProtected(entityType);
    }

    /**
     * 统一友军与不可攻击目标过滤（排除自身、死亡/无敌/旁观/创造玩家、同队实体、PvP 不可伤害玩家及玩家驯服宠物）。
     *
     * @param attacker  发起攻击或技能的实体（可为 {@code null}）
     * @param candidate 待检测候选生物
     * @return 若该目标为合法敌对/可攻击对象返回 {@code true}，若应排除保护则返回 {@code false}
     */
    public static boolean isValidCombatTarget(@Nullable Entity attacker, @Nullable LivingEntity candidate) {
        if (candidate == null || candidate == attacker || !candidate.isAlive() || candidate.isRemoved()) {
            return false;
        }
        if (candidate.isSpectator() || candidate.isInvulnerable() || !candidate.isAttackable()) {
            return false;
        }
        if (candidate instanceof Player targetPlayer && (targetPlayer.isCreative() || targetPlayer.isSpectator())) {
            return false;
        }
        if (attacker != null) {
            if (attacker.isAlliedTo(candidate) || candidate.isAlliedTo(attacker)) {
                return false;
            }
            if (attacker instanceof Player atkPlayer && candidate instanceof Player tgtPlayer
                    && !atkPlayer.canHarmPlayer(tgtPlayer)) {
                return false;
            }
            if (candidate instanceof OwnableEntity ownable) {
                UUID ownerId = ownable.getOwnerUUID();
                if (ownerId != null && (ownerId.equals(attacker.getUUID()) || attacker instanceof Player)) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * 在 {@code basePos} 及其上方最多 {@code +1.0} 格范围内检测实体碰撞箱，寻找首个无方块碰撞的安全落点。
     * 可有效避免将玩家传送到矮小生物位置时头部卡入天花板窒息。
     *
     * @param level   目标服务端维度
     * @param entity  待传送的生物
     * @param basePos 期望落点坐标
     * @return 首个无碰撞的安全坐标；若全部候选高度均发生方块碰撞则返回 {@code null}
     */
    @Nullable
    public static Vec3 findSafeTeleportPosition(ServerLevel level, LivingEntity entity, Vec3 basePos) {
        if (level == null || entity == null || basePos == null) {
            return null;
        }
        for (double dy : SAFE_TELEPORT_Y_OFFSETS) {
            Vec3 candidate = basePos.add(0.0D, dy, 0.0D);
            AABB candidateBox = entity.getDimensions(entity.getPose()).makeBoundingBox(candidate);
            if (level.noCollision(entity, candidateBox)) {
                return candidate;
            }
        }
        return null;
    }

    /**
     * 执行带防卡墙校验的服务端权威传送（自动解除骑乘并通过 {@code ServerLevel} 签名同步客户端）。
     *
     * @param level             目标服务端维度
     * @param entity            待传送生物
     * @param targetPos         期望落点坐标
     * @param resetFallDistance 传送成功后是否重置摔落高度
     * @return 若找到无碰撞落点并成功完成传送返回 {@code true}；若空间不足取消传送返回 {@code false}
     */
    public static boolean safeTeleport(
            ServerLevel level,
            LivingEntity entity,
            Vec3 targetPos,
            boolean resetFallDistance
    ) {
        Vec3 safeDest = findSafeTeleportPosition(level, entity, targetPos);
        if (safeDest == null) {
            return false;
        }
        if (entity.isPassenger()) {
            entity.stopRiding();
        }
        entity.teleportTo(
                level,
                safeDest.x,
                safeDest.y,
                safeDest.z,
                Set.of(),
                entity.getYRot(),
                entity.getXRot()
        );
        if (resetFallDistance) {
            entity.resetFallDistance();
        }
        return true;
    }

    /**
     * 对飞行中的任意投射物执行本体的前方锥形平滑寻踪转向（复用 {@code homing} 附魔配置参数并保持原速率不变）。
     * 建议仅在服务端 {@code EntityTickEvent.Post} 或实体 {@code tick()} 中调用。
     *
     * @param projectile     待转向的投射物实体
     * @param owner          发射者实体（可为 {@code null}）
     * @param ownerUuid      发射者 UUID（可选，供发射者离线/跨区块兜底排除）
     * @param homingLevel    等效寻踪等级（须 {@code >= 1}）
     * @param updateRotation 是否同步更新实体的 {@code yRot / xRot} 朝向
     * @return 本刻是否锁定目标并完成了速度矢量修正
     */
    public static boolean applyHomingSteering(
            Entity projectile,
            @Nullable Entity owner,
            @Nullable UUID ownerUuid,
            int homingLevel,
            boolean updateRotation
    ) {
        if (projectile == null || projectile.level().isClientSide() || homingLevel <= 0) {
            return false;
        }
        return HomingHelper.applyHomingSteering(projectile, owner, ownerUuid, homingLevel, updateRotation);
    }
}
