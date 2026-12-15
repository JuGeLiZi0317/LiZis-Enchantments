package com.lizi.enchantments.client.gui;

import com.lizi.enchantments.api.client.LiziGuiRenderApi;
import com.lizi.enchantments.client.util.PinyinSearchHelper;
import com.lizi.enchantments.menu.CreativeInscriptionMenu;
import com.lizi.enchantments.network.CreativeInscriptionActionPayload;
import com.lizi.enchantments.network.SwitchInscriptionModePayload;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.IntConsumer;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * 秘传铭刻台「创造模式 + 开发者极限测试」容器界面（仅 {@code Dist.CLIENT}）。
 * <p>
 * <ul>
 *     <li>左侧：高亮目标槽位 0 + 清空全部 / 导出附魔书快捷按钮 + 36 格玩家背包；</li>
 *     <li>右侧：支持全拼与首字母的拼音搜索框 + 范围筛选（全部附魔 / 仅栗子系列）+ 开发者模式开关
 *     + 稳定排序的 Scissor 滚动附魔列表（放入物品时优先置顶适配附魔，单次改级/应用绝不跳行）
 *     + 全量多选与底部批量操作条（批量 [-] / 批量 [+] / 批量满级 / 批量祛魔）。</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public final class CreativeInscriptionScreen extends AbstractContainerScreen<CreativeInscriptionMenu> {
    private static final String[] ROMAN = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};

    // 与《栗子的附魔典》统一的高对比暗蓝星辉三阶字色规范
    private static final int PANEL_OUTER_TOP = 0xEB0D121D;
    private static final int PANEL_OUTER_BOTTOM = 0xF0090D16;
    private static final int PANEL_INNER_TOP = 0xE60F1420;
    private static final int PANEL_INNER_BOTTOM = 0xEB0D121D;
    private static final int CARD_BG_TOP = 0xCC161E2E;
    private static final int CARD_BG_BOTTOM = 0xD6121928;
    private static final int SLOT_BG_TOP = 0xD80A0F1A;
    private static final int SLOT_BG_BOTTOM = 0xDE101829;
    private static final int BORDER_SUBTLE = 0xAA3B4E6B;
    private static final int BORDER_GOLD = 0xD8E8C056;
    private static final int BORDER_DEV = 0xFFEE5A42;
    private static final int BORDER_DEV_AMBER = 0xFFF59E0B;

    private static final int TEXT_PRIMARY = 0xFFF8FAFC;
    private static final int TEXT_GOLD = 0xFFFFE49E;
    private static final int TEXT_BODY = 0xFFE2E8F0;
    private static final int TEXT_TERTIARY = 0xFF94A3B8;
    private static final int TEXT_DIM = 0xFF64748B;
    private static final int TEXT_WARN = 0xFFFBBF24;
    private static final int TEXT_DANGER = 0xFFFF8FA3;

    private static final int LEFT_COL_OFFSET_X = 6;
    private static final int LEFT_COL_W = 172;
    private static final int RIGHT_COL_OFFSET_X = 184;
    private static final int RIGHT_COL_W = 194;
    private static final int LIST_OFFSET_Y = 60;
    private static final int LIST_BOTTOM_MARGIN = 31;
    private static final int BATCH_BAR_OFFSET_FROM_BOTTOM = 28;
    private static final int BATCH_BAR_H = 18;
    private static final int ROW_H = 22;

    /**
     * 固定二级顺序比较器：栗子系列（{@code lizi_*}）优先，其后按命名空间与附魔 ID 字典序稳定排列。
     * 严禁把“物品当前是否已附有该附魔”纳入排序条件。
     */
    private static final Comparator<EnchantmentRecord> FIXED_SECONDARY_ORDER =
            Comparator.comparingInt((EnchantmentRecord r) -> r.isLiziSeries ? 0 : 1)
                    .thenComparing(r -> r.id.getNamespace())
                    .thenComparing(r -> r.id.getPath());

    private final List<EnchantmentRecord> allEnchantments = new ArrayList<>();
    private final List<SortedEntry> displayedEntries = new ArrayList<>();
    private final Map<String, String> modNameCache = new HashMap<>();
    /**
     * 全量多选集合：任意附魔（无论是否已附加到物品上）均可勾选参与批量操作。
     */
    private final Set<ResourceLocation> selectedEnchantments = new LinkedHashSet<>();

    private EditBox searchBox;
    private String searchQuery = "";
    private boolean liziSeriesOnly = false;
    private boolean devMode = false;

    /**
     * 上次构建稳定排序时的槽位 0 归类物品（空/普通书/附魔书统一归为 {@link Items#AIR}，
     * 仅当实际装备物品类型发生变化时才重新排序，确保增减等级或普通书转附魔书时行位置零跳动）。
     */
    private Item cachedSortKeyItem = Items.AIR;
    private boolean sortInitialized = false;
    private int firstIncompatibleIndex = -1;

    private float scrollOffset = 0.0F;
    private float targetScroll = 0.0F;

    private final List<ClickZone> fixedClickZones = new ArrayList<>();
    private final List<ClickZone> listClickZones = new ArrayList<>();
    @Nullable
    private List<Component> hoveredTooltipLines = null;

    public CreativeInscriptionScreen(CreativeInscriptionMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 384;
        this.imageHeight = 232;
    }

    @Override
    protected void init() {
        super.init();
        this.loadAllEnchantments();

        int searchX = this.leftPos + RIGHT_COL_OFFSET_X + 7;
        int searchY = this.topPos + 25;
        int searchW = RIGHT_COL_W - 14;
        this.searchBox = new EditBox(
                this.font, searchX, searchY, searchW, 12,
                Component.translatable("lizi_enchantments.inscription.search")
        );
        this.searchBox.setBordered(false);
        this.searchBox.setTextColor(TEXT_PRIMARY);
        this.searchBox.setHint(Component.translatable("lizi_enchantments.inscription.search_hint")
                .withStyle(ChatFormatting.GRAY));
        this.searchBox.setValue(this.searchQuery);
        this.searchBox.setResponder(text -> {
            this.searchQuery = text;
            this.rebuildDisplayedList(this.menu.getTargetItem(), false);
        });
        this.addRenderableWidget(this.searchBox);
        this.sortInitialized = false;
        this.rebuildDisplayedList(this.menu.getTargetItem(), false);
    }

    private void loadAllEnchantments() {
        this.allEnchantments.clear();
        if (this.minecraft == null || this.minecraft.level == null) {
            return;
        }
        Optional<Registry<Enchantment>> regOpt = this.minecraft.level.registryAccess().registry(Registries.ENCHANTMENT);
        if (regOpt.isEmpty()) {
            return;
        }
        Registry<Enchantment> reg = regOpt.get();
        reg.holders().forEach(holder -> {
            ResourceLocation id = holder.key().location();
            String displayName = holder.value().description().getString();
            String modLabel = this.resolveModDisplayName(id.getNamespace());
            int maxLv = Math.max(1, holder.value().getMaxLevel());
            boolean isLizi = id.getNamespace().startsWith("lizi_");
            PinyinSearchHelper.SearchIndex index = PinyinSearchHelper.buildIndex(
                    displayName, id.toString(), id.getPath(), modLabel
            );
            this.allEnchantments.add(new EnchantmentRecord(
                    id, holder, displayName, modLabel, maxLv, isLizi, index
            ));
        });
        this.allEnchantments.sort(FIXED_SECONDARY_ORDER);
    }

    private String resolveModDisplayName(String namespace) {
        return this.modNameCache.computeIfAbsent(namespace, ns -> {
            if ("minecraft".equals(ns)) {
                return "Minecraft";
            }
            return ModList.get().getModContainerById(ns)
                    .map(c -> c.getModInfo().getDisplayName())
                    .orElse(ns);
        });
    }

    /**
     * 规范化槽位 0 物品的排序键：空物品、普通书、附魔书均视为同等优先级（{@link Items#AIR}），
     * 避免普通书首次附魔转化为附魔书时引起无意义的列表重排。
     */
    private static Item computeSortKeyItem(ItemStack stack) {
        if (stack.isEmpty() || stack.is(Items.BOOK) || stack.is(Items.ENCHANTED_BOOK)) {
            return Items.AIR;
        }
        return stack.getItem();
    }

    /**
     * 按稳定规则重算列表顺序：
     * 1. 若槽位 0 放入具体装备/工具，适配附魔（{@code supportsEnchantment}）排在上方，不适配排在下方；
     *    若槽位 0 为空/普通书/附魔书，则全部视为同等优先级；
     * 2. 同组内严格按 {@link #FIXED_SECONDARY_ORDER} 固定排序，绝不按“是否已附魔”动态置顶。
     */
    private void rebuildDisplayedList(ItemStack targetItem, boolean resetScrollOnItemSwap) {
        Item sortKey = computeSortKeyItem(targetItem);
        this.cachedSortKeyItem = sortKey;
        this.sortInitialized = true;

        String normalizedQuery = PinyinSearchHelper.normalizeQuery(this.searchQuery);
        boolean checkItemCompatibility = sortKey != Items.AIR;

        List<SortedEntry> compatible = new ArrayList<>();
        List<SortedEntry> incompatible = new ArrayList<>();

        for (EnchantmentRecord rec : this.allEnchantments) {
            if (this.liziSeriesOnly && !rec.isLiziSeries) {
                continue;
            }
            if (!normalizedQuery.isEmpty() && !rec.searchIndex.matches(normalizedQuery)) {
                continue;
            }
            boolean supported = !checkItemCompatibility || targetItem.supportsEnchantment(rec.holder);
            if (supported) {
                compatible.add(new SortedEntry(rec, true));
            } else {
                incompatible.add(new SortedEntry(rec, false));
            }
        }

        this.displayedEntries.clear();
        this.displayedEntries.addAll(compatible);
        this.firstIncompatibleIndex = (!compatible.isEmpty() && !incompatible.isEmpty())
                ? compatible.size()
                : -1;
        this.displayedEntries.addAll(incompatible);

        if (resetScrollOnItemSwap) {
            this.scrollOffset = 0.0F;
            this.targetScroll = 0.0F;
        } else {
            this.clampScroll();
        }
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        this.fixedClickZones.clear();
        this.listClickZones.clear();
        this.hoveredTooltipLines = null;

        ItemStack targetItem = this.menu.getTargetItem();
        // 仅当槽位 0 装备类型发生切换时重算稳定排序，单次增减等级/应用/移除绝不触发重排
        Item currentSortKey = computeSortKeyItem(targetItem);
        if (!this.sortInitialized || currentSortKey != this.cachedSortKeyItem) {
            this.rebuildDisplayedList(targetItem, true);
        }

        this.scrollOffset = Mth.lerp(0.32F, this.scrollOffset, this.targetScroll);

        int x = this.leftPos;
        int y = this.topPos;
        ItemEnchantments activeEnchants = targetItem.isEmpty()
                ? ItemEnchantments.EMPTY
                : EnchantmentHelper.getEnchantmentsForCrafting(targetItem);

        // 外层主底板（开发者模式时边框切为高辨识度琥珀/警示红微光）
        int outerBorder = this.devMode ? BORDER_DEV : BORDER_GOLD;
        LiziGuiRenderApi.drawArcanePanel(g, x - 3, y - 3, this.imageWidth + 6, this.imageHeight + 6, 7.0F,
                PANEL_OUTER_TOP, PANEL_OUTER_BOTTOM, outerBorder, true);
        LiziGuiRenderApi.drawArcanePanel(g, x, y, this.imageWidth, this.imageHeight, 5.0F,
                PANEL_INNER_TOP, PANEL_INNER_BOTTOM, BORDER_SUBTLE, false);

        this.renderLeftColumn(g, x, y, targetItem, activeEnchants, mouseX, mouseY);
        this.renderRightColumn(g, x, y, targetItem, activeEnchants, mouseX, mouseY);

        g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private void renderLeftColumn(
            GuiGraphics g,
            int x,
            int y,
            ItemStack targetItem,
            ItemEnchantments activeEnchants,
            int mouseX,
            int mouseY
    ) {
        int lx = x + LEFT_COL_OFFSET_X;
        int ly = y + 6;
        int lw = LEFT_COL_W;
        int lh = this.imageHeight - 12;

        LiziGuiRenderApi.drawArcanePanel(g, lx, ly, lw, lh, 4.0F,
                0xD80D1320, 0xE20A0F1A, BORDER_SUBTLE, false);

        // 顶部标题与星辉分隔线
        Component header = this.devMode
                ? Component.translatable("lizi_enchantments.inscription.creative.header_dev")
                : Component.translatable("lizi_enchantments.inscription.creative.header");
        g.drawCenteredString(this.font, header, lx + lw / 2, ly + 5, this.devMode ? BORDER_DEV_AMBER : TEXT_GOLD);
        LiziGuiRenderApi.drawGlowLine(g, lx + 8, ly + 17, lx + lw - 8, ly + 17,
                1.0F, this.devMode ? 0xAAEE5A42 : 0x3370F3FF, this.devMode ? 0xCCF59E0B : 0xAAE8C056, true);

        // 槽位 0 高亮祭坛底座
        int slotX = x + CreativeInscriptionMenu.TARGET_SLOT_X;
        int slotY = y + CreativeInscriptionMenu.TARGET_SLOT_Y;
        int pedestalBorder = this.devMode ? BORDER_DEV : (targetItem.isEmpty() ? 0xCC70C8E8 : BORDER_GOLD);
        LiziGuiRenderApi.drawArcanePanel(g, slotX - 5, slotY - 5, 26, 26, 4.0F,
                0xCC162136, 0xCC0D1422, pedestalBorder, true);
        LiziGuiRenderApi.drawArcanePanel(g, slotX - 1, slotY - 1, 18, 18, 1.5F,
                SLOT_BG_TOP, SLOT_BG_BOTTOM, 0xAA4CC9F0, false);

        // 槽位下方状态提示（物品名 + 当前附魔数）
        if (targetItem.isEmpty()) {
            g.drawCenteredString(this.font, Component.translatable("lizi_enchantments.inscription.hint.put_item"),
                    lx + lw / 2, y + 67, TEXT_TERTIARY);
        } else {
            String summary = this.font.plainSubstrByWidth(targetItem.getHoverName().getString(), lw - 52);
            Component countTag = Component.translatable("lizi_enchantments.inscription.enchant_count", activeEnchants.size());
            String line = summary + " · " + countTag.getString();
            g.drawCenteredString(this.font, this.font.plainSubstrByWidth(line, lw - 10),
                    lx + lw / 2, y + 67, activeEnchants.isEmpty() ? TEXT_BODY : TEXT_GOLD);
        }

        // 2 个宽敞的物品级操作按钮：清空全部 / 导出附魔书（批量操作统一集中在右侧底部批量条）
        int btnY = y + 81;
        int btnH = 16;
        int gap = 4;
        int halfBtnW = (lw - 10 - gap) / 2;
        int btn1X = lx + 5;
        int btn2X = btn1X + halfBtnW + gap;

        boolean hasAnyEnchant = !activeEnchants.isEmpty();

        drawCompactActionButton(
                g, btn1X, btnY, halfBtnW, btnH,
                Component.translatable("lizi_enchantments.inscription.btn.clear_all"),
                hasAnyEnchant, 0xDD4A2230, 0xDD321520, 0xFFD97745, 0xFFFFB4A2,
                List.of(Component.translatable(hasAnyEnchant
                        ? "lizi_enchantments.inscription.btn.clear_all.tooltip"
                        : "lizi_enchantments.inscription.btn.clear_all.tooltip_disabled")),
                mouseX, mouseY,
                button -> {
                    if (button != 0) {
                        return;
                    }
                    this.playUiClick(0.9F);
                    PacketDistributor.sendToServer(CreativeInscriptionActionPayload.clearAll());
                }
        );

        drawCompactActionButton(
                g, btn2X, btnY, halfBtnW, btnH,
                Component.translatable("lizi_enchantments.inscription.btn.export_book"),
                hasAnyEnchant, 0xDD1A3B58, 0xDD11273C, 0xFF70F3FF, TEXT_PRIMARY,
                List.of(Component.translatable(hasAnyEnchant
                        ? "lizi_enchantments.inscription.btn.export_book.tooltip"
                        : "lizi_enchantments.inscription.btn.export_book.tooltip_disabled")),
                mouseX, mouseY,
                button -> {
                    if (button != 0) {
                        return;
                    }
                    this.playUiClick(1.2F);
                    PacketDistributor.sendToServer(CreativeInscriptionActionPayload.exportBook());
                }
        );

        // 快捷操作提示卡片（随开发者模式动态切换步进说明）
        int hintY = y + 102;
        int hintH = 34;
        int hintBorder = this.devMode ? 0xCCEE5A42 : 0x773B4E6B;
        int hintTop = this.devMode ? 0xCC2C151B : 0xB8111827;
        int hintBot = this.devMode ? 0xCC1E0F14 : 0xC40D1320;
        LiziGuiRenderApi.drawArcanePanel(g, lx + 5, hintY, lw - 10, hintH, 2.5F, hintTop, hintBot, hintBorder, false);
        Component line1 = Component.translatable(this.devMode
                ? "lizi_enchantments.inscription.hint.dev_line1"
                : "lizi_enchantments.inscription.hint.normal_line1");
        Component line2 = Component.translatable(this.devMode
                ? "lizi_enchantments.inscription.hint.dev_line2"
                : "lizi_enchantments.inscription.hint.normal_line2");
        g.drawCenteredString(this.font, this.font.plainSubstrByWidth(line1.getString(), lw - 18),
                lx + lw / 2, hintY + 6, this.devMode ? TEXT_WARN : TEXT_BODY);
        g.drawCenteredString(this.font, this.font.plainSubstrByWidth(line2.getString(), lw - 18),
                lx + lw / 2, hintY + 19, this.devMode ? TEXT_DANGER : TEXT_TERTIARY);

        // 玩家 36 格背包面板与槽位底框
        LiziGuiRenderApi.drawArcanePanel(g, lx + 3, y + CreativeInscriptionMenu.PLAYER_INV_Y - 4,
                lw - 6, 81, 3.0F, 0xB80A0E18, 0xC8080C15, 0x883B4E6B, false);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                drawSlotFrame(g, x + CreativeInscriptionMenu.PLAYER_INV_X + col * 18 - 1,
                        y + CreativeInscriptionMenu.PLAYER_INV_Y + row * 18 - 1, 0x663B4E6B);
            }
        }
        for (int col = 0; col < 9; col++) {
            drawSlotFrame(g, x + CreativeInscriptionMenu.PLAYER_INV_X + col * 18 - 1,
                    y + CreativeInscriptionMenu.PLAYER_HOTBAR_Y - 1, 0x884A6285);
        }
    }

    private void renderRightColumn(
            GuiGraphics g,
            int x,
            int y,
            ItemStack targetItem,
            ItemEnchantments activeEnchants,
            int mouseX,
            int mouseY
    ) {
        int rx = x + RIGHT_COL_OFFSET_X;
        int ry = y + 6;
        int rw = RIGHT_COL_W;
        int rh = this.imageHeight - 12;

        // 右侧主面板：开发者模式开启时切换为琥珀/警示红高亮边框
        int rightBorder = this.devMode ? BORDER_DEV : BORDER_SUBTLE;
        int rightBgTop = this.devMode ? 0xE018121B : 0xD80D1320;
        int rightBgBot = this.devMode ? 0xE6110D14 : 0xE20A0F1A;
        LiziGuiRenderApi.drawArcanePanel(g, rx, ry, rw, rh, 4.0F, rightBgTop, rightBgBot, rightBorder, false);
        if (this.devMode) {
            LiziGuiRenderApi.drawGlowLine(g, rx + 5, ry + 1, rx + rw - 5, ry + 1,
                    1.8F, BORDER_DEV_AMBER, BORDER_DEV, true);
        }

        // 顶部状态栏：条数计数 + 已勾选数/清空勾选按钮 + 右上角「生存视图」按钮
        Component countLabel = Component.translatable("lizi_enchantments.inscription.list_count", this.displayedEntries.size());
        g.drawString(this.font, countLabel, rx + 6, ry + 5, TEXT_TERTIARY, false);

        Component switchLabel = Component.translatable("lizi_enchantments.inscription.btn.to_survival");
        int swW = this.font.width(switchLabel) + 8;
        int swH = 13;
        int swX = rx + rw - 5 - swW;
        int swY = ry + 3;
        boolean swHov = isInside(mouseX, mouseY, swX, swY, swW, swH);
        LiziGuiRenderApi.drawArcanePanel(g, swX, swY, swW, swH, 2.0F,
                swHov ? 0xEE234268 : CARD_BG_TOP, CARD_BG_BOTTOM,
                swHov ? BORDER_GOLD : BORDER_SUBTLE, false);
        g.drawCenteredString(this.font, switchLabel, swX + swW / 2, swY + 3, swHov ? TEXT_GOLD : TEXT_BODY);
        if (swHov) {
            this.hoveredTooltipLines = List.of(Component.translatable("lizi_enchantments.inscription.btn.to_survival.tooltip"));
        }
        this.fixedClickZones.add(new ClickZone(swX, swY, swW, swH, button -> {
            if (button != 0) {
                return;
            }
            this.playUiClick(1.05F);
            PacketDistributor.sendToServer(new SwitchInscriptionModePayload(this.menu.getBlockPos(), true));
        }));

        // 极简「已选 N / 清空勾选」胶囊按钮（紧邻生存视图左侧）
        int selCount = this.selectedEnchantments.size();
        Component selLabel = selCount > 0
                ? Component.translatable("lizi_enchantments.inscription.btn.clear_selection_count", selCount)
                : Component.translatable("lizi_enchantments.inscription.selected_zero");
        int selW = this.font.width(selLabel) + 8;
        int selX = swX - 4 - selW;
        boolean selHov = isInside(mouseX, mouseY, selX, swY, selW, swH);
        if (selCount > 0) {
            int selTop = selHov ? 0xEE2A4F6B : (this.devMode ? 0xDD4D1E22 : 0xDD17374F);
            int selBot = this.devMode ? 0xDD321417 : 0xDD0F2436;
            int selBdr = selHov ? TEXT_GOLD : (this.devMode ? BORDER_DEV_AMBER : 0xFF70F3FF);
            LiziGuiRenderApi.drawArcanePanel(g, selX, swY, selW, swH, 2.0F, selTop, selBot, selBdr, false);
            g.drawCenteredString(this.font, selLabel, selX + selW / 2, swY + 3,
                    this.devMode ? 0xFFFFD166 : 0xFF9DF6FF);
            if (selHov) {
                this.hoveredTooltipLines = List.of(
                        Component.translatable("lizi_enchantments.inscription.btn.clear_selection.tooltip", selCount)
                );
            }
            this.fixedClickZones.add(new ClickZone(selX, swY, selW, swH, button -> {
                if (button != 0) {
                    return;
                }
                this.selectedEnchantments.clear();
                this.playUiClick(0.92F);
            }));
        } else {
            LiziGuiRenderApi.drawArcanePanel(g, selX, swY, selW, swH, 2.0F,
                    0x880F1624, 0x880B101B, 0x55314159, false);
            g.drawCenteredString(this.font, selLabel, selX + selW / 2, swY + 3, TEXT_DIM);
            if (selHov) {
                this.hoveredTooltipLines = List.of(
                        Component.translatable("lizi_enchantments.inscription.btn.clear_selection.tooltip_empty")
                );
            }
        }

        // 搜索框深底边框
        if (this.searchBox != null) {
            LiziGuiRenderApi.drawArcanePanel(
                    g, this.searchBox.getX() - 2, this.searchBox.getY() - 3,
                    this.searchBox.getWidth() + 4, 15, 2.5F,
                    0xEE0A0E18, 0xEE0E1422,
                    this.searchBox.isFocused() ? 0xDD70F3FF : BORDER_SUBTLE, false
            );
        }

        // 工具栏第 2 行：范围筛选（全部附魔 / 仅栗子系列） + 开发者模式开关
        int toolY = y + 41;
        int toolH = 15;
        int halfW = (rw - 14) / 2;

        // 范围切换按钮
        int scopeX = rx + 5;
        boolean scopeHov = isInside(mouseX, mouseY, scopeX, toolY, halfW, toolH);
        int scopeTop = this.liziSeriesOnly ? 0xEE1A455A : CARD_BG_TOP;
        int scopeBot = this.liziSeriesOnly ? 0xEE112F40 : CARD_BG_BOTTOM;
        int scopeBdr = this.liziSeriesOnly ? 0xFF70F3FF : (scopeHov ? BORDER_GOLD : BORDER_SUBTLE);
        LiziGuiRenderApi.drawArcanePanel(g, scopeX, toolY, halfW, toolH, 2.0F, scopeTop, scopeBot, scopeBdr, false);
        Component scopeText = Component.translatable(this.liziSeriesOnly
                ? "lizi_enchantments.inscription.scope.lizi"
                : "lizi_enchantments.inscription.scope.all");
        g.drawCenteredString(this.font, this.font.plainSubstrByWidth(scopeText.getString(), halfW - 6),
                scopeX + halfW / 2, toolY + 4, this.liziSeriesOnly ? 0xFF9DF6FF : TEXT_BODY);
        if (scopeHov) {
            this.hoveredTooltipLines = List.of(Component.translatable("lizi_enchantments.inscription.scope.tooltip"));
        }
        this.fixedClickZones.add(new ClickZone(scopeX, toolY, halfW, toolH, button -> {
            if (button != 0) {
                return;
            }
            this.liziSeriesOnly = !this.liziSeriesOnly;
            this.scrollOffset = 0.0F;
            this.targetScroll = 0.0F;
            this.playUiClick(1.12F);
            this.rebuildDisplayedList(this.menu.getTargetItem(), true);
        }));

        // 开发者模式开关
        int devX = scopeX + halfW + 4;
        boolean devHov = isInside(mouseX, mouseY, devX, toolY, halfW, toolH);
        int devTop = this.devMode ? 0xEE5E201D : CARD_BG_TOP;
        int devBot = this.devMode ? 0xEE3F1415 : CARD_BG_BOTTOM;
        int devBdr = this.devMode ? BORDER_DEV : (devHov ? BORDER_DEV_AMBER : BORDER_SUBTLE);
        LiziGuiRenderApi.drawArcanePanel(g, devX, toolY, halfW, toolH, 2.0F, devTop, devBot, devBdr, false);
        Component devText = Component.translatable(this.devMode
                ? "lizi_enchantments.inscription.dev_mode.on"
                : "lizi_enchantments.inscription.dev_mode.off");
        g.drawCenteredString(this.font, this.font.plainSubstrByWidth(devText.getString(), halfW - 6),
                devX + halfW / 2, toolY + 4, this.devMode ? 0xFFFFD166 : TEXT_TERTIARY);
        if (devHov) {
            this.hoveredTooltipLines = List.of(
                    Component.translatable("lizi_enchantments.inscription.dev_mode.tooltip_title")
                            .withStyle(this.devMode ? ChatFormatting.GOLD : ChatFormatting.AQUA),
                    Component.translatable("lizi_enchantments.inscription.dev_mode.tooltip_desc")
                            .withStyle(ChatFormatting.GRAY)
            );
        }
        this.fixedClickZones.add(new ClickZone(devX, toolY, halfW, toolH, button -> {
            if (button != 0) {
                return;
            }
            this.devMode = !this.devMode;
            this.playUiClick(this.devMode ? 1.35F : 0.88F);
        }));

        // 可滚动附魔条目列表（Scissor 裁剪 + 视口内严格点击保护，稳定行序不跳动）
        int listX = rx + 5;
        int listW = rw - 13;
        int listTop = y + LIST_OFFSET_Y;
        int listBottom = y + this.imageHeight - LIST_BOTTOM_MARGIN;
        int listH = Math.max(1, listBottom - listTop);
        boolean mouseInList = isInside(mouseX, mouseY, listX, listTop, listW, listH);

        this.clampScrollForCount(this.displayedEntries.size());
        boolean hasItem = !targetItem.isEmpty();

        g.enableScissor(listX - 1, listTop, listX + listW + 1, listBottom);
        try {
            if (this.displayedEntries.isEmpty()) {
                g.drawCenteredString(this.font, Component.translatable("lizi_enchantments.inscription.empty_list"),
                        listX + listW / 2, listTop + listH / 2 - 4, TEXT_TERTIARY);
            } else {
                for (int i = 0; i < this.displayedEntries.size(); i++) {
                    SortedEntry entry = this.displayedEntries.get(i);
                    int rowY = listTop + i * ROW_H - Math.round(this.scrollOffset);
                    if (rowY + ROW_H < listTop || rowY > listBottom) {
                        continue;
                    }
                    // 适配与不适配分组之间的轻量视觉分隔线（不改变行高与坐标）
                    if (i == this.firstIncompatibleIndex) {
                        g.fill(listX + 3, rowY - 1, listX + listW - 3, rowY, 0xAA64748B);
                    }
                    int currentLv = hasItem ? activeEnchants.getLevel(entry.record.holder) : 0;
                    boolean conflicts = hasItem && currentLv <= 0 && hasConflictOnItem(activeEnchants, entry.record.holder);
                    RowState row = new RowState(entry.record, currentLv, entry.supported, conflicts);
                    this.renderEnchantmentRow(g, row, targetItem, listX, rowY, listW, mouseX, mouseY, mouseInList);
                }
            }
        } finally {
            g.disableScissor();
        }

        // 右侧细滚动条
        float maxScroll = this.getMaxScrollForCount(this.displayedEntries.size());
        if (maxScroll > 1.0F) {
            int barX = rx + rw - 5;
            int contentH = this.displayedEntries.size() * ROW_H;
            int barH = Math.max(18, (int) (listH * ((float) listH / contentH)));
            int barY = listTop + (int) ((listH - barH) * (this.scrollOffset / maxScroll));
            g.fill(barX, listTop, barX + 2, listBottom, 0x443B4E6B);
            g.fill(barX, barY, barX + 2, barY + barH, this.devMode ? BORDER_DEV : 0xDD70F3FF);
        }

        // 底部批量快捷操作条（当已勾选数量 > 0 且放入物品时高亮激活）
        this.renderBottomBatchBar(g, rx, y + this.imageHeight - BATCH_BAR_OFFSET_FROM_BOTTOM, rw, targetItem, mouseX, mouseY);
    }

    private void renderBottomBatchBar(
            GuiGraphics g,
            int rx,
            int barY,
            int rw,
            ItemStack targetItem,
            int mouseX,
            int mouseY
    ) {
        int barX = rx + 5;
        int barW = rw - 10;
        boolean hasItem = !targetItem.isEmpty();
        int selCount = this.selectedEnchantments.size();
        boolean batchReady = hasItem && selCount > 0;

        // 顶部柔和分割光带
        LiziGuiRenderApi.drawGlowLine(g, barX, barY - 2, barX + barW, barY - 2,
                1.0F, batchReady ? (this.devMode ? 0xCCEE5A42 : 0xAA70F3FF) : 0x443B4E6B,
                batchReady ? (this.devMode ? 0xCCF59E0B : 0xAAE8C056) : 0x443B4E6B, true);

        int gap = 3;
        int wMinus = 40;
        int wPlus = 40;
        int wMax = 48;
        int wRemove = barW - wMinus - wPlus - wMax - gap * 3;

        int xMinus = barX;
        int xPlus = xMinus + wMinus + gap;
        int xMax = xPlus + wPlus + gap;
        int xRemove = xMax + wMax + gap;

        // 1. 批量 [-]
        List<Component> minusTips = buildBatchMinusTooltip(batchReady, hasItem, selCount);
        drawCompactActionButton(
                g, xMinus, barY, wMinus, BATCH_BAR_H,
                Component.translatable("lizi_enchantments.inscription.btn.batch_minus"),
                batchReady,
                0xDD441E30, 0xDD2C1320, 0xFFD9778C, 0xFFFFD6DF,
                minusTips, mouseX, mouseY,
                button -> this.handleBatchMinusClick(button)
        );

        // 2. 批量 [+]
        List<Component> plusTips = buildBatchPlusTooltip(batchReady, hasItem, selCount);
        drawCompactActionButton(
                g, xPlus, barY, wPlus, BATCH_BAR_H,
                Component.translatable("lizi_enchantments.inscription.btn.batch_plus"),
                batchReady,
                this.devMode ? 0xDD63251D : 0xDD1A3E5E,
                this.devMode ? 0xDD401712 : 0xDD102940,
                this.devMode ? BORDER_DEV : 0xFF70F3FF,
                this.devMode ? 0xFFFFD166 : TEXT_PRIMARY,
                plusTips, mouseX, mouseY,
                button -> this.handleBatchPlusClick(button)
        );

        // 3. 批量满级
        List<Component> maxTips = buildBatchMaxTooltip(batchReady, hasItem, selCount);
        drawCompactActionButton(
                g, xMax, barY, wMax, BATCH_BAR_H,
                Component.translatable("lizi_enchantments.inscription.btn.batch_max"),
                batchReady,
                this.devMode ? 0xDD5B3412 : 0xDD273854,
                this.devMode ? 0xDD3D210B : 0xDD182438,
                this.devMode ? BORDER_DEV_AMBER : BORDER_GOLD,
                TEXT_GOLD,
                maxTips, mouseX, mouseY,
                button -> this.handleBatchMaxClick(button)
        );

        // 4. 批量祛魔
        List<Component> removeTips = buildBatchRemoveTooltip(batchReady, hasItem, selCount);
        drawCompactActionButton(
                g, xRemove, barY, wRemove, BATCH_BAR_H,
                Component.translatable("lizi_enchantments.inscription.btn.batch_remove"),
                batchReady,
                0xDD5A1F2D, 0xDD3F141F, 0xFFFF6B7A, 0xFFFFD6DF,
                removeTips, mouseX, mouseY,
                button -> {
                    if (button != 0) {
                        return;
                    }
                    this.playUiClick(0.92F);
                    PacketDistributor.sendToServer(
                            CreativeInscriptionActionPayload.batchRemove(List.copyOf(this.selectedEnchantments))
                    );
                }
        );
    }

    private void handleBatchMinusClick(int button) {
        if (this.selectedEnchantments.isEmpty()) {
            return;
        }
        List<ResourceLocation> ids = List.copyOf(this.selectedEnchantments);
        boolean shift = Screen.hasShiftDown();
        boolean ctrl = Screen.hasControlDown();
        if (this.devMode) {
            if (button == 1 || (ctrl && shift)) {
                this.playUiClick(0.88F);
                PacketDistributor.sendToServer(CreativeInscriptionActionPayload.batchRemove(ids));
                return;
            }
            if (button != 0) {
                return;
            }
            int step = ctrl ? -50 : (shift ? -10 : -1);
            this.playUiClick(0.95F);
            PacketDistributor.sendToServer(CreativeInscriptionActionPayload.batchDeltaLevel(ids, step, true));
        } else {
            if (button != 0) {
                return;
            }
            if (shift) {
                this.playUiClick(0.90F);
                PacketDistributor.sendToServer(CreativeInscriptionActionPayload.batchRemove(ids));
            } else {
                this.playUiClick(0.96F);
                PacketDistributor.sendToServer(CreativeInscriptionActionPayload.batchDeltaLevel(ids, -1, false));
            }
        }
    }

    private void handleBatchPlusClick(int button) {
        if (this.selectedEnchantments.isEmpty()) {
            return;
        }
        List<ResourceLocation> ids = List.copyOf(this.selectedEnchantments);
        boolean shift = Screen.hasShiftDown();
        boolean ctrl = Screen.hasControlDown();
        if (this.devMode) {
            if (button == 1 || (ctrl && shift)) {
                this.playUiClick(1.32F);
                PacketDistributor.sendToServer(CreativeInscriptionActionPayload.batchSetFixedLevel(ids, 255, true));
                return;
            }
            if (button != 0) {
                return;
            }
            int step = ctrl ? 50 : (shift ? 10 : 1);
            this.playUiClick(1.22F);
            PacketDistributor.sendToServer(CreativeInscriptionActionPayload.batchDeltaLevel(ids, step, true));
        } else {
            if (button != 0) {
                return;
            }
            if (shift) {
                this.playUiClick(1.18F);
                PacketDistributor.sendToServer(CreativeInscriptionActionPayload.batchSetMax(ids, false));
            } else {
                this.playUiClick(1.12F);
                PacketDistributor.sendToServer(CreativeInscriptionActionPayload.batchDeltaLevel(ids, 1, false));
            }
        }
    }

    private void handleBatchMaxClick(int button) {
        if (this.selectedEnchantments.isEmpty()) {
            return;
        }
        List<ResourceLocation> ids = List.copyOf(this.selectedEnchantments);
        if (this.devMode) {
            boolean to255 = button == 1 || Screen.hasControlDown() || Screen.hasShiftDown();
            if (button != 0 && button != 1) {
                return;
            }
            if (to255) {
                this.playUiClick(1.35F);
                PacketDistributor.sendToServer(CreativeInscriptionActionPayload.batchSetFixedLevel(ids, 255, true));
            } else {
                this.playUiClick(1.18F);
                PacketDistributor.sendToServer(CreativeInscriptionActionPayload.batchSetMax(ids, true));
            }
        } else {
            if (button != 0) {
                return;
            }
            this.playUiClick(1.18F);
            PacketDistributor.sendToServer(CreativeInscriptionActionPayload.batchSetMax(ids, false));
        }
    }

    private List<Component> buildBatchMinusTooltip(boolean batchReady, boolean hasItem, int selCount) {
        if (!batchReady) {
            return List.of(Component.translatable(hasItem
                    ? "lizi_enchantments.inscription.batch.tooltip_select_first"
                    : "lizi_enchantments.inscription.batch.tooltip_put_item_first").withStyle(ChatFormatting.GRAY));
        }
        return List.of(
                Component.translatable("lizi_enchantments.inscription.btn.batch_minus.tooltip_title", selCount)
                        .withStyle(ChatFormatting.GOLD),
                Component.translatable(this.devMode
                                ? "lizi_enchantments.inscription.btn.batch_minus.tooltip_dev"
                                : "lizi_enchantments.inscription.btn.batch_minus.tooltip_normal")
                        .withStyle(ChatFormatting.GRAY)
        );
    }

    private List<Component> buildBatchPlusTooltip(boolean batchReady, boolean hasItem, int selCount) {
        if (!batchReady) {
            return List.of(Component.translatable(hasItem
                    ? "lizi_enchantments.inscription.batch.tooltip_select_first"
                    : "lizi_enchantments.inscription.batch.tooltip_put_item_first").withStyle(ChatFormatting.GRAY));
        }
        return List.of(
                Component.translatable("lizi_enchantments.inscription.btn.batch_plus.tooltip_title", selCount)
                        .withStyle(this.devMode ? ChatFormatting.GOLD : ChatFormatting.AQUA),
                Component.translatable(this.devMode
                                ? "lizi_enchantments.inscription.btn.batch_plus.tooltip_dev"
                                : "lizi_enchantments.inscription.btn.batch_plus.tooltip_normal")
                        .withStyle(ChatFormatting.GRAY)
        );
    }

    private List<Component> buildBatchMaxTooltip(boolean batchReady, boolean hasItem, int selCount) {
        if (!batchReady) {
            return List.of(Component.translatable(hasItem
                    ? "lizi_enchantments.inscription.batch.tooltip_select_first"
                    : "lizi_enchantments.inscription.batch.tooltip_put_item_first").withStyle(ChatFormatting.GRAY));
        }
        return List.of(
                Component.translatable("lizi_enchantments.inscription.btn.batch_max.tooltip_title", selCount)
                        .withStyle(ChatFormatting.GOLD),
                Component.translatable(this.devMode
                                ? "lizi_enchantments.inscription.btn.batch_max.tooltip_dev"
                                : "lizi_enchantments.inscription.btn.batch_max.tooltip_normal")
                        .withStyle(ChatFormatting.GRAY)
        );
    }

    private List<Component> buildBatchRemoveTooltip(boolean batchReady, boolean hasItem, int selCount) {
        if (!batchReady) {
            return List.of(Component.translatable(hasItem
                    ? "lizi_enchantments.inscription.batch.tooltip_select_first"
                    : "lizi_enchantments.inscription.batch.tooltip_put_item_first").withStyle(ChatFormatting.GRAY));
        }
        return List.of(
                Component.translatable("lizi_enchantments.inscription.btn.batch_remove.tooltip_count", selCount)
                        .withStyle(ChatFormatting.RED)
        );
    }

    private static boolean hasConflictOnItem(ItemEnchantments activeEnchants, Holder<Enchantment> target) {
        for (Holder<Enchantment> existing : activeEnchants.keySet()) {
            if (!existing.equals(target) && !Enchantment.areCompatible(existing, target)) {
                return true;
            }
        }
        return false;
    }

    private void renderEnchantmentRow(
            GuiGraphics g,
            RowState row,
            ItemStack targetItem,
            int x,
            int y,
            int w,
            int mouseX,
            int mouseY,
            boolean mouseInList
    ) {
        int h = ROW_H - 2;
        boolean hasItem = !targetItem.isEmpty();
        boolean isActive = row.currentLevel > 0;
        boolean overLimit = row.currentLevel > row.record.maxLevel;
        boolean checked = this.selectedEnchantments.contains(row.record.id);
        boolean rowHov = mouseInList && isInside(mouseX, mouseY, x, y, w, h);

        // 背景底色：区分已附魔 / 已勾选 / 适配 / 不适配（微弱底色区分，稳定不跳动）
        int bgTop;
        int bgBot;
        int bdr;
        if (isActive) {
            bgTop = overLimit ? 0xCC3B1A26 : 0xCC19324D;
            bgBot = overLimit ? 0xCC29121B : 0xCC122338;
            bdr = overLimit ? BORDER_DEV : (checked ? BORDER_GOLD : 0xAA70F3FF);
        } else if (!row.supported && hasItem && !this.devMode) {
            bgTop = rowHov ? 0x88131A29 : 0x620B0F18;
            bgBot = rowHov ? 0x880E1320 : 0x62080B12;
            bdr = checked ? 0xAA70F3FF : (rowHov ? 0x77435570 : 0x40242F42);
        } else {
            bgTop = rowHov ? 0xAA18243A : (checked ? 0x9916283E : 0x8C121A2B);
            bgBot = rowHov ? 0xAA121B2D : (checked ? 0x99101E30 : 0x8C0D1320);
            bdr = checked ? (this.devMode ? BORDER_DEV_AMBER : 0xCC70F3FF) : (rowHov ? 0xAA4A6285 : 0x55293548);
        }
        LiziGuiRenderApi.drawArcanePanel(g, x, y, w, h, 2.0F, bgTop, bgBot, bdr, false);

        // 1. 左侧全量勾选框（任意附魔均可勾选参与批量调整/满级/祛魔）
        int cbX = x + 4;
        int cbY = y + 4;
        int cbSize = 11;
        boolean cbHov = mouseInList && isInside(mouseX, mouseY, cbX, cbY, cbSize, cbSize);
        int cbBdr = checked
                ? (this.devMode ? BORDER_DEV_AMBER : 0xFF70F3FF)
                : (cbHov ? TEXT_GOLD : BORDER_SUBTLE);
        int cbBg = checked
                ? (this.devMode ? 0xDD5A2024 : 0xDD1A4763)
                : (cbHov ? 0xCC19253B : 0xCC0D1320);
        LiziGuiRenderApi.drawArcanePanel(g, cbX, cbY, cbSize, cbSize, 1.5F, cbBg, cbBg, cbBdr, false);
        if (checked) {
            g.drawCenteredString(this.font, "✓", cbX + cbSize / 2 + 1, cbY + 2,
                    this.devMode ? 0xFFFFD166 : 0xFF9DF6FF);
        }
        this.listClickZones.add(new ClickZone(cbX, cbY, cbSize, cbSize, button -> {
            if (button != 0) {
                return;
            }
            if (!this.selectedEnchantments.remove(row.record.id)) {
                this.selectedEnchantments.add(row.record.id);
            }
            this.playUiClick(1.12F);
        }));

        // 2. 右侧单行等级调控控件：[-] [等级] [+]
        int btnSize = 12;
        int levelBoxW = 22;
        int ctrlTotalW = btnSize * 2 + levelBoxW + 4;
        int minusX = x + w - ctrlTotalW - 3;
        int lvX = minusX + btnSize + 2;
        int plusX = lvX + levelBoxW + 2;
        int ctrlY = y + 4;

        int maxAllowed = this.devMode ? 255 : row.record.maxLevel;
        boolean canDecrease = hasItem && row.currentLevel > 0;
        boolean canIncrease = hasItem
                && (this.devMode || row.supported)
                && row.currentLevel < maxAllowed;

        // [-] 按钮
        boolean minusHov = canDecrease && mouseInList && isInside(mouseX, mouseY, minusX, ctrlY, btnSize, 12);
        LiziGuiRenderApi.drawArcanePanel(g, minusX, ctrlY, btnSize, 12, 1.5F,
                canDecrease ? (minusHov ? 0xEE5C2438 : 0xCC291724) : 0x66101520,
                0xCC111622,
                canDecrease ? (minusHov ? 0xFFFF8FA3 : 0xAAC9647A) : 0x442A3548, false);
        g.drawCenteredString(this.font, "-", minusX + btnSize / 2, ctrlY + 2,
                canDecrease ? TEXT_PRIMARY : TEXT_DIM);
        if (canDecrease) {
            this.listClickZones.add(new ClickZone(minusX, ctrlY, btnSize, 12, button -> {
                if (button != 0) {
                    return;
                }
                int nextLv = computeNextLevel(row.currentLevel, row.record.maxLevel, false);
                this.sendSetLevel(row.record.id, nextLv);
            }));
        }

        // 当前等级显示
        String lvText = row.currentLevel <= 0
                ? "—"
                : (row.currentLevel <= ROMAN.length ? ROMAN[row.currentLevel - 1] : String.valueOf(row.currentLevel));
        int lvCol = row.currentLevel <= 0
                ? TEXT_DIM
                : (overLimit ? 0xFFFF8FA3 : TEXT_GOLD);
        g.drawCenteredString(this.font, lvText, lvX + levelBoxW / 2, ctrlY + 2, lvCol);

        // [+] 按钮
        boolean plusHov = canIncrease && mouseInList && isInside(mouseX, mouseY, plusX, ctrlY, btnSize, 12);
        int plusTop = canIncrease
                ? (this.devMode ? (plusHov ? 0xEE6E2A1E : 0xCC3B1B18) : (plusHov ? 0xEE23476E : 0xCC162B45))
                : 0x66101520;
        int plusBdr = canIncrease
                ? (this.devMode ? (plusHov ? BORDER_DEV_AMBER : BORDER_DEV) : (plusHov ? 0xFF70F3FF : 0xAA4CC9F0))
                : 0x442A3548;
        LiziGuiRenderApi.drawArcanePanel(g, plusX, ctrlY, btnSize, 12, 1.5F,
                plusTop, 0xCC111622, plusBdr, false);
        g.drawCenteredString(this.font, "+", plusX + btnSize / 2, ctrlY + 2,
                canIncrease ? TEXT_PRIMARY : TEXT_DIM);
        if (canIncrease) {
            this.listClickZones.add(new ClickZone(plusX, ctrlY, btnSize, 12, button -> {
                if (button != 0) {
                    return;
                }
                int nextLv = computeNextLevel(row.currentLevel, row.record.maxLevel, true);
                this.sendSetLevel(row.record.id, nextLv);
            }));
        }

        // 3. 中间文本区：附魔名 + 模组简标 + 兼容/互斥状态提示
        int textX = cbX + cbSize + 4;
        int textMaxW = Math.max(24, minusX - textX - 3);
        int nameCol;
        String statusPrefix = "";
        if (isActive) {
            nameCol = overLimit ? 0xFFFFB4A2 : TEXT_GOLD;
        } else if (!hasItem || this.devMode) {
            nameCol = TEXT_PRIMARY;
        } else if (!row.supported) {
            nameCol = TEXT_DIM;
            statusPrefix = "✕ ";
        } else if (row.conflicts) {
            nameCol = TEXT_WARN;
            statusPrefix = "⚠ ";
        } else {
            nameCol = TEXT_BODY;
        }

        String displayLine = this.font.plainSubstrByWidth(statusPrefix + row.record.displayName, textMaxW);
        g.drawString(this.font, displayLine, textX, y + 2, nameCol, false);

        // 副标：模组名 + 简短状态标签（微缩 0.76x 避免与主名拥挤）
        String subText = "[" + row.record.modLabel + "]";
        if (!this.devMode && hasItem && !isActive) {
            if (!row.supported) {
                subText += " · " + Component.translatable("lizi_enchantments.inscription.tag.incompatible").getString();
            } else if (row.conflicts) {
                subText += " · " + Component.translatable("lizi_enchantments.inscription.tag.conflict").getString();
            }
        } else if (overLimit) {
            subText += " · DEV";
        }
        g.pose().pushPose();
        g.pose().translate(textX, y + 12.2F, 0.0F);
        g.pose().scale(0.76F, 0.76F, 1.0F);
        int scaledMaxW = (int) (textMaxW / 0.76F);
        int subCol = (!this.devMode && hasItem && !isActive && row.conflicts)
                ? 0xFFD99B38
                : (overLimit ? TEXT_DANGER : TEXT_TERTIARY);
        g.drawString(this.font, this.font.plainSubstrByWidth(subText, scaledMaxW), 0, 0, subCol, false);
        g.pose().popPose();

        // 悬停详情 Tooltip
        if (rowHov) {
            List<Component> tips = new ArrayList<>();
            tips.add(Component.literal(row.record.displayName)
                    .withStyle(isActive ? ChatFormatting.GOLD : ChatFormatting.WHITE));
            tips.add(Component.literal(row.record.id.toString() + "  [" + row.record.modLabel + "]")
                    .withStyle(ChatFormatting.DARK_GRAY));
            tips.add(Component.translatable("lizi_enchantments.inscription.row.level_info",
                            row.currentLevel, this.devMode ? 255 : row.record.maxLevel)
                    .withStyle(ChatFormatting.AQUA));
            if (hasItem && !this.devMode && !isActive) {
                if (!row.supported) {
                    tips.add(Component.translatable("lizi_enchantments.inscription.row.incompatible_tip")
                            .withStyle(ChatFormatting.RED));
                } else if (row.conflicts) {
                    tips.add(Component.translatable("lizi_enchantments.inscription.row.conflict_tip")
                            .withStyle(ChatFormatting.YELLOW));
                }
            }
            if (cbHov) {
                tips.add(Component.translatable("lizi_enchantments.inscription.row.checkbox_tip")
                        .withStyle(ChatFormatting.GRAY));
            } else if (plusHov || minusHov) {
                tips.add(Component.translatable(this.devMode
                                ? "lizi_enchantments.inscription.row.step_dev"
                                : "lizi_enchantments.inscription.row.step_normal")
                        .withStyle(ChatFormatting.GRAY));
            }
            this.hoveredTooltipLines = tips;
        }
    }

    private int computeNextLevel(int current, int normalMax, boolean increase) {
        boolean shift = Screen.hasShiftDown();
        boolean ctrl = Screen.hasControlDown();
        if (this.devMode) {
            if (increase) {
                if (ctrl && shift) {
                    return 255;
                }
                int step = ctrl ? 50 : (shift ? 10 : 1);
                return Mth.clamp(current + step, 1, 255);
            } else {
                if (ctrl && shift) {
                    return 0;
                }
                int step = ctrl ? 50 : (shift ? 10 : 1);
                return Math.max(0, current - step);
            }
        } else {
            if (increase) {
                return shift ? normalMax : Math.min(normalMax, current + 1);
            } else {
                return shift ? 0 : Math.max(0, current - 1);
            }
        }
    }

    private void sendSetLevel(ResourceLocation enchId, int nextLevel) {
        this.playUiClick(nextLevel <= 0 ? 0.9F : (this.devMode ? 1.25F : 1.12F));
        PacketDistributor.sendToServer(CreativeInscriptionActionPayload.setLevel(enchId, nextLevel, this.devMode));
    }

    private void drawCompactActionButton(
            GuiGraphics g,
            int x,
            int y,
            int w,
            int h,
            Component label,
            boolean enabled,
            int bgTop,
            int bgBot,
            int bdrCol,
            int txtCol,
            List<Component> tooltips,
            int mouseX,
            int mouseY,
            IntConsumer action
    ) {
        boolean hov = isInside(mouseX, mouseY, x, y, w, h);
        int topC = enabled ? (hov ? LiziGuiRenderApi.lerpArgb(bgTop, 0xFF2B4A6E, 0.28F) : bgTop) : 0x99101520;
        int botC = enabled ? bgBot : 0x990C1018;
        int border = enabled ? (hov ? TEXT_GOLD : bdrCol) : 0x552E384A;
        int text = enabled ? txtCol : TEXT_DIM;
        LiziGuiRenderApi.drawArcanePanel(g, x, y, w, h, 2.0F, topC, botC, border, false);
        int textY = y + Math.max(2, (h - 8) / 2);
        g.drawCenteredString(this.font, this.font.plainSubstrByWidth(label.getString(), w - 4),
                x + w / 2, textY, text);
        if (hov) {
            this.hoveredTooltipLines = tooltips;
        }
        if (enabled) {
            this.fixedClickZones.add(new ClickZone(x, y, w, h, action));
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        // 隐藏原版默认灰色 "Inventory" 文本，界面标题已在 renderBg 统一以高对比星辉风格绘制
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        this.renderTooltip(g, mouseX, mouseY);
        if ((this.hoveredSlot == null || !this.hoveredSlot.hasItem())
                && this.hoveredTooltipLines != null
                && !this.hoveredTooltipLines.isEmpty()) {
            g.renderComponentTooltip(this.font, this.hoveredTooltipLines, mouseX, mouseY);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int mx = (int) mouseX;
        int my = (int) mouseY;

        if (button == 0 || button == 1) {
            // 1. 固定区功能按钮（清空/导出/范围/开发者模式/生存视图切换/清空勾选/底部批量操作条）
            for (ClickZone zone : this.fixedClickZones) {
                if (zone.contains(mx, my)) {
                    zone.action.accept(button);
                    return true;
                }
            }

            // 2. 右侧 Scissor 视口内附魔列表交互（严格校验鼠标位于视口内，防止误点滚出视野的隐藏条目）
            if (button == 0) {
                int listX = this.leftPos + RIGHT_COL_OFFSET_X + 5;
                int listW = RIGHT_COL_W - 13;
                int listTop = this.topPos + LIST_OFFSET_Y;
                int listBottom = this.topPos + this.imageHeight - LIST_BOTTOM_MARGIN;
                if (isInside(mx, my, listX, listTop, listW, listBottom - listTop)) {
                    for (ClickZone zone : this.listClickZones) {
                        if (zone.contains(mx, my)) {
                            zone.action.accept(button);
                            return true;
                        }
                    }
                }
            }
        }

        // 点击搜索框外区域时取消聚焦，避免吞掉后续按键
        if (this.searchBox != null && this.searchBox.isFocused()
                && !isInside(mx, my, this.searchBox.getX() - 2, this.searchBox.getY() - 3,
                this.searchBox.getWidth() + 4, 15)) {
            this.searchBox.setFocused(false);
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int rx = this.leftPos + RIGHT_COL_OFFSET_X;
        int listTop = this.topPos + LIST_OFFSET_Y;
        int listBottom = this.topPos + this.imageHeight - LIST_BOTTOM_MARGIN;
        if (mouseX >= rx && mouseX <= rx + RIGHT_COL_W && mouseY >= listTop && mouseY <= listBottom) {
            this.targetScroll -= (float) (scrollY * 26.0D);
            this.clampScroll();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (this.searchBox != null && this.searchBox.isFocused()) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                this.searchBox.setFocused(false);
                return true;
            }
            // 搜索框聚焦时拦截 E/Q/1-9 等容器快捷键，确保可正常输入任意字符
            return this.searchBox.keyPressed(keyCode, scanCode, modifiers) || this.searchBox.canConsumeInput();
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    private void clampScroll() {
        this.clampScrollForCount(this.displayedEntries.size());
    }

    private void clampScrollForCount(int rowCount) {
        this.targetScroll = Mth.clamp(this.targetScroll, 0.0F, this.getMaxScrollForCount(rowCount));
    }

    private float getMaxScrollForCount(int rowCount) {
        int listH = Math.max(1, (this.imageHeight - LIST_BOTTOM_MARGIN) - LIST_OFFSET_Y);
        return Math.max(0.0F, rowCount * ROW_H - listH);
    }

    private void playUiClick(float pitch) {
        if (this.minecraft != null) {
            this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), pitch, 0.45F));
        }
    }

    private static void drawSlotFrame(GuiGraphics g, int x, int y, int borderColor) {
        LiziGuiRenderApi.drawArcanePanel(g, x, y, 18, 18, 1.5F, SLOT_BG_TOP, SLOT_BG_BOTTOM, borderColor, false);
    }

    private static boolean isInside(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private record EnchantmentRecord(
            ResourceLocation id,
            Holder<Enchantment> holder,
            String displayName,
            String modLabel,
            int maxLevel,
            boolean isLiziSeries,
            PinyinSearchHelper.SearchIndex searchIndex
    ) {
    }

    private record SortedEntry(
            EnchantmentRecord record,
            boolean supported
    ) {
    }

    private record RowState(
            EnchantmentRecord record,
            int currentLevel,
            boolean supported,
            boolean conflicts
    ) {
    }

    private record ClickZone(int x, int y, int w, int h, IntConsumer action) {
        boolean contains(int mx, int my) {
            return isInside(mx, my, x, y, w, h);
        }
    }
}
