package com.lizi.enchantments.mixin;

import com.lizi.enchantments.api.LiziChargeableApi;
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
 * 极简 Mixin：为附带「投掷之刃 (blade_throw)」、「剑阵 (sword_array)」、「剑仙诀 (sword_immortal)」或「镐击 (pickaxe_throw)」
 * 且对应附魔已启用的物品提供蓄力时长支持：
 * <ul>
 *     <li>「投掷之刃」与「镐击」保留原版三叉戟举起动作（{@link UseAnim#SPEAR}）；</li>
 *     <li>「剑阵」与「剑仙诀」保持 {@link UseAnim#NONE}，彻底替换原版三叉戟举起动作，交由专属 Bedrock 玩家骨骼动画驱动。</li>
 * </ul>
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
            return;
        }
        LiziChargeableApi.ChargeProfile externalProfile = LiziChargeableApi.resolveProfile(self, entity);
        if (externalProfile != null) {
            cir.setReturnValue(externalProfile.useDuration());
        }
    }

    @Inject(method = "getUseAnimation", at = @At("RETURN"), cancellable = true)
    private void liziEnchantments$chargeableUseAnimation(CallbackInfoReturnable<UseAnim> cir) {
        if (cir.getReturnValue() != UseAnim.NONE) {
            return;
        }
        ItemStack self = (ItemStack) (Object) this;
        // 剑阵与剑仙诀使用专属 Bedrock 骨骼动画，保留 UseAnim.NONE 以彻底替换三叉戟举起动画
        if (liziEnchantments$hasCustomAnimatedChargeEnchantment(self)) {
            return;
        }
        if (liziEnchantments$hasSpearChargeEnchantment(self)) {
            cir.setReturnValue(UseAnim.SPEAR);
            return;
        }
        LiziChargeableApi.ChargeProfile externalProfile = LiziChargeableApi.resolveProfile(self, null);
        if (externalProfile != null) {
            cir.setReturnValue(externalProfile.useAnimation());
        }
    }

    private static boolean liziEnchantments$hasChargeableEnchantment(ItemStack stack) {
        return liziEnchantments$hasSpearChargeEnchantment(stack)
                || liziEnchantments$hasCustomAnimatedChargeEnchantment(stack);
    }

    private static boolean liziEnchantments$hasSpearChargeEnchantment(ItemStack stack) {
        return (LiziEnchantmentsConfig.BLADE_THROW.isEnabled()
                && ModEnchantments.getEnchantmentLevel(stack, ModEnchantments.BLADE_THROW) > 0)
                || (LiziEnchantmentsConfig.PICKAXE_THROW.isEnabled()
                && ModEnchantments.getEnchantmentLevel(stack, ModEnchantments.PICKAXE_THROW) > 0);
    }

    private static boolean liziEnchantments$hasCustomAnimatedChargeEnchantment(ItemStack stack) {
        return (LiziEnchantmentsConfig.SWORD_ARRAY.isEnabled()
                && ModEnchantments.getEnchantmentLevel(stack, ModEnchantments.SWORD_ARRAY) > 0)
                || (LiziEnchantmentsConfig.SWORD_IMMORTAL.isEnabled()
                && ModEnchantments.getEnchantmentLevel(stack, ModEnchantments.SWORD_IMMORTAL) > 0);
    }
}
