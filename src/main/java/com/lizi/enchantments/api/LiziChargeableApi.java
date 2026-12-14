package com.lizi.enchantments.api;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;

/**
 * 蓄力武器 Mixin 扩展点 API（双端/服务端安全）。
 * <p>
 * 附属模组可在模组构造方法或 {@code FMLCommonSetupEvent} 阶段注册自定义蓄力判定规则，
 * 复用本体对 {@link ItemStack#getUseDuration(LivingEntity)} 与 {@link ItemStack#getUseAnimation()} 的极简 Mixin，
 * 从而<strong>无需编写任何 Mixin</strong> 即可为普通剑/工具/武器赋予右键长按蓄力时长与举起动作。
 * <p>
 * 触发开始蓄力与松手释放逻辑仍建议在附属模组自身的 {@code PlayerInteractEvent.RightClickItem}
 * 与 {@code LivingEntityUseItemEvent.Stop} 事件中处理，并可调用 {@link #isUsableOffhandItem(ItemStack, Player)}
 * 保持副手盾牌/食物优先交互。
 */
public final class LiziChargeableApi {
    private static final List<ChargeableProvider> PROVIDERS = new CopyOnWriteArrayList<>();

    private LiziChargeableApi() {
    }

    /**
     * 蓄力参数配置记录。
     *
     * @param useDuration  蓄力最大持续刻数（通常为 {@code 72000}，必须大于 {@code 0}）
     * @param useAnimation 蓄力举起动作（通常为 {@link UseAnim#SPEAR} 或 {@link UseAnim#BOW}）
     */
    public record ChargeProfile(int useDuration, UseAnim useAnimation) {
        /** 默认三叉戟式蓄力配置（72000 ticks + {@link UseAnim#SPEAR}）。 */
        public static final ChargeProfile DEFAULT_SPEAR = new ChargeProfile(72000, UseAnim.SPEAR);

        public ChargeProfile {
            if (useDuration <= 0) {
                throw new IllegalArgumentException("useDuration must be > 0, got: " + useDuration);
            }
            Objects.requireNonNull(useAnimation, "useAnimation must not be null");
        }
    }

    /**
     * 蓄力规则解析函数式接口。
     * 仅在物品原本没有原版使用时长（{@code getUseDuration <= 0}）或原版动画为 {@link UseAnim#NONE} 时被查询。
     */
    @FunctionalInterface
    public interface ChargeableProvider {
        /**
         * 判断指定物品是否需要接管右键蓄力行为并返回蓄力参数。
         *
         * @param stack  待判定的物品栈（非空）
         * @param entity 当前使用物品的生物；在 {@code ItemStack#getUseAnimation()} 路径中可能为 {@code null}
         * @return 命中时返回对应的 {@link ChargeProfile}，不接管则返回 {@code null}
         */
        @Nullable
        ChargeProfile resolve(ItemStack stack, @Nullable LivingEntity entity);
    }

    /**
     * 注册简单的物品蓄力判定谓词（命中时默认赋予 {@code 72000} ticks 与 {@link UseAnim#SPEAR}）。
     *
     * @param predicate 物品判定谓词（建议同时检查对应附魔配置是否启用）
     */
    public static void registerPredicate(Predicate<ItemStack> predicate) {
        registerPredicate(predicate, ChargeProfile.DEFAULT_SPEAR);
    }

    /**
     * 注册带自定义蓄力时长与动作的物品判定谓词。
     *
     * @param predicate    物品判定谓词
     * @param useDuration  最大蓄力刻数（必须大于 {@code 0}）
     * @param useAnimation 蓄力动画类型
     */
    public static void registerPredicate(Predicate<ItemStack> predicate, int useDuration, UseAnim useAnimation) {
        registerPredicate(predicate, new ChargeProfile(useDuration, useAnimation));
    }

    /**
     * 注册带自定义 {@link ChargeProfile} 的物品判定谓词。
     *
     * @param predicate 物品判定谓词
     * @param profile   命中时返回的蓄力配置
     */
    public static void registerPredicate(Predicate<ItemStack> predicate, ChargeProfile profile) {
        Objects.requireNonNull(predicate, "predicate must not be null");
        Objects.requireNonNull(profile, "profile must not be null");
        PROVIDERS.add((stack, entity) -> predicate.test(stack) ? profile : null);
    }

    /**
     * 注册高阶蓄力解析器（可结合使用实体与物品组件动态决定蓄力时长与动画）。
     *
     * @param provider 蓄力解析器，不得为 {@code null}
     */
    public static void registerProvider(ChargeableProvider provider) {
        Objects.requireNonNull(provider, "provider must not be null");
        PROVIDERS.add(provider);
    }

    /**
     * 按注册顺序解析物品是否命中任意附属蓄力规则。
     *
     * @param stack  待检测物品栈
     * @param entity 使用物品的实体（可为 {@code null}）
     * @return 首个命中的 {@link ChargeProfile}，未命中返回 {@code null}
     */
    @Nullable
    public static ChargeProfile resolveProfile(ItemStack stack, @Nullable LivingEntity entity) {
        if (stack == null || stack.isEmpty() || PROVIDERS.isEmpty()) {
            return null;
        }
        for (ChargeableProvider provider : PROVIDERS) {
            ChargeProfile profile = provider.resolve(stack, entity);
            if (profile != null) {
                return profile;
            }
        }
        return null;
    }

    /**
     * 检查物品是否命中任意已注册的附属蓄力规则。
     *
     * @param stack 待检测物品栈
     * @return 若命中任意规则返回 {@code true}
     */
    public static boolean isChargeable(ItemStack stack) {
        return resolveProfile(stack, null) != null;
    }

    /**
     * 判断副手物品是否本身具有右键使用能力（如盾牌格挡、食物、药水、弓弩等）。
     * 附属模组在 {@code PlayerInteractEvent.RightClickItem} 中启动主手蓄力前，
     * 推荐调用本方法放行副手交互，避免抢占盾牌格挡或进食体验。
     *
     * @param offhand 玩家副手物品栈
     * @param player  触发交互的玩家
     * @return 若副手物品应优先响应右键使用则返回 {@code true}
     */
    public static boolean isUsableOffhandItem(ItemStack offhand, Player player) {
        if (offhand == null || offhand.isEmpty() || player == null) {
            return false;
        }
        return offhand.getUseDuration(player) > 0
                || offhand.getUseAnimation() != UseAnim.NONE
                || offhand.getFoodProperties(player) != null;
    }
}
