package com.lizi.enchantments.mixin;

import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.registry.ModEnchantments;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 极简 Mixin：为附带「投掷之刃 (blade_throw)」、「剑仙诀 (sword_immortal)」或「镐击 (pickaxe_throw)」
 * 且对应附魔已启用的物品提供类似三叉戟的蓄力时长与举起动作，
 * 不侵入物品右键交互逻辑（右键触发与释放逻辑全部由 NeoForge 事件总线统一分发）。
 */
@Mixin(ItemStack.class)
public abstract class ItemStackMixin {

    @Inject(method = "getUseDuration", at = @At("RETURN"), cancellable = true)
    private void liziEnchantments$chargeableUseDuration(LivingEntity entity, CallbackInfoReturnable<Integer> cir) {
        if (cir.getReturnValueI() > 0) {
            return;
        }
        ItemStack self = (ItemStack) (Object) this;
        if (liziEnchantments$hasChargeableEnchantment(self)) {
            cir.setReturnValue(72000);
        }
    }

    @Inject(method = "getUseAnimation", at = @At("RETURN"), cancellable = true)
    private void liziEnchantments$chargeableUseAnimation(CallbackInfoReturnable<UseAnim> cir) {
        if (cir.getReturnValue() != UseAnim.NONE) {
            return;
        }
        ItemStack self = (ItemStack) (Object) this;
        if (liziEnchantments$hasChargeableEnchantment(self)) {
            cir.setReturnValue(UseAnim.SPEAR);
        }
    }

    private static boolean liziEnchantments$hasChargeableEnchantment(ItemStack stack) {
        return (LiziEnchantmentsConfig.BLADE_THROW.isEnabled()
                && ModEnchantments.getEnchantmentLevel(stack, ModEnchantments.BLADE_THROW) > 0)
                || (LiziEnchantmentsConfig.SWORD_ARRAY.isEnabled()
                && ModEnchantments.getEnchantmentLevel(stack, ModEnchantments.SWORD_ARRAY) > 0)
                || (LiziEnchantmentsConfig.SWORD_IMMORTAL.isEnabled()
                && ModEnchantments.getEnchantmentLevel(stack, ModEnchantments.SWORD_IMMORTAL) > 0)
                || (LiziEnchantmentsConfig.PICKAXE_THROW.isEnabled()
                && ModEnchantments.getEnchantmentLevel(stack, ModEnchantments.PICKAXE_THROW) > 0);
    }
}
