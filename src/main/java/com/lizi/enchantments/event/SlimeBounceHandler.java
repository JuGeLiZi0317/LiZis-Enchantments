package com.lizi.enchantments.event;

import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.network.SlimeBouncePayload;
import com.lizi.enchantments.registry.ModEnchantments;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 「弹簧靴 (lizi_enchantments:slime_bounce)」服务端事件处理器（匠魂 2 同款跑图手感）。
 * - 玩家落地免摔伤后，通过 SlimeBouncePayload 交由客户端基于真实水平速度执行弹跳与空中滑翔动量保持；
 * - 非玩家生物仍在服务端直接执行弹跳。
 */
public final class SlimeBounceHandler {
    private SlimeBounceHandler() {
    }

    public static void onLivingFall(LivingFallEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide() || !(entity.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (!LiziEnchantmentsConfig.SLIME_BOUNCE.isEnabled()) {
            return;
        }
        // 未按住潜行才弹跳：按住潜行时让位于安全降落或「天降震荡 (seismic_slam)」
        if (!entity.isAlive() || entity.isSpectator() || entity.isShiftKeyDown()) {
            return;
        }

        ItemStack boots = entity.getItemBySlot(EquipmentSlot.FEET);
        int level = ModEnchantments.getEnchantmentLevel(boots, ModEnchantments.SLIME_BOUNCE);
        if (level <= 0) {
            return;
        }

        double distance = event.getDistance();
        if (distance < LiziEnchantmentsConfig.SLIME_BOUNCE_MIN_FALL_DISTANCE.get()) {
            return;
        }

        double retention = Math.min(
                0.95D,
                LiziEnchantmentsConfig.SLIME_BOUNCE_RETENTION_BASE.get()
                        + (level - 1) * LiziEnchantmentsConfig.SLIME_BOUNCE_RETENTION_PER_LEVEL.get()
        );
        double maxBounceVel = LiziEnchantmentsConfig.SLIME_BOUNCE_MAX_VELOCITY.get();
        double bounceY = Math.min(maxBounceVel, Math.sqrt(distance * 0.145D) * retention);

        double hBoost = LiziEnchantmentsConfig.SLIME_BOUNCE_HORIZONTAL_BOOST_BASE.get()
                + (level - 1) * LiziEnchantmentsConfig.SLIME_BOUNCE_HORIZONTAL_BOOST_PER_LEVEL.get();
        double maxHorizSpeed = LiziEnchantmentsConfig.SLIME_BOUNCE_MAX_HORIZONTAL_SPEED.get();
        double directionalKick = LiziEnchantmentsConfig.SLIME_BOUNCE_DIRECTIONAL_KICK.get();
        boolean preserveAir = LiziEnchantmentsConfig.SLIME_BOUNCE_PRESERVE_AIR_MOMENTUM.get();

        event.setDamageMultiplier(0.0F);

        if (entity instanceof ServerPlayer serverPlayer) {
            // 交由客户端基于未清零的真实水平速度执行弹跳与空中动量保持（不发服务端滞后 motion 覆盖）
            PacketDistributor.sendToPlayer(
                    serverPlayer,
                    new SlimeBouncePayload(bounceY, hBoost, directionalKick, maxHorizSpeed, preserveAir)
            );
        } else {
            Vec3 currentVel = entity.getDeltaMovement();
            double vx = currentVel.x * hBoost;
            double vz = currentVel.z * hBoost;
            double horizSpeed = Math.hypot(vx, vz);
            if (horizSpeed > maxHorizSpeed) {
                double scale = maxHorizSpeed / horizSpeed;
                vx *= scale;
                vz *= scale;
            }
            entity.setDeltaMovement(vx, bounceY, vz);
            entity.hurtMarked = true;
        }

        serverLevel.playSound(null, entity.getX(), entity.getY(), entity.getZ(),
                SoundEvents.SLIME_BLOCK_FALL, SoundSource.PLAYERS, 1.0F, 1.0F);
        serverLevel.playSound(null, entity.getX(), entity.getY(), entity.getZ(),
                SoundEvents.SLIME_JUMP, SoundSource.PLAYERS, 0.8F, 1.15F);
        serverLevel.sendParticles(ParticleTypes.ITEM_SLIME,
                entity.getX(), entity.getY() + 0.1D, entity.getZ(),
                14, 0.35D, 0.08D, 0.35D, 0.12D);
    }
}
