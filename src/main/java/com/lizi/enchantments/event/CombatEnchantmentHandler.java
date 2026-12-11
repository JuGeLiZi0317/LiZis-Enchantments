package com.lizi.enchantments.event;

import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.registry.ModEnchantments;
import com.lizi.enchantments.util.LiziEntityHelper;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

/**
 * 破甲（lizi_enchantments:armor_piercing）与斩杀（lizi_enchantments:execution）处理器。
 * - 破甲：在 LivingDamageEvent.Pre（NORMAL 优先级）通过 DamageContainer.getReduction(ARMOR)
 *   按比例返还被护甲减免的伤害，在单次伤害管线内精准穿甲，不二次调用 hurt()。
 * - 斩杀：在 LivingDamageEvent.Pre（LOW 优先级，破甲结算之后）判定受击后剩余血量是否低于阈值，
 *   通过抬高本次伤害完成必杀（禁止调用 target.kill()），完整保留击杀归属、经验、抢夺与斩首掉落。
 */
public final class CombatEnchantmentHandler {
    private CombatEnchantmentHandler() {
    }

    /**
     * 破甲结算（NORMAL 优先级）。
     */
    public static void onArmorPiercingPre(LivingDamageEvent.Pre event) {
        if (!LiziEnchantmentsConfig.ARMOR_PIERCING.isEnabled()) {
            return;
        }

        LivingEntity target = event.getEntity();
        if (target.level().isClientSide()) {
            return;
        }

        ItemStack weapon = resolveCombatWeapon(event.getSource());
        int level = ModEnchantments.getEnchantmentLevel(weapon, ModEnchantments.ARMOR_PIERCING);
        if (level <= 0) {
            return;
        }

        float armorReduction = event.getContainer().getReduction(DamageContainer.Reduction.ARMOR);
        if (armorReduction <= 0.0F) {
            return;
        }

        double ratio = Math.min(
                level * LiziEnchantmentsConfig.ARMOR_PIERCING_RATIO_PER_LEVEL.get(),
                LiziEnchantmentsConfig.ARMOR_PIERCING_MAX_RATIO.get()
        );
        if (ratio <= 0.0D) {
            return;
        }

        float piercedBonus = (float) (armorReduction * ratio);
        if (piercedBonus > 0.0F) {
            event.setNewDamage(event.getNewDamage() + piercedBonus);
        }
    }

    /**
     * 斩杀结算（LOW 优先级，在破甲等增伤逻辑之后执行）。
     */
    public static void onExecutionPre(LivingDamageEvent.Pre event) {
        if (!LiziEnchantmentsConfig.EXECUTION.isEnabled()) {
            return;
        }

        LivingEntity target = event.getEntity();
        if (target.level().isClientSide() || !target.isAlive() || target.isInvulnerable()) {
            return;
        }
        if (target instanceof Player player && (player.isCreative() || player.isSpectator())) {
            return;
        }

        boolean isBoss = LiziEntityHelper.isBossOrProtected(target);
        if (isBoss && !LiziEnchantmentsConfig.EXECUTION_ALLOW_BOSSES.get()) {
            return;
        }

        ItemStack weapon = resolveCombatWeapon(event.getSource());
        int level = ModEnchantments.getEnchantmentLevel(weapon, ModEnchantments.EXECUTION);
        if (level <= 0) {
            return;
        }

        float currentDamage = event.getNewDamage();
        if (currentDamage <= 0.0F) {
            return;
        }

        double threshold = level * LiziEnchantmentsConfig.EXECUTION_THRESHOLD_PER_LEVEL.get();
        if (isBoss) {
            threshold *= LiziEnchantmentsConfig.EXECUTION_BOSS_THRESHOLD_MULTIPLIER.get();
        }

        float remainingHealth = target.getHealth() - currentDamage;
        float thresholdHealth = (float) (target.getMaxHealth() * threshold);

        // 仅当目标在本次伤害后处于斩杀线内时触发；通过抬高伤害确保击杀归属、经验与掉落正常生效
        if (remainingHealth <= thresholdHealth) {
            float lethalDamage = Math.max(currentDamage, target.getHealth() + target.getAbsorptionAmount() + 1000.0F);
            event.setNewDamage(lethalDamage);
            spawnExecutionFeedback(target);
        }
    }

    private static void spawnExecutionFeedback(LivingEntity target) {
        if (!(target.level() instanceof ServerLevel serverLevel)) {
            return;
        }

        double cx = target.getX();
        double cy = target.getY() + target.getBbHeight() * 0.55D;
        double cz = target.getZ();
        double ringRadius = Math.max(0.65D, target.getBbWidth() * 0.75D);

        int count = 14;
        for (int i = 0; i < count; i++) {
            double angle = (Math.PI * 2.0D * i) / count;
            double px = cx + Math.cos(angle) * ringRadius;
            double pz = cz + Math.sin(angle) * ringRadius;
            serverLevel.sendParticles(ParticleTypes.CRIT, px, cy, pz, 1, 0.05D, 0.08D, 0.05D, 0.12D);
        }
        serverLevel.sendParticles(ParticleTypes.SWEEP_ATTACK, cx, cy, cz, 2, 0.2D, 0.15D, 0.2D, 0.0D);
        serverLevel.playSound(null, cx, cy, cz, SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.0F, 0.85F);
        serverLevel.playSound(null, cx, cy, cz, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.9F, 1.25F);
    }

    private static ItemStack resolveCombatWeapon(DamageSource source) {
        Entity direct = source.getDirectEntity();
        if (direct instanceof AbstractArrow arrow) {
            return arrow.getWeaponItem();
        }
        Entity attacker = source.getEntity();
        if (direct != null && direct == attacker && attacker instanceof LivingEntity livingAttacker) {
            return livingAttacker.getMainHandItem();
        }
        return ItemStack.EMPTY;
    }
}
