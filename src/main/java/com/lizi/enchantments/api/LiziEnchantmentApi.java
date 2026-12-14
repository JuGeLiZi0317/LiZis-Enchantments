package com.lizi.enchantments.api;

import com.lizi.enchantments.registry.ModEnchantments;
import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;

/**
 * 栗子的附魔（LiZi's Enchantments）通用附魔与动态标签公开 API（双端/服务端安全）。
 * <p>
 * 附属模组可在自身模组构造方法或 {@code FMLCommonSetupEvent} 阶段调用本类注册入口，
 * 将自定义数据驱动附魔接入本体的内存动态标签数据包（{@code DynamicTagPack}）：
 * <ul>
 *     <li>{@code #minecraft:in_enchanting_table}（附魔台产出）</li>
 *     <li>{@code #minecraft:tradeable}（村民交易产出）</li>
 *     <li>{@code #minecraft:on_random_loot}（宝箱战利品与钓鱼产出）</li>
 *     <li>{@code #minecraft:treasure}（凡 {@code enabled == true && allowEnchantingTable == false} 自动归入原版宝藏标签，触发双倍村民定价）</li>
 *     <li>可选钓鱼宝藏兜底 GLM（{@code allowFishingOnly == true && allowLootAndFishing == false}）</li>
 * </ul>
 * 本类不依赖任何客户端字节码，内部采用线程安全集合存储。
 */
public final class LiziEnchantmentApi {
    private static final Map<ResourceLocation, EnchantmentTagEntry> REGISTERED_ENTRIES = new ConcurrentHashMap<>();

    private LiziEnchantmentApi() {
    }

    /**
     * 动态标签附魔注册条目。
     * <p>
     * 所有布尔开关均采用 {@link BooleanSupplier} 延迟求值，确保世界加载或执行 {@code /reload} 时
     * 能够实时读取附属模组配置文件的最新值。
     *
     * @param key                  附魔的 {@link ResourceKey}
     * @param enabled              附魔总开关（为 {@code false} 时不写入任何获取标签）
     * @param allowEnchantingTable 是否允许出现在附魔台（为 {@code false} 且已启用时自动归入 {@code #minecraft:treasure}）
     * @param allowVillagerTrade   是否允许出现在村民交易
     * @param allowLootAndFishing  是否允许出现在随机战利品宝箱与钓鱼宝藏
     * @param allowFishingOnly     可选兜底：当 {@code allowLootAndFishing == false} 且本项为 {@code true} 时，允许通过钓鱼宝藏 GLM 产出
     */
    public record EnchantmentTagEntry(
            ResourceKey<Enchantment> key,
            BooleanSupplier enabled,
            BooleanSupplier allowEnchantingTable,
            BooleanSupplier allowVillagerTrade,
            BooleanSupplier allowLootAndFishing,
            BooleanSupplier allowFishingOnly
    ) {
        public EnchantmentTagEntry {
            Objects.requireNonNull(key, "key must not be null");
            Objects.requireNonNull(enabled, "enabled supplier must not be null");
            Objects.requireNonNull(allowEnchantingTable, "allowEnchantingTable supplier must not be null");
            Objects.requireNonNull(allowVillagerTrade, "allowVillagerTrade supplier must not be null");
            Objects.requireNonNull(allowLootAndFishing, "allowLootAndFishing supplier must not be null");
            Objects.requireNonNull(allowFishingOnly, "allowFishingOnly supplier must not be null");
        }

        /**
         * 便捷 5 参数构造器（默认关闭 {@code allowFishingOnly} 兜底）。
         *
         * @param key                  附魔的 {@link ResourceKey}
         * @param enabled              附魔总开关
         * @param allowEnchantingTable 是否允许出现在附魔台
         * @param allowVillagerTrade   是否允许出现在村民交易
         * @param allowLootAndFishing  是否允许出现在战利品宝箱与钓鱼宝藏
         */
        public EnchantmentTagEntry(
                ResourceKey<Enchantment> key,
                BooleanSupplier enabled,
                BooleanSupplier allowEnchantingTable,
                BooleanSupplier allowVillagerTrade,
                BooleanSupplier allowLootAndFishing
        ) {
            this(key, enabled, allowEnchantingTable, allowVillagerTrade, allowLootAndFishing, () -> false);
        }

        /**
         * @return 当前附魔是否处于启用状态
         */
        public boolean isEnabled() {
            return this.enabled.getAsBoolean();
        }

        /**
         * @return 当前附魔是否允许通过附魔台获取
         */
        public boolean canUseEnchantingTable() {
            return isEnabled() && this.allowEnchantingTable.getAsBoolean();
        }

        /**
         * @return 当前附魔是否允许通过村民交易获取
         */
        public boolean canUseVillagerTrade() {
            return isEnabled() && this.allowVillagerTrade.getAsBoolean();
        }

        /**
         * @return 当前附魔是否允许通过宝箱战利品与钓鱼宝藏获取
         */
        public boolean canUseLootAndFishing() {
            return isEnabled() && this.allowLootAndFishing.getAsBoolean();
        }

        /**
         * @return 当前附魔是否应归入原版 {@code #minecraft:treasure}（已启用且移出附魔台）
         */
        public boolean isTreasureEnchantment() {
            return isEnabled() && !this.allowEnchantingTable.getAsBoolean();
        }

        /**
         * @return 是否命中“仅钓鱼兜底”条件（已启用、关闭 {@code allowLootAndFishing} 且开启 {@code allowFishingOnly}）
         */
        public boolean isFishingOnlyFallback() {
            return isEnabled() && !this.allowLootAndFishing.getAsBoolean() && this.allowFishingOnly.getAsBoolean();
        }
    }

