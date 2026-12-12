package com.lizi.enchantments.payload;

import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.entity.ThrownItemPayloadEntity;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 万象投射行为策略共用辅助工具：
 * 统一封装世界交互权限检查、友军判定、安全物品返还、武器/工具扣耐久掉落与碎屑粒子。
 */
public final class PayloadHelper {
    private PayloadHelper() {
    }

    /**
     * 校验是否允许执行世界修改交互（受配置开关、主弹道与玩家区域权限三重保护）。
     */
    public static boolean canInteractWorld(
            ThrownItemPayloadEntity projectile,
            ServerLevel level,
            BlockPos pos,
            @Nullable Entity owner
    ) {
        if (!projectile.isPrimary() || !LiziEnchantmentsConfig.PAYLOAD_SHOT_ALLOW_WORLD_INTERACTIONS.get()) {
            return false;
        }
        if (!level.isInWorldBounds(pos)) {
            return false;
        }
        return !(owner instanceof Player player) || level.mayInteract(player, pos);
    }

    /**
     * 校验是否允许破坏性终局爆炸（默认关闭以保护地形，仅造成生物伤害与冲击）。
     */
    public static Level.ExplosionInteraction endgameExplosionMode() {
        return LiziEnchantmentsConfig.PAYLOAD_SHOT_ALLOW_DESTRUCTIVE_ENDGAME_EXPLOSIONS.get()
                ? Level.ExplosionInteraction.TNT
                : Level.ExplosionInteraction.NONE;
    }

    /**
     * 判断目标对发射者而言是否为友方（自身、同队玩家、玩家驯服的宠物）。
     */
    public static boolean isFriendlyTarget(@Nullable Entity owner, Entity target) {
        if (owner == null) {
            return false;
        }
        if (target == owner || target.isAlliedTo(owner)) {
            return true;
        }
        if (target instanceof OwnableEntity ownable && ownable.getOwnerUUID() != null) {
            return owner.getUUID().equals(ownable.getOwnerUUID());
        }
        return target instanceof Player && owner instanceof Player
                && target.level().getServer() != null
                && !target.level().getServer().isPvpAllowed();
    }

    /**
     * 无延迟安全返还单个物品到指定位置（仅主弹道且非创造副本时生效）。
     */
    public static void dropItemSafely(
            ThrownItemPayloadEntity projectile,
            ServerLevel level,
            ItemStack dropStack,
            Vec3 pos
    ) {
        if (!projectile.isPrimary() || projectile.isCreativeCopy() || dropStack.isEmpty()) {
            return;
        }
        ItemEntity itemEntity = new ItemEntity(level, pos.x, pos.y, pos.z, dropStack.copyWithCount(1));
        itemEntity.setNoPickUpDelay();
        itemEntity.setDeltaMovement(0.0D, 0.16D, 0.0D);
        level.addFreshEntity(itemEntity);
    }

    /**
     * 强制返还受保护孤品（即使处于保护模式下也确保非创造主弹道无延迟掉落，绝不静默销毁）。
     */
    public static void dropProtectedRelic(
            ThrownItemPayloadEntity projectile,
            ServerLevel level,
            ItemStack stack,
            Vec3 pos
    ) {
        if (!projectile.isPrimary() || projectile.isCreativeCopy() || stack.isEmpty()) {
            return;
        }
        ItemEntity itemEntity = new ItemEntity(level, pos.x, pos.y, pos.z, stack.copyWithCount(1));
        itemEntity.setNoPickUpDelay();
        itemEntity.setInvulnerable(true);
        itemEntity.setDeltaMovement(0.0D, 0.22D, 0.0D);
        level.addFreshEntity(itemEntity);
    }

    /**
     * 武器/工具命中或落地后的耐久扣减与返还结算：
     * - 仅主弹道、非创造模式、且 dropLaunchedGear == true 时返还；
     * - 扣除指定耐久（自动兼容耐久附魔）；碎裂则播破碎音效与粒子。
     */
    public static void handleToolDurabilityReturn(
            ThrownItemPayloadEntity projectile,
            ServerLevel level,
            ItemStack stack,
            Vec3 pos,
            @Nullable Entity owner,
            int durabilityCost
    ) {
        if (!projectile.isPrimary() || projectile.isCreativeCopy() || !LiziEnchantmentsConfig.PAYLOAD_SHOT_DROP_LAUNCHED_GEAR.get()) {
            spawnItemShatterParticles(level, stack, pos, 10);
            return;
        }

        ItemStack drop = stack.copyWithCount(1);
        if (durabilityCost > 0 && drop.isDamageableItem()) {
            boolean[] broken = {false};
            LivingEntity holder = owner instanceof LivingEntity living ? living : null;
            drop.hurtAndBreak(durabilityCost, level, holder, item -> broken[0] = true);
            if (broken[0] || drop.isEmpty()) {
                level.playSound(null, pos.x, pos.y, pos.z,
                        SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, 1.0F, 1.0F);
                spawnItemShatterParticles(level, stack, pos, 14);
                return;
            }
        }

        if (!drop.isEmpty()) {
            ItemEntity itemEntity = new ItemEntity(level, pos.x, pos.y, pos.z, drop);
            itemEntity.setNoPickUpDelay();
            itemEntity.setDeltaMovement(0.0D, 0.15D, 0.0D);
            level.addFreshEntity(itemEntity);
        }
    }

    public static void spawnItemShatterParticles(ServerLevel level, ItemStack stack, Vec3 pos, int count) {
        if (stack.isEmpty()) {
            return;
        }
        level.sendParticles(
                new ItemParticleOption(ParticleTypes.ITEM, stack),
                pos.x,
                pos.y,
                pos.z,
                count,
                0.2D,
                0.2D,
                0.2D,
                0.15D
        );
    }
}
