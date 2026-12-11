package com.lizi.enchantments.event;

import com.lizi.enchantments.attachment.ArrowFlightData;
import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.registry.ModAttachments;
import com.lizi.enchantments.registry.ModEnchantments;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * 破隙（lizi_enchantments:rapid_breach）处理器。
 * 在 LivingIncomingDamageEvent（原版无敌帧判定之前）中检查受击目标的 invulnerableTime，
 * 仅在当前附魔对应的缩短阈值内临时将其压至 10 以放行本次伤害（同时保留受击红闪与后续常规 10 Tick 无敌窗口），
 * 严禁将 invulnerableTime 归零，从根源杜绝火焰/中毒等 DoT 高频跳伤漏洞。
 */
public final class RapidBreachHandler {
    private static final int VANILLA_IMMUNITY_BASE = 10;

    private RapidBreachHandler() {
    }

    public static void onLivingIncomingDamage(LivingIncomingDamageEvent event) {
        if (!LiziEnchantmentsConfig.RAPID_BREACH.isEnabled()) {
            return;
        }

        LivingEntity target = event.getEntity();
        if (target.level().isClientSide() || target.invulnerableTime <= VANILLA_IMMUNITY_BASE) {
            return;
        }

        int level = resolveRapidBreachLevel(event.getSource());
        if (level <= 0) {
            return;
        }

        int ticksReducedPerLevel = LiziEnchantmentsConfig.RAPID_BREACH_TICKS_REDUCED_PER_LEVEL.get();
        int threshold = VANILLA_IMMUNITY_BASE + level * ticksReducedPerLevel;

        // 仅在 [11, threshold] 窗口内放行：将其临时压至 10，使本次伤害正常结算并触发受击红闪
        if (target.invulnerableTime <= threshold) {
            target.invulnerableTime = VANILLA_IMMUNITY_BASE;
        }
    }

    private static int resolveRapidBreachLevel(DamageSource source) {
        Entity direct = source.getDirectEntity();
        if (direct instanceof AbstractArrow arrow) {
            if (arrow.hasData(ModAttachments.ARROW_FLIGHT_DATA)) {
                ArrowFlightData data = arrow.getData(ModAttachments.ARROW_FLIGHT_DATA);
                if (data.getRapidBreachLevel() > 0) {
                    return data.getRapidBreachLevel();
                }
            }
            ItemStack weapon = arrow.getWeaponItem();
            return ModEnchantments.getEnchantmentLevel(weapon, ModEnchantments.RAPID_BREACH);
        }

        // 若通过数据包/配置扩展至近战武器，支持直接近战攻击读取主手附魔
        Entity attacker = source.getEntity();
        if (direct != null && direct == attacker && attacker instanceof LivingEntity livingAttacker) {
            return ModEnchantments.getEnchantmentLevel(livingAttacker.getMainHandItem(), ModEnchantments.RAPID_BREACH);
        }

        return 0;
    }
}
