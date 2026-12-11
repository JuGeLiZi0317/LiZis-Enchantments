package com.lizi.enchantments.event;

import com.lizi.enchantments.attachment.ArrowFlightData;
import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.entity.ThrownPickaxeEntity;
import com.lizi.enchantments.entity.ThrownSwordEntity;
import com.lizi.enchantments.registry.ModAttachments;
import com.lizi.enchantments.registry.ModEnchantments;
import com.lizi.enchantments.util.HomingHelper;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * 「失重箭 (weightless)」与「寻踪箭 (homing)」运行时事件处理器。
 * 复用 ModAttachments.ARROW_FLIGHT_DATA，支持两种附魔在弓/弩上完美共存。
 */
public final class ArrowEnchantmentHandler {
    private ArrowEnchantmentHandler() {
    }

    /**
     * 箭矢加入世界时从发射武器（arrow.getWeaponItem()）读取附魔并初始化飞行附件。
     */
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) {
            return;
        }
        if (!(event.getEntity() instanceof AbstractArrow arrow)
                || arrow instanceof ThrownSwordEntity
                || arrow instanceof ThrownPickaxeEntity) {
            return;
        }

        // 若已携带持久化附件（例如区块重载），仅恢复尚未超时的失重状态
        if (arrow.hasData(ModAttachments.ARROW_FLIGHT_DATA)) {
            ArrowFlightData existing = arrow.getData(ModAttachments.ARROW_FLIGHT_DATA);
            if (existing.isWeightless() && !existing.isGravityRestored() && !existing.isLanded()
                    && LiziEnchantmentsConfig.WEIGHTLESS.isEnabled()) {
                arrow.setNoGravity(true);
            }
            return;
        }

        ItemStack weapon = arrow.getWeaponItem();
        if (weapon == null || weapon.isEmpty()) {
            return;
        }

        boolean weightless = LiziEnchantmentsConfig.WEIGHTLESS.isEnabled()
                && ModEnchantments.getEnchantmentLevel(weapon, ModEnchantments.WEIGHTLESS) > 0;
        int homingLevel = LiziEnchantmentsConfig.HOMING.isEnabled()
                ? ModEnchantments.getEnchantmentLevel(weapon, ModEnchantments.HOMING)
                : 0;
        int rapidBreachLevel = LiziEnchantmentsConfig.RAPID_BREACH.isEnabled()
                ? ModEnchantments.getEnchantmentLevel(weapon, ModEnchantments.RAPID_BREACH)
                : 0;
        int transpositionLevel = LiziEnchantmentsConfig.TRANSPOSITION.isEnabled()
                ? ModEnchantments.getEnchantmentLevel(weapon, ModEnchantments.TRANSPOSITION)
                : 0;
        int discordLevel = LiziEnchantmentsConfig.DISCORD.isEnabled()
                ? ModEnchantments.getEnchantmentLevel(weapon, ModEnchantments.DISCORD)
                : 0;
        int ricochetLevel = LiziEnchantmentsConfig.RICOCHET.isEnabled()
                ? ModEnchantments.getEnchantmentLevel(weapon, ModEnchantments.RICOCHET)
                : 0;
        int remainingBounces = ricochetLevel > 0
                ? LiziEnchantmentsConfig.RICOCHET_BOUNCES_BASE.get()
                        + ricochetLevel * LiziEnchantmentsConfig.RICOCHET_BOUNCES_PER_LEVEL.get()
                : 0;
        int gravityWellLevel = LiziEnchantmentsConfig.GRAVITY_WELL.isEnabled()
                ? ModEnchantments.getEnchantmentLevel(weapon, ModEnchantments.GRAVITY_WELL)
                : 0;
        int boogieLevel = LiziEnchantmentsConfig.BOOGIE.isEnabled()
                ? ModEnchantments.getEnchantmentLevel(weapon, ModEnchantments.BOOGIE)
                : 0;

        if (!weightless
                && homingLevel <= 0
                && rapidBreachLevel <= 0
                && transpositionLevel <= 0
                && discordLevel <= 0
                && remainingBounces <= 0
                && gravityWellLevel <= 0
                && boogieLevel <= 0) {
            return;
        }

        ArrowFlightData data = new ArrowFlightData(
                weightless,
                0,
                false,
                false,
                homingLevel,
                rapidBreachLevel,
                transpositionLevel,
                discordLevel,
                remainingBounces,
                0,
                gravityWellLevel,
                false,
                boogieLevel
        );
        arrow.setData(ModAttachments.ARROW_FLIGHT_DATA, data);
        if (weightless) {
            arrow.setNoGravity(true);
        }
    }

    /**
     * 箭矢命中方块落地时立刻标记 landed 并恢复重力，避免插在方块上的箭在方块被挖掉后悬空。
     */
    public static void onProjectileImpact(ProjectileImpactEvent event) {
        if (event.getProjectile().level().isClientSide()) {
            return;
        }
        if (!(event.getProjectile() instanceof AbstractArrow arrow)
                || arrow instanceof ThrownSwordEntity
                || arrow instanceof ThrownPickaxeEntity) {
            return;
        }
        if (event.getRayTraceResult().getType() != HitResult.Type.BLOCK) {
            return;
        }
        if (!arrow.hasData(ModAttachments.ARROW_FLIGHT_DATA)) {
            return;
        }

        ArrowFlightData data = arrow.getData(ModAttachments.ARROW_FLIGHT_DATA);
        data.setLanded(true);
        if (data.isWeightless() && !data.isGravityRestored()) {
            arrow.setNoGravity(false);
            data.setGravityRestored(true);
        }
    }

    /**
     * 每 Tick 后置更新：处理失重计时恢复重力与寻踪锥形索敌平滑转向。
     */
    public static void onEntityTickPost(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof AbstractArrow arrow)
                || arrow instanceof ThrownSwordEntity
                || arrow instanceof ThrownPickaxeEntity) {
            return;
        }
        if (arrow.level().isClientSide() || !arrow.isAlive() || !arrow.hasData(ModAttachments.ARROW_FLIGHT_DATA)) {
            return;
        }

        ArrowFlightData data = arrow.getData(ModAttachments.ARROW_FLIGHT_DATA);
        if (!data.hasAnyEffect()) {
            return;
        }

        Vec3 velocity = arrow.getDeltaMovement();
        boolean groundedOrStopped = data.isLanded()
                || arrow.onGround()
                || arrow.shakeTime > 0
                || velocity.lengthSqr() < 1.0E-4D;

        if (groundedOrStopped) {
            data.setLanded(true);
            if (data.isWeightless() && !data.isGravityRestored()) {
                arrow.setNoGravity(false);
                data.setGravityRestored(true);
            }
            return;
        }

        int ticks = data.incrementFlightTicks();

        // 1. 失重箭：超时或被配置禁用时恢复重力
        if (data.isWeightless() && !data.isGravityRestored()) {
            int maxTicks = LiziEnchantmentsConfig.WEIGHTLESS_MAX_NO_GRAVITY_TICKS.get();
            if (!LiziEnchantmentsConfig.WEIGHTLESS.isEnabled() || ticks >= maxTicks) {
                arrow.setNoGravity(false);
                data.setGravityRestored(true);
            }
        }

        // 2. 寻踪箭：复用通用 HomingHelper 前方锥形索敌与平滑转向
        int homingLevel = data.getHomingLevel();
        if (homingLevel > 0 && LiziEnchantmentsConfig.HOMING.isEnabled()) {
            HomingHelper.applyHomingSteering(arrow, arrow.getOwner(), null, homingLevel, true);
        }
    }
}
