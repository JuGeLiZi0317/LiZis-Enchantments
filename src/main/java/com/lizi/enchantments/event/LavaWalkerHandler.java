package com.lizi.enchantments.event;

import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.registry.ModBlocks;
import com.lizi.enchantments.registry.ModEnchantments;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * 熔岩行者（lizi_enchantments:lava_walker）处理器：
 * - 穿戴带 lava_walker 靴子的实体在地面移动导致方块坐标变化时，
 *   将脚下圆形半径内的岩浆源方块（绝不转换流动岩浆）凝结为 CrackedMagmaBlock。
 * - 在 LivingIncomingDamageEvent 中免疫穿戴该靴子时来自 DamageTypes.HOT_FLOOR 的烫伤伤害。
 * - 在实体离开世界或停服时及时清理坐标缓存，避免内存泄漏。
 */
public final class LavaWalkerHandler {
    private static final int MAX_FREEZE_RADIUS = 16;
    private static final Map<UUID, BlockPos> LAST_BLOCK_POSITIONS = new ConcurrentHashMap<>();

    private LavaWalkerHandler() {
    }

    public static boolean hasActiveLavaWalkerBoots(LivingEntity entity) {
        if (!LiziEnchantmentsConfig.LAVA_WALKER.isEnabled()) {
            return false;
        }
        ItemStack boots = entity.getItemBySlot(EquipmentSlot.FEET);
        return ModEnchantments.getEnchantmentLevel(boots, ModEnchantments.LAVA_WALKER) > 0;
    }

    public static void onLivingIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity().level().isClientSide()) {
            return;
        }
        if (event.getSource().is(DamageTypes.HOT_FLOOR) && hasActiveLavaWalkerBoots(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    public static void onEntityTickPost(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity entity) || entity.level().isClientSide()) {
            return;
        }
        if (!entity.isAlive() || !entity.onGround()) {
            return;
        }
        if (!LiziEnchantmentsConfig.LAVA_WALKER.isEnabled()) {
            LAST_BLOCK_POSITIONS.remove(entity.getUUID());
            return;
        }

        ItemStack boots = entity.getItemBySlot(EquipmentSlot.FEET);
        int level = ModEnchantments.getEnchantmentLevel(boots, ModEnchantments.LAVA_WALKER);
        if (level <= 0) {
            LAST_BLOCK_POSITIONS.remove(entity.getUUID());
            return;
        }

        BlockPos currentPos = entity.blockPosition();
        BlockPos previousPos = LAST_BLOCK_POSITIONS.get(entity.getUUID());
        if (currentPos.equals(previousPos)) {
            return;
        }
        LAST_BLOCK_POSITIONS.put(entity.getUUID(), currentPos.immutable());

        int radius = Math.min(
                MAX_FREEZE_RADIUS,
                LiziEnchantmentsConfig.LAVA_WALKER_BASE_RADIUS.get()
                        + level * LiziEnchantmentsConfig.LAVA_WALKER_RADIUS_PER_LEVEL.get()
        );
        freezeNearbyLavaSources(entity.level(), currentPos, radius);
    }

    private static void freezeNearbyLavaSources(Level level, BlockPos center, int radius) {
        BlockState crackedMagma = ModBlocks.CRACKED_MAGMA.get().defaultBlockState();
        BlockPos.MutableBlockPos lavaPos = new BlockPos.MutableBlockPos();
        BlockPos.MutableBlockPos abovePos = new BlockPos.MutableBlockPos();
        int radiusSqr = radius * radius;

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (dx * dx + dz * dz > radiusSqr) {
                    continue;
                }

                lavaPos.set(center.getX() + dx, center.getY() - 1, center.getZ() + dz);
                if (!level.isInWorldBounds(lavaPos)) {
                    continue;
                }

                abovePos.set(lavaPos.getX(), lavaPos.getY() + 1, lavaPos.getZ());
                if (!level.getBlockState(abovePos).isAir()) {
                    continue;
                }

                BlockState currentState = level.getBlockState(lavaPos);
                if (!currentState.is(Blocks.LAVA)) {
                    continue;
                }

                FluidState fluidState = currentState.getFluidState();
                // 严格仅凝结岩浆源方块，绝不转换流动岩浆
                if (!fluidState.is(FluidTags.LAVA) || !fluidState.isSource()) {
                    continue;
                }

                if (!level.isUnobstructed(crackedMagma, lavaPos, CollisionContext.empty())) {
                    continue;
                }

                level.setBlock(lavaPos, crackedMagma, Block.UPDATE_ALL);
            }
        }
    }

    public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
        if (!event.getLevel().isClientSide()) {
            LAST_BLOCK_POSITIONS.remove(event.getEntity().getUUID());
        }
    }

    public static void onServerStopping(ServerStoppingEvent event) {
        LAST_BLOCK_POSITIONS.clear();
    }
}
