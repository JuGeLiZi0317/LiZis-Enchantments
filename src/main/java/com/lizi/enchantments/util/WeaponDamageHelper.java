package com.lizi.enchantments.util;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;

/**
 * 计算任意武器/工具（剑、镐及模组武器）在主手槽位上的真实基础攻击面板伤害。
 * 遵循原版属性管线：基础空手攻击 1.0 + ADD_VALUE -> ADD_MULTIPLIED_BASE -> ADD_MULTIPLIED_TOTAL。
 */
public final class WeaponDamageHelper {
    private WeaponDamageHelper() {
    }

    public static float computeBaseAttackDamage(ItemStack stack) {
        double addBase = 1.0D;
        double addMultipliedBase = 0.0D;
        double multiplyTotal = 1.0D;

        if (stack != null && !stack.isEmpty()) {
            double[] accum = new double[]{addBase, addMultipliedBase, multiplyTotal};
            stack.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
                if (attribute.equals(Attributes.ATTACK_DAMAGE)) {
                    AttributeModifier.Operation op = modifier.operation();
                    if (op == AttributeModifier.Operation.ADD_VALUE) {
                        accum[0] += modifier.amount();
                    } else if (op == AttributeModifier.Operation.ADD_MULTIPLIED_BASE) {
                        accum[1] += modifier.amount();
                    } else if (op == AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL) {
                        accum[2] *= (1.0D + modifier.amount());
                    }
                }
            });
            addBase = accum[0];
            addMultipliedBase = accum[1];
            multiplyTotal = accum[2];
        }

        double result = (addBase + addBase * addMultipliedBase) * multiplyTotal;
        return (float) Math.max(1.0D, result);
    }
}