    /**
     * 注册一条附属附魔的动态标签配置条目（线程安全）。
     * 若同一个附魔 ID 被重复注册，后注册的条目将覆盖先前条目。
     *
     * @param entry 动态标签条目，不得为 {@code null}
     */
    public static void registerEnchantmentTags(EnchantmentTagEntry entry) {
        Objects.requireNonNull(entry, "entry must not be null");
        REGISTERED_ENTRIES.put(entry.key().location(), entry);
    }

    /**
     * 注册一条附属附魔的动态标签配置条目（便捷方法，默认不启用仅钓鱼兜底）。
     *
     * @param key                  附魔的 {@link ResourceKey}
     * @param enabled              附魔总开关
     * @param allowEnchantingTable 是否允许附魔台获取
     * @param allowVillagerTrade   是否允许村民交易获取
     * @param allowLootAndFishing  是否允许宝箱与钓鱼战利品获取
     */
    public static void registerEnchantmentTags(
            ResourceKey<Enchantment> key,
            BooleanSupplier enabled,
            BooleanSupplier allowEnchantingTable,
            BooleanSupplier allowVillagerTrade,
            BooleanSupplier allowLootAndFishing
    ) {
        registerEnchantmentTags(new EnchantmentTagEntry(
                key, enabled, allowEnchantingTable, allowVillagerTrade, allowLootAndFishing
        ));
    }

    /**
     * 获取所有已通过公共 API 注册的附属附魔动态标签条目（只读视图）。
     *
     * @return 已注册条目的不可变集合视图
     */
    public static Collection<EnchantmentTagEntry> getRegisteredEntries() {
        return Collections.unmodifiableCollection(REGISTERED_ENTRIES.values());
    }

    /**
     * 按附魔注册 ID 查询已通过公共 API 注册的条目。
     *
     * @param enchantmentId 附魔的 {@link ResourceLocation}
     * @return 对应条目（若未通过本 API 注册则为空）
     */
    public static Optional<EnchantmentTagEntry> getEntry(ResourceLocation enchantmentId) {
        if (enchantmentId == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(REGISTERED_ENTRIES.get(enchantmentId));
    }

    /**
     * 直接通过 MC 1.21.1 {@code DataComponents.ENCHANTMENTS} 查询物品上指定附魔的等级。
     * 不依赖 {@code Level} 或 {@code RegistryAccess}，可安全在双端及事件处理器中调用。
     *
     * @param stack          目标物品栈
     * @param enchantmentKey 附魔的 {@link ResourceKey}
     * @return 附魔等级（未附魔或物品为空时返回 {@code 0}）
     */
    public static int getEnchantmentLevel(ItemStack stack, ResourceKey<Enchantment> enchantmentKey) {
        return ModEnchantments.getEnchantmentLevel(stack, enchantmentKey);
    }
}
