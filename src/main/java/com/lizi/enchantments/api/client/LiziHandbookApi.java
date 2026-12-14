package com.lizi.enchantments.api.client;

import com.lizi.enchantments.LiziEnchantments;
import com.lizi.enchantments.api.LiziEnchantmentApi;
import com.lizi.enchantments.client.gui.grimoire.EnchantmentGrimoireScreen;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntFunction;
import java.util.function.Supplier;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * 《栗子的附魔手册》客户端扩展 API（<strong>仅限客户端调用</strong>）。
 * <p>
 * <strong>双端隔离警告</strong>：本类引用客户端 GUI 类型（{@link Screen} 等），
 * 仅允许在客户端初始化阶段（{@code @Mod(dist = Dist.CLIENT)} 构造器或 {@code FMLClientSetupEvent}）及客户端事件中调用，
 * 严禁在通用/服务端代码中直接加载或调用本类。
 * <p>
 * 手册采用三层架构：
 * <ol>
 *     <li><strong>顶部模组专题（{@link HandbookModule}）</strong>：固定置顶 {@link #MODULE_ALL}（全部）与 {@link #MODULE_CORE}（本体），
 *     后续按 {@code sortOrder} 排列各附属模组注册的专题书签（超宽时自动启用左右翻页箭头）；</li>
 *     <li><strong>左侧装备/功能分类（{@link HandbookCategory}）</strong>：工具、远程、近战、防具、控场、特殊，与搜索框、「主手」过滤做交集实时筛选；</li>
 *     <li><strong>右侧可滚动详情与拓展卡片（{@link DetailSection}）</strong>：包含紧凑静态展示条、实时获取状态条、等级推演、正文说明、任意张拓展卡片与互斥附魔跳转胶囊。</li>
 * </ol>
 */
@OnlyIn(Dist.CLIENT)
public final class LiziHandbookApi {
    /** 内置顶栏专题 ID：全部（聚合展示本体与所有附属词条，固定排在第 1 位）。 */
    public static final ResourceLocation MODULE_ALL =
            ResourceLocation.fromNamespaceAndPath(LiziEnchantments.MOD_ID, "all");
    /** 内置顶栏专题 ID：本体（展示《栗子的附魔》本体全部附魔，固定排在第 2 位）。 */
    public static final ResourceLocation MODULE_CORE =
            ResourceLocation.fromNamespaceAndPath(LiziEnchantments.MOD_ID, "core");

    private static final HandbookModule BUILTIN_ALL_MODULE = new HandbookModule(
            MODULE_ALL,
            Component.translatable("lizi_enchantments.grimoire.module.all"),
            new ItemStack(Items.ENCHANTED_BOOK),
            Integer.MIN_VALUE,
            0xFFD97D
    );
    private static final HandbookModule BUILTIN_CORE_MODULE = new HandbookModule(
            MODULE_CORE,
            Component.translatable("lizi_enchantments.grimoire.module.core"),
            new ItemStack(Items.LAPIS_LAZULI),
            Integer.MIN_VALUE + 1,
            0x70F3FF
    );

    private static final Map<ResourceLocation, HandbookModule> REGISTERED_MODULES = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, HandbookEntry> REGISTERED_ENTRIES = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, HandbookEntry> ENTRIES_BY_ENCHANTMENT = new ConcurrentHashMap<>();

    private LiziHandbookApi() {
    }

    /**
     * 左侧装备/功能分类枚举（用于紧凑筛选胶囊与词条归类）。
     */
    public enum HandbookCategory {
        /** 工具与采集类附魔（镐、铲等）。 */
        TOOLS("lizi_enchantments.grimoire.cat.short.tools", "lizi_enchantments.grimoire.cat.full.tools", 0xF4B860),
        /** 远程与投射类附魔（弓、弩等）。 */
        RANGED("lizi_enchantments.grimoire.cat.short.ranged", "lizi_enchantments.grimoire.cat.full.ranged", 0x64DFDF),
        /** 近战与御剑类附魔（剑、斧等）。 */
        MELEE("lizi_enchantments.grimoire.cat.short.melee", "lizi_enchantments.grimoire.cat.full.melee", 0xFF758F),
        /** 防具与机动类附魔（头盔、靴子、盾牌等）。 */
        ARMOR("lizi_enchantments.grimoire.cat.short.armor", "lizi_enchantments.grimoire.cat.full.armor", 0x6CE5B1),
        /** 控场与干扰类附魔（石化、离间、蹦迪、缴械等）。 */
        CONTROL("lizi_enchantments.grimoire.cat.short.control", "lizi_enchantments.grimoire.cat.full.control", 0xC77DFF),
        /** 特殊交互与通用奇术类附魔。 */
        SPECIAL("lizi_enchantments.grimoire.cat.short.special", "lizi_enchantments.grimoire.cat.full.special", 0xFFD97D);

        private final String shortLabelKey;
        private final String fullLabelKey;
        private final int accentColorRgb;

        HandbookCategory(String shortLabelKey, String fullLabelKey, int accentColorRgb) {
            this.shortLabelKey = shortLabelKey;
            this.fullLabelKey = fullLabelKey;
            this.accentColorRgb = accentColorRgb & 0x00FFFFFF;
        }

        /** @return 左侧筛选胶囊的紧凑单字/简短标签翻译键 */
        public String getShortLabelKey() {
            return this.shortLabelKey;
        }

        /** @return 鼠标悬停胶囊时显示的完整分类名称翻译键 */
        public String getFullLabelKey() {
            return this.fullLabelKey;
        }

        /** @return 该分类的主题高亮 RGB 色值 */
        public int getAccentColorRgb() {
            return this.accentColorRgb;
        }
    }

    /**
     * 顶部模组专题书签定义。
     *
     * @param id             专题唯一标识（如 {@code lizi_battle_expansion:battle_arts}）
     * @param title          书签显示标题（建议使用 {@code Component.translatable(...)}）
     * @param icon           可选展示图标（可为 {@link ItemStack#EMPTY}）
     * @param sortOrder      排序权重（越小越靠前；{@link #MODULE_ALL} 与 {@link #MODULE_CORE} 始终固定置顶）
     * @param accentColorRgb 主题高亮 RGB 色值（不含 Alpha，如 {@code 0xFF6B6B}）
     */
    public record HandbookModule(
            ResourceLocation id,
            Component title,
            ItemStack icon,
            int sortOrder,
            int accentColorRgb
    ) {
        public HandbookModule {
            Objects.requireNonNull(id, "module id must not be null");
            Objects.requireNonNull(title, "module title must not be null");
            icon = icon == null ? ItemStack.EMPTY : icon.copyWithCount(1);
            accentColorRgb = accentColorRgb & 0x00FFFFFF;
        }

        /**
         * 便捷构造器（使用默认亮金主题色 {@code 0xFFD97D}）。
         *
         * @param id        专题唯一标识
         * @param title     书签标题
         * @param icon      可选图标
         * @param sortOrder 排序权重
         */
        public HandbookModule(ResourceLocation id, Component title, ItemStack icon, int sortOrder) {
            this(id, title, icon, sortOrder, 0xFFD97D);
        }
    }

    /**
     * 右侧可滚动详情区下方的拓展说明卡片（支持自动折行与动态高度）。
     *
     * @param heading        卡片标题
     * @param icons          卡片标题/顶部展示的一组代表物品图标（可为空列表）
     * @param body           卡片正文内容（自动按可用宽度折行，绝不截断）
     * @param accentColorRgb 卡片边框与标题高亮 RGB 色值（不含 Alpha）
     */
    public record DetailSection(
            Component heading,
            List<ItemStack> icons,
            Component body,
            int accentColorRgb
    ) {
        public DetailSection {
            Objects.requireNonNull(heading, "section heading must not be null");
            Objects.requireNonNull(body, "section body must not be null");
            List<ItemStack> copies = new ArrayList<>();
            if (icons != null) {
                for (ItemStack icon : icons) {
                    if (icon != null && !icon.isEmpty()) {
                        copies.add(icon.copyWithCount(1));
                    }
                }
            }
            icons = List.copyOf(copies);
            accentColorRgb = accentColorRgb & 0x00FFFFFF;
        }

        /**
         * 便捷构造器（使用默认电光青主题色 {@code 0x64DFDF}）。
         *
         * @param heading 卡片标题
         * @param icons   展示物品图标列表
         * @param body    卡片正文
         */
        public DetailSection(Component heading, List<ItemStack> icons, Component body) {
            this(heading, icons, body, 0x64DFDF);
        }
    }

    /**
     * 词条的实时启用与获取途径状态快照。
     *
     * @param enabled              是否启用
     * @param allowEnchantingTable 是否允许附魔台获取（已启用且为 {@code false} 时视为宝藏附魔）
     * @param allowVillagerTrade   是否允许村民交易获取
     * @param allowLootAndFishing  是否允许战利品宝箱或钓鱼获取
     */
    public record EntryStatus(
            boolean enabled,
            boolean allowEnchantingTable,
            boolean allowVillagerTrade,
            boolean allowLootAndFishing
    ) {
        /** 默认全部开启状态。 */
        public static final EntryStatus DEFAULT_ENABLED = new EntryStatus(true, true, true, true);

        /** @return 是否为宝藏附魔（已启用且移出附魔台） */
        public boolean isTreasure() {
            return this.enabled && !this.allowEnchantingTable;
        }
    }

    /**
     * 附魔手册词条完整定义。
     * 推荐使用 {@link #builder(ResourceLocation, ResourceLocation, HandbookCategory)} 链式构造。
     *
     * @param id                   词条唯一标识
     * @param moduleId             归属顶部专题 ID（本体为 {@link #MODULE_CORE}，附属为自身注册的专题 ID）
     * @param category             左侧装备/功能分类
     * @param enchantmentKey       关联的 1.21.1 附魔键（用于查询最高等级、适用物品、互斥附魔及悬停 {@code [H]} 直达，可为 {@code null}）
     * @param title                词条主标题
     * @param description          词条正文机制说明（自动折行）
     * @param showcaseIcons        静态展示条左侧展示的适用装备图标（为空时自动从注册表 {@code supportedItems()} 回退解析）
     * @param mechanicBadges       静态展示条右侧的特性徽章胶囊（如“蓄力触发”、“主动技能”；宝藏附魔会自动附加金色“宝藏”徽章）
     * @param dynamicStatsProvider 推演等级数值提供器（输入等级 {@code 1..maxLevel} 返回参数条目）
     * @param sections             正文下方挂载的拓展说明卡片列表
     * @param statusSupplier       可选实时启用与获取途径提供器（为空时自动回退读取 {@link LiziEnchantmentApi#getEntry(ResourceLocation)}）
     * @param configScreenOpener   可选右上角 {@code ⚙配置} 按钮回调（传入当前手册 {@link Screen}）
     * @param themeColorRgb        主题高亮 RGB 色值（不含 Alpha）
     * @param sortOrder            同专题内排序权重（越小越靠前）
     */
    public record HandbookEntry(
            ResourceLocation id,
            ResourceLocation moduleId,
            HandbookCategory category,
            @Nullable ResourceKey<Enchantment> enchantmentKey,
            Component title,
            Component description,
            List<ItemStack> showcaseIcons,
            List<Component> mechanicBadges,
            @Nullable IntFunction<List<Component>> dynamicStatsProvider,
            List<DetailSection> sections,
            @Nullable Supplier<EntryStatus> statusSupplier,
            @Nullable Consumer<Screen> configScreenOpener,
            int themeColorRgb,
            int sortOrder
    ) {
        public HandbookEntry {
            Objects.requireNonNull(id, "entry id must not be null");
            Objects.requireNonNull(moduleId, "moduleId must not be null");
            Objects.requireNonNull(category, "category must not be null");
            Objects.requireNonNull(title, "title must not be null");
            Objects.requireNonNull(description, "description must not be null");

            List<ItemStack> iconCopies = new ArrayList<>();
            if (showcaseIcons != null) {
                for (ItemStack icon : showcaseIcons) {
                    if (icon != null && !icon.isEmpty()) {
                        iconCopies.add(icon.copyWithCount(1));
                    }
                }
            }
            showcaseIcons = List.copyOf(iconCopies);

            List<Component> badgeCopies = new ArrayList<>();
            if (mechanicBadges != null) {
                for (Component badge : mechanicBadges) {
                    if (badge != null) {
                        badgeCopies.add(badge);
                    }
                }
            }
            mechanicBadges = List.copyOf(badgeCopies);

            List<DetailSection> sectionCopies = new ArrayList<>();
            if (sections != null) {
                for (DetailSection section : sections) {
                    if (section != null) {
                        sectionCopies.add(section);
                    }
                }
            }
            sections = List.copyOf(sectionCopies);
            themeColorRgb = themeColorRgb & 0x00FFFFFF;
        }

        /**
         * 实时解析词条的启用与获取途径状态。
         *
         * @return 实时状态（优先调用 {@link #statusSupplier}，其次回退查询 {@link LiziEnchantmentApi}，否则默认全开）
         */
        public EntryStatus resolveStatus() {
            if (this.statusSupplier != null) {
                EntryStatus status = this.statusSupplier.get();
                if (status != null) {
                    return status;
                }
            }
            if (this.enchantmentKey != null) {
                Optional<LiziEnchantmentApi.EnchantmentTagEntry> apiEntry =
                        LiziEnchantmentApi.getEntry(this.enchantmentKey.location());
                if (apiEntry.isPresent()) {
                    LiziEnchantmentApi.EnchantmentTagEntry tag = apiEntry.get();
                    return new EntryStatus(
                            tag.isEnabled(),
                            tag.canUseEnchantingTable(),
                            tag.canUseVillagerTrade(),
                            tag.canUseLootAndFishing() || tag.isFishingOnlyFallback()
                    );
                }
            }
            return EntryStatus.DEFAULT_ENABLED;
        }

        /**
         * 创建词条链式构造器。
         *
         * @param entryId  词条唯一 ID
         * @param moduleId 归属顶部专题 ID
         * @param category 左侧装备/功能分类
         * @return 新的 {@link Builder} 实例
         */
        public static Builder builder(ResourceLocation entryId, ResourceLocation moduleId, HandbookCategory category) {
            return new Builder(entryId, moduleId, category);
        }

        /**
         * {@link HandbookEntry} 链式构造器。
         */
        public static final class Builder {
            private final ResourceLocation id;
            private final ResourceLocation moduleId;
            private final HandbookCategory category;
            @Nullable
            private ResourceKey<Enchantment> enchantmentKey;
            private Component title = Component.empty();
            private Component description = Component.empty();
            private final List<ItemStack> showcaseIcons = new ArrayList<>();
            private final List<Component> mechanicBadges = new ArrayList<>();
            @Nullable
            private IntFunction<List<Component>> dynamicStatsProvider;
            private final List<DetailSection> sections = new ArrayList<>();
            @Nullable
            private Supplier<EntryStatus> statusSupplier;
            @Nullable
            private Consumer<Screen> configScreenOpener;
            private int themeColorRgb;
            private int sortOrder = 0;

            private Builder(ResourceLocation id, ResourceLocation moduleId, HandbookCategory category) {
                this.id = Objects.requireNonNull(id, "entry id must not be null");
                this.moduleId = Objects.requireNonNull(moduleId, "moduleId must not be null");
                this.category = Objects.requireNonNull(category, "category must not be null");
                this.themeColorRgb = category.getAccentColorRgb();
            }

            /** 绑定 1.21.1 附魔键（自动联动最高等级、适用物品、互斥跳转、{@link LiziEnchantmentApi} 状态与悬停 {@code [H]} 热键）。 */
            public Builder enchantment(ResourceKey<Enchantment> key) {
                this.enchantmentKey = key;
                return this;
            }

            /** 设置词条主标题。 */
            public Builder title(Component title) {
                this.title = Objects.requireNonNull(title);
                return this;
            }

            /** 设置词条正文机制描述。 */
            public Builder description(Component description) {
                this.description = Objects.requireNonNull(description);
                return this;
            }

            /** 设置静态展示条左侧展示的适用装备图标列表。 */
            public Builder showcaseIcons(List<ItemStack> icons) {
                this.showcaseIcons.clear();
                if (icons != null) {
                    for (ItemStack icon : icons) {
                        addShowcaseIcon(icon);
                    }
                }
                return this;
            }

            /** 追加单个静态展示装备图标。 */
            public Builder addShowcaseIcon(ItemStack icon) {
                if (icon != null && !icon.isEmpty()) {
                    this.showcaseIcons.add(icon.copyWithCount(1));
                }
                return this;
            }

            /** 设置静态展示条右侧的特性徽章胶囊列表（如“蓄力触发”、“主动技能”）。 */
            public Builder mechanicBadges(List<Component> badges) {
                this.mechanicBadges.clear();
                if (badges != null) {
                    for (Component badge : badges) {
                        addMechanicBadge(badge);
                    }
                }
                return this;
            }

            /** 追加单个特性徽章胶囊。 */
            public Builder addMechanicBadge(Component badge) {
                if (badge != null) {
                    this.mechanicBadges.add(badge);
                }
                return this;
            }

            /** 设置等级推演动态参数提供器（入参为推演等级 {@code 1..maxLevel}）。 */
            public Builder dynamicStats(IntFunction<List<Component>> provider) {
                this.dynamicStatsProvider = provider;
                return this;
            }

            /** 追加一张挂载在正文下方的拓展说明卡片。 */
            public Builder addSection(DetailSection section) {
                if (section != null) {
                    this.sections.add(section);
                }
                return this;
            }

            /** 批量设置正文下方的拓展说明卡片列表。 */
            public Builder sections(List<DetailSection> sectionList) {
                this.sections.clear();
                if (sectionList != null) {
                    for (DetailSection section : sectionList) {
                        addSection(section);
                    }
                }
                return this;
            }

            /** 设置实时启用与获取途径状态提供器。 */
            public Builder status(Supplier<EntryStatus> supplier) {
                this.statusSupplier = supplier;
                return this;
            }

            /** 便捷设置实时启用与获取途径布尔回调。 */
            public Builder status(
                    BooleanSupplier enabled,
                    BooleanSupplier allowEnchantingTable,
                    BooleanSupplier allowVillagerTrade,
                    BooleanSupplier allowLootAndFishing
            ) {
                Objects.requireNonNull(enabled);
                Objects.requireNonNull(allowEnchantingTable);
                Objects.requireNonNull(allowVillagerTrade);
                Objects.requireNonNull(allowLootAndFishing);
                this.statusSupplier = () -> new EntryStatus(
                        enabled.getAsBoolean(),
                        allowEnchantingTable.getAsBoolean(),
                        allowVillagerTrade.getAsBoolean(),
                        allowLootAndFishing.getAsBoolean()
                );
                return this;
            }

            /** 设置右上角 {@code ⚙配置} 按钮的跳转回调。 */
            public Builder configOpener(Consumer<Screen> opener) {
                this.configScreenOpener = opener;
                return this;
            }

            /** 设置词条主题高亮 RGB 色值（不含 Alpha）。 */
            public Builder themeColor(int rgb) {
                this.themeColorRgb = rgb & 0x00FFFFFF;
                return this;
            }

            /** 设置同专题内的排序权重（越小越靠前）。 */
            public Builder sortOrder(int sortOrder) {
                this.sortOrder = sortOrder;
                return this;
            }

            /** 构建不可变 {@link HandbookEntry} 实例。 */
            public HandbookEntry build() {
                return new HandbookEntry(
                        this.id,
                        this.moduleId,
                        this.category,
                        this.enchantmentKey,
                        this.title,
                        this.description,
                        this.showcaseIcons,
                        this.mechanicBadges,
                        this.dynamicStatsProvider,
                        this.sections,
                        this.statusSupplier,
                        this.configScreenOpener,
                        this.themeColorRgb,
                        this.sortOrder
                );
            }
        }
    }

    /**
     * 注册一个顶部模组专题书签（线程安全；重复注册同一 ID 将覆盖更新，内置 {@link #MODULE_ALL} 与 {@link #MODULE_CORE} 不可被覆盖）。
     *
     * @param module 专题书签定义
     */
    public static void registerModule(HandbookModule module) {
        Objects.requireNonNull(module, "module must not be null");
        if (MODULE_ALL.equals(module.id()) || MODULE_CORE.equals(module.id())) {
            return;
        }
        REGISTERED_MODULES.put(module.id(), module);
    }

    /**
     * 获取顶部书签栏展示的全部专题列表：固定以 {@link #MODULE_ALL}、{@link #MODULE_CORE} 开头，
     * 其余附属专题按 {@code sortOrder} 升序、同权重按 ID 字典序稳定排列。
     *
     * @return 排序后的不可变专题列表
     */
    public static List<HandbookModule> getRegisteredModules() {
        List<HandbookModule> externals = new ArrayList<>(REGISTERED_MODULES.values());
        externals.sort(Comparator.comparingInt(HandbookModule::sortOrder)
                .thenComparing(m -> m.id().toString()));
        List<HandbookModule> all = new ArrayList<>(externals.size() + 2);
        all.add(BUILTIN_ALL_MODULE);
        all.add(BUILTIN_CORE_MODULE);
        all.addAll(externals);
        return List.copyOf(all);
    }

    /**
     * 注册一条附魔手册词条（线程安全；重复注册同一 ID 将覆盖更新）。
     *
     * @param entry 词条定义
     */
    public static void registerEntry(HandbookEntry entry) {
        Objects.requireNonNull(entry, "entry must not be null");
        HandbookEntry previous = REGISTERED_ENTRIES.put(entry.id(), entry);
        if (previous != null && previous.enchantmentKey() != null) {
            ENTRIES_BY_ENCHANTMENT.remove(previous.enchantmentKey().location(), previous);
        }
        if (entry.enchantmentKey() != null) {
            ENTRIES_BY_ENCHANTMENT.put(entry.enchantmentKey().location(), entry);
        }
    }

    /**
     * 获取所有已注册的附魔手册词条（本体词条优先，其后按 {@code sortOrder} 升序及 ID 稳定排序）。
     *
     * @return 排序后的不可变词条列表
     */
    public static List<HandbookEntry> getAllEntries() {
        List<HandbookEntry> list = new ArrayList<>(REGISTERED_ENTRIES.values());
        list.sort(Comparator
                .comparingInt((HandbookEntry e) -> MODULE_CORE.equals(e.moduleId()) ? 0 : 1)
                .thenComparingInt(HandbookEntry::sortOrder)
                .thenComparing(e -> e.id().toString()));
        return List.copyOf(list);
    }

    /**
     * 按附魔注册 ID 查找对应的手册词条（同时支持本体与附属，供悬停 {@code [H]} 键与互斥附魔跳转使用）。
     *
     * @param enchantmentId 附魔的 {@link ResourceLocation}
     * @return 对应词条（未注册时返回空）
     */
    public static Optional<HandbookEntry> findEntryByEnchantment(@Nullable ResourceLocation enchantmentId) {
        if (enchantmentId == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(ENTRIES_BY_ENCHANTMENT.get(enchantmentId));
    }

    /**
     * 在客户端打开《栗子的附魔手册》首页。
     *
     * @param parent 关闭手册后返回的父界面（可为 {@code null}）
     */
    public static void openHandbook(@Nullable Screen parent) {
        Minecraft.getInstance().setScreen(new EnchantmentGrimoireScreen(parent, (ResourceLocation) null));
    }

    /**
     * 在客户端打开《栗子的附魔手册》并自动定位到指定附魔词条（同时支持本体与附属附魔）。
     *
     * @param parent        关闭手册后返回的父界面（可为 {@code null}）
     * @param enchantmentId 目标附魔的 {@link ResourceLocation}
     */
    public static void openHandbookToEnchantment(@Nullable Screen parent, @Nullable ResourceLocation enchantmentId) {
        Minecraft.getInstance().setScreen(new EnchantmentGrimoireScreen(parent, enchantmentId));
    }
}
