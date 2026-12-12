package com.lizi.enchantments.payload;

import com.lizi.enchantments.entity.ThrownItemPayloadEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;

/**
 * 万象投射（payload_shot）通用物品行为策略接口。
 * 通过有序策略注册表为终局奇物、右键交互物品、刷怪蛋、武器工具与炼金素材提供高内聚的差异化行为。
 */
public interface PayloadItemBehavior {
    /**
     * 判断当前策略是否匹配该物品。
     */
    boolean matches(ItemStack stack);

    /**
     * 发射初速度倍率（默认 1.0，例如金属粒为 1.15）。
     */
    default double launchSpeedMultiplier(ItemStack stack) {
        return 1.0D;
    }

    /**
     * 自定义重力加速度；返回 <= 0 表示使用默认重力（0.05）。例如重核心使用更大重力体现厚重感。
     */
    default double gravityOverride(ItemStack stack) {
        return -1.0D;
    }

    /**
     * 初始方块反弹次数（例如粘液球/岩浆膏为 3）。
     */
    default int initialBounces(ItemStack stack) {
        return 0;
    }

    /**
     * 仅允许主弹道执行（多重射击侧翼直接跳过不生成副弹道），用于刷怪蛋、桶、船、矿车、末地水晶、终局孤品等严防复制的物品。
     */
    default boolean primaryOnlyMultishot(ItemStack stack) {
        return false;
    }

    /**
     * 服务端每 Tick 飞行回调（用于终局物品专属飞行拖尾粒子等表现）。
     */
    default void onFlightTick(ThrownItemPayloadEntity projectile, ServerLevel level, ItemStack stack) {
    }

    /**
     * 命中实体时的处理逻辑；策略需自行决定是否调用 projectile.discard()。
     */
    void onHitEntity(ThrownItemPayloadEntity projectile, ServerLevel level, EntityHitResult hit, ItemStack stack);

    /**
     * 命中方块时的处理逻辑；策略需自行决定是否调用 projectile.discard()（例如弹跳时保留）。
     */
    void onHitBlock(ThrownItemPayloadEntity projectile, ServerLevel level, BlockHitResult hit, ItemStack stack);
}
