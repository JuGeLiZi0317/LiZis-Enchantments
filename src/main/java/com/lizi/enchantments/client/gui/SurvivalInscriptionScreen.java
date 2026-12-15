package com.lizi.enchantments.client.gui;

import com.lizi.enchantments.api.client.LiziGuiRenderApi;
import com.lizi.enchantments.client.util.PinyinSearchHelper;
import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.menu.SurvivalInscriptionMenu;
import com.lizi.enchantments.menu.SurvivalInscriptionMenu.SurvivalTab;
import com.lizi.enchantments.network.SurvivalInscriptionActionPayload;
import com.lizi.enchantments.network.SwitchInscriptionModePayload;
import com.lizi.enchantments.recipe.InscriptionRecipe;
import com.lizi.enchantments.recipe.InscriptionRecipeResolver;
import com.lizi.enchantments.recipe.SurvivalInscriptionLogic;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.EnchantmentTags;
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
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * 秘传铭刻台「生存模式」三页签容器界面（仅 {@code Dist.CLIENT}）。
 * <ul>
 *     <li>页签一「铭刻」：数据驱动配方觉醒 I 级魔咒，槽位 1~3 提供半透明幽灵材料预览；</li>
 *     <li>页签二「升阶」：1 中心 + 四周星阵 4 槽，支持单条魔咒无序升阶与炽金「终极灌注」；</li>
 *     <li>页签三「剥离」：轻度有损提取非诅咒附魔，剩余耐久不足时触发红色警示「碎器保咒」。</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public final class SurvivalInscriptionScreen extends AbstractContainerScreen<SurvivalInscriptionMenu> {
    private static final String[] ROMAN = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};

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
    private static final int BORDER_CYAN = 0xCC70F3FF;
    private static final int BORDER_ULTIMATE = 0xFFFFD166;
    private static final int BORDER_DANGER = 0xFFEE5A42;

    private static final int TEXT_PRIMARY = 0xFFF8FAFC;
    private static final int TEXT_GOLD = 0xFFFFE49E;
    private static final int TEXT_BODY = 0xFFE2E8F0;
    private static final int TEXT_TERTIARY = 0xFF94A3B8;
    private static final int TEXT_DIM = 0xFF64748B;
    private static final int TEXT_OK = 0xFF86EFAC;
    private static final int TEXT_WARN = 0xFFFBBF24;
    private static final int TEXT_DANGER = 0xFFFF8FA3;

    private static final int LEFT_COL_OFFSET_X = 6;
    private static final int LEFT_COL_W = 172;
    private static final int RIGHT_COL_OFFSET_X = 184;
    private static final int RIGHT_COL_W = 194;
    private static final int LIST_TOP_OFFSET = 44;
    private static final int LIST_BOTTOM_OFFSET = 160;
    private static final int EXEC_PANEL_TOP = 164;
    private static final int EXEC_PANEL_H = 58;
    private static final int ROW_H = 22;

    private final List<RecipeOption> allInscribeRecipes = new ArrayList<>();
    private final List<RecipeOption> filteredInscribeRecipes = new ArrayList<>();
    private final Map<ResourceLocation, PinyinSearchHelper.SearchIndex> pinyinCache = new HashMap<>();

    private EditBox searchBox;
    private String searchQuery = "";
    private Item cachedInscribeSortItem = Items.AIR;
    private boolean inscribeSortInitialized = false;

    @Nullable
    private ResourceLocation selectedInscribeId = null;
    @Nullable
    private ResourceLocation selectedUpgradeId = null;
    @Nullable
    private ResourceLocation selectedStripId = null;

    private float scrollOffset = 0.0F;
    private float targetScroll = 0.0F;

    private final List<ClickZone> fixedClickZones = new ArrayList<>();
    private final List<ClickZone> listClickZones = new ArrayList<>();
    private final List<GhostPreview> activeGhosts = new ArrayList<>();
    @Nullable
    private List<Component> hoveredTooltipLines = null;
    @Nullable
    private ItemStack hoveredTooltipItem = null;

    public SurvivalInscriptionScreen(SurvivalInscriptionMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title);
        this.imageWidth = 384;
        this.imageHeight = 232;
    }

    @Override
    protected void init() {
        super.init();
        this.pinyinCache.clear();
        this.loadAllInscribeRecipes();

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
            this.rebuildInscribeList(this.menu.getTargetItem(), false);
            this.scrollOffset = 0.0F;
            this.targetScroll = 0.0F;
        });
        this.addRenderableWidget(this.searchBox);

        this.inscribeSortInitialized = false;
        this.rebuildInscribeList(this.menu.getTargetItem(), false);
        // 与服务端同步初始页签
        PacketDistributor.sendToServer(SurvivalInscriptionActionPayload.setTab(this.menu.getCurrentTab()));
    }

    private void loadAllInscribeRecipes() {
        this.allInscribeRecipes.clear();
        if (this.minecraft == null || this.minecraft.level == null) {
            return;
        }
        List<InscriptionRecipeResolver.ResolvedEntry> resolved =
                InscriptionRecipeResolver.resolveAllAvailable(this.minecraft.level);
        for (InscriptionRecipeResolver.ResolvedEntry entry : resolved) {
            InscriptionRecipe recipe = entry.recipe();
            Holder<Enchantment> holder = entry.holder();
            String displayName = holder.value().description().getString();
            PinyinSearchHelper.SearchIndex index = PinyinSearchHelper.buildIndex(
                    displayName, recipe.enchantmentId().toString(), recipe.enchantmentId().getPath()
            );
            this.allInscribeRecipes.add(new RecipeOption(recipe, holder, displayName, index));
        }
        this.allInscribeRecipes.sort(
                Comparator.comparingInt((RecipeOption o) -> o.recipe.enchantmentId().getNamespace().startsWith("lizi_") ? 0 : 1)
                        .thenComparing(o -> o.recipe.enchantmentId().getNamespace())
                        .thenComparing(o -> o.recipe.enchantmentId().getPath())
        );
    }

    private static Item computeSortKeyItem(ItemStack stack) {
        if (stack.isEmpty() || stack.is(Items.BOOK) || stack.is(Items.ENCHANTED_BOOK)) {
            return Items.AIR;
        }
        return stack.getItem();
    }

    private void rebuildInscribeList(ItemStack targetItem, boolean resetScroll) {
        Item sortKey = computeSortKeyItem(targetItem);
        this.cachedInscribeSortItem = sortKey;
        this.inscribeSortInitialized = true;

        String query = PinyinSearchHelper.normalizeQuery(this.searchQuery);
        boolean filterByGear = sortKey != Items.AIR;
        List<RecipeOption> compat = new ArrayList<>();
        List<RecipeOption> incompat = new ArrayList<>();

        for (RecipeOption opt : this.allInscribeRecipes) {
            if (!query.isEmpty() && !opt.searchIndex.matches(query)) {
                continue;
            }
            boolean supported = !filterByGear || targetItem.supportsEnchantment(opt.holder);
            if (supported) {
                compat.add(opt);
            } else {
                incompat.add(opt);
            }
        }

        this.filteredInscribeRecipes.clear();
        this.filteredInscribeRecipes.addAll(compat);
        this.filteredInscribeRecipes.addAll(incompat);

        if (resetScroll) {
            this.scrollOffset = 0.0F;
            this.targetScroll = 0.0F;
        }
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        this.fixedClickZones.clear();
        this.listClickZones.clear();
        this.activeGhosts.clear();
        this.hoveredTooltipLines = null;
        this.hoveredTooltipItem = null;

        ItemStack targetItem = this.menu.getTargetItem();
        Item sortKey = computeSortKeyItem(targetItem);
        if (!this.inscribeSortInitialized || sortKey != this.cachedInscribeSortItem) {
            this.rebuildInscribeList(targetItem, true);
        }

        this.scrollOffset = Mth.lerp(0.32F, this.scrollOffset, this.targetScroll);

        int x = this.leftPos;
        int y = this.topPos;
        SurvivalTab tab = this.menu.getCurrentTab();
        boolean ultimateReady = tab == SurvivalTab.UPGRADE && this.isUltimateInfusionReady(targetItem);

        int outerBorder = ultimateReady ? BORDER_ULTIMATE : BORDER_GOLD;
        LiziGuiRenderApi.drawArcanePanel(g, x - 3, y - 3, this.imageWidth + 6, this.imageHeight + 6, 7.0F,
                PANEL_OUTER_TOP, PANEL_OUTER_BOTTOM, outerBorder, true);
        LiziGuiRenderApi.drawArcanePanel(g, x, y, this.imageWidth, this.imageHeight, 5.0F,
                PANEL_INNER_TOP, PANEL_INNER_BOTTOM, BORDER_SUBTLE, false);

        this.renderLeftColumn(g, x, y, tab, targetItem, ultimateReady, mouseX, mouseY);
        this.renderRightColumn(g, x, y, tab, targetItem, ultimateReady, mouseX, mouseY);

        g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private void renderLeftColumn(
            GuiGraphics g,
            int x,
            int y,
            SurvivalTab tab,
            ItemStack targetItem,
            boolean ultimateReady,
            int mouseX,
            int mouseY
    ) {
        int lx = x + LEFT_COL_OFFSET_X;
        int ly = y + 6;
        int lw = LEFT_COL_W;
        int lh = this.imageHeight - 12;

        LiziGuiRenderApi.drawArcanePanel(g, lx, ly, lw, lh, 4.0F,
                0xD80D1320, 0xE20A0F1A, ultimateReady ? BORDER_ULTIMATE : BORDER_SUBTLE, false);

        // 标题与星辉线
        g.drawCenteredString(this.font, Component.translatable("lizi_enchantments.inscription.survival.header"),
                lx + lw / 2, ly + 4, ultimateReady ? BORDER_ULTIMATE : TEXT_GOLD);
        LiziGuiRenderApi.drawGlowLine(g, lx + 8, ly + 15, lx + lw - 8, ly + 15,
                1.0F, ultimateReady ? 0xCCFFD166 : 0x3370F3FF, ultimateReady ? 0xFFF59E0B : 0xAAE8C056, true);

        // 顶部三大生存页签：铭刻 / 升阶 / 剥离
        int tabY = y + 24;
        int tabH = 15;
        int gap = 3;
        int tabW = (lw - 10 - gap * 2) / 3;
        SurvivalTab[] tabs = SurvivalTab.values();
        String[] tabKeys = {
                "lizi_enchantments.inscription.survival.tab.inscribe",
                "lizi_enchantments.inscription.survival.tab.upgrade",
                "lizi_enchantments.inscription.survival.tab.strip"
        };
        for (int i = 0; i < tabs.length; i++) {
            SurvivalTab t = tabs[i];
            int tx = lx + 5 + i * (tabW + gap);
            boolean active = tab == t;
            boolean hov = isInside(mouseX, mouseY, tx, tabY, tabW, tabH);
            int topC = active ? 0xEE1E3B5C : (hov ? 0xDD1A263C : CARD_BG_TOP);
            int botC = active ? 0xEE13273E : CARD_BG_BOTTOM;
            int bdr = active ? BORDER_GOLD : (hov ? BORDER_CYAN : BORDER_SUBTLE);
            LiziGuiRenderApi.drawArcanePanel(g, tx, tabY, tabW, tabH, 2.0F, topC, botC, bdr, false);
            g.drawCenteredString(this.font, Component.translatable(tabKeys[i]),
                    tx + tabW / 2, tabY + 4, active ? TEXT_GOLD : (hov ? TEXT_PRIMARY : TEXT_BODY));
            if (hov) {
                this.hoveredTooltipLines = List.of(Component.translatable(tabKeys[i] + ".tooltip"));
            }
            this.fixedClickZones.add(new ClickZone(tx, tabY, tabW, tabH, () -> this.switchTab(t)));
        }

        // 中部祭坛操作区（按当前页签渲染槽位底框、星阵发光连线与幽灵材料预览）
        switch (tab) {
            case INSCRIBE -> this.renderInscribeAltar(g, x, y, lx, lw, mouseX, mouseY);
            case UPGRADE -> this.renderUpgradeStarAltar(g, x, y, lx, lw, targetItem, ultimateReady, mouseX, mouseY);
            case STRIP -> this.renderStripAltar(g, x, y, lx, lw, targetItem, mouseX, mouseY);
        }

        // 玩家 36 格背包底板与槽位
        LiziGuiRenderApi.drawArcanePanel(g, lx + 3, y + SurvivalInscriptionMenu.PLAYER_INV_Y - 4,
                lw - 6, 81, 3.0F, 0xB80A0E18, 0xC8080C15, 0x883B4E6B, false);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                drawSlotFrame(g, x + SurvivalInscriptionMenu.PLAYER_INV_X + col * 18 - 1,
                        y + SurvivalInscriptionMenu.PLAYER_INV_Y + row * 18 - 1, 0x663B4E6B);
            }
        }
        for (int col = 0; col < 9; col++) {
            drawSlotFrame(g, x + SurvivalInscriptionMenu.PLAYER_INV_X + col * 18 - 1,
                    y + SurvivalInscriptionMenu.PLAYER_HOTBAR_Y - 1, 0x884A6285);
        }
    }

    private void renderInscribeAltar(GuiGraphics g, int x, int y, int lx, int lw, int mouseX, int mouseY) {
        int tx = x + SurvivalInscriptionMenu.INSCRIBE_TARGET_X;
        int ty = y + SurvivalInscriptionMenu.INSCRIBE_TARGET_Y;
        int sx = x + SurvivalInscriptionMenu.INSCRIBE_SCROLL_X;
        int sy = y + SurvivalInscriptionMenu.INSCRIBE_SCROLL_Y;
        int m1x = x + SurvivalInscriptionMenu.INSCRIBE_MAT1_X;
        int m1y = y + SurvivalInscriptionMenu.INSCRIBE_MAT1_Y;
        int m2x = x + SurvivalInscriptionMenu.INSCRIBE_MAT2_X;
        int m2y = y + SurvivalInscriptionMenu.INSCRIBE_MAT2_Y;

        // 3 条星辉能量汇聚连线（从密卷/材料槽汇入上方目标祭坛）
        LiziGuiRenderApi.drawGlowLine(g, sx + 8, sy + 2, tx + 8, ty + 14, 1.2F, 0x664CC9F0, 0xAAE8C056, true);
        LiziGuiRenderApi.drawGlowLine(g, m1x + 8, m1y + 2, tx + 8, ty + 14, 1.2F, 0x664CC9F0, 0xAAE8C056, true);
        LiziGuiRenderApi.drawGlowLine(g, m2x + 8, m2y + 2, tx + 8, ty + 14, 1.2F, 0x664CC9F0, 0xAAE8C056, true);

        // 目标槽 0 高亮底座
        LiziGuiRenderApi.drawArcanePanel(g, tx - 5, ty - 5, 26, 26, 4.0F,
                0xCC162136, 0xCC0D1422, BORDER_GOLD, true);
        drawSlotFrame(g, tx - 1, ty - 1, BORDER_CYAN);

        // 密卷槽 1 与材料槽 2/3
        drawSlotFrame(g, sx - 1, sy - 1, BORDER_GOLD);
        drawSlotFrame(g, m1x - 1, m1y - 1, 0xAA4CC9F0);
        drawSlotFrame(g, m2x - 1, m2y - 1, 0xAA4CC9F0);

        // 幽灵材料预览（当选中配方且对应槽位为空时）
        RecipeOption selected = this.findSelectedInscribeOption();
        ItemStackHandler inv = this.menu.getInventoryHandler();
        if (selected != null) {
            if (inv.getStackInSlot(1).isEmpty()) {
                this.renderGhostInSlot(g, sx, sy, new ItemStack(selected.recipe.getRequiredScrollItem(), 1), mouseX, mouseY);
            }
            List<SizedIngredient> mats = selected.recipe.materials();
            if (mats.size() >= 1 && inv.getStackInSlot(2).isEmpty()) {
                ItemStack ghost = pickCyclingStack(mats.get(0));
                if (!ghost.isEmpty()) {
                    this.renderGhostInSlot(g, m1x, m1y, ghost, mouseX, mouseY);
                }
            }
            if (mats.size() >= 2 && inv.getStackInSlot(3).isEmpty()) {
                ItemStack ghost = pickCyclingStack(mats.get(1));
                if (!ghost.isEmpty()) {
                    this.renderGhostInSlot(g, m2x, m2y, ghost, mouseX, mouseY);
                }
            }
        }

        // 槽位下方标注
        Component caption = selected != null
                ? Component.translatable("lizi_enchantments.inscription.survival.inscribe_selected", selected.displayName)
                : Component.translatable("lizi_enchantments.inscription.survival.inscribe_hint");
        g.drawCenteredString(this.font, this.font.plainSubstrByWidth(caption.getString(), lw - 12),
                lx + lw / 2, y + 122, selected != null ? TEXT_GOLD : TEXT_TERTIARY);
    }

    private void renderUpgradeStarAltar(
            GuiGraphics g,
            int x,
            int y,
            int lx,
            int lw,
            ItemStack targetItem,
            boolean ultimateReady,
            int mouseX,
            int mouseY
    ) {
        int cx = x + SurvivalInscriptionMenu.UPGRADE_CENTER_X;
        int cy = y + SurvivalInscriptionMenu.UPGRADE_CENTER_Y;
        int lineStart = ultimateReady ? 0xEEFFD166 : 0x664CC9F0;
        int lineEnd = ultimateReady ? 0xFFF59E0B : 0x99E8C056;

        // 外圈菱形星阵连线 + 四向汇心射线
        for (int i = 0; i < 4; i++) {
            int sx = x + SurvivalInscriptionMenu.UPGRADE_STAR_X[i];
            int sy = y + SurvivalInscriptionMenu.UPGRADE_STAR_Y[i];
            int nx = x + SurvivalInscriptionMenu.UPGRADE_STAR_X[(i + 1) % 4];
            int ny = y + SurvivalInscriptionMenu.UPGRADE_STAR_Y[(i + 1) % 4];
            LiziGuiRenderApi.drawGlowLine(g, sx + 8, sy + 8, nx + 8, ny + 8,
                    ultimateReady ? 1.8F : 1.0F, lineStart, lineEnd, true);
            LiziGuiRenderApi.drawGlowLine(g, sx + 8, sy + 8, cx + 8, cy + 8,
                    ultimateReady ? 2.0F : 1.2F, lineStart, lineEnd, true);
        }

        if (ultimateReady) {
            LiziGuiRenderApi.drawGlowDisc(g, cx + 8, cy + 8, 22.0F, 0x38FFD166, true);
        }

        // 中心目标槽 0
        LiziGuiRenderApi.drawArcanePanel(g, cx - 4, cy - 4, 24, 24, 4.0F,
                ultimateReady ? 0xDD3D2A0D : 0xCC162136,
                ultimateReady ? 0xDD261908 : 0xCC0D1422,
                ultimateReady ? BORDER_ULTIMATE : BORDER_GOLD, true);
        drawSlotFrame(g, cx - 1, cy - 1, ultimateReady ? BORDER_ULTIMATE : BORDER_CYAN);

        // 四周 4 个无序星阵触媒槽
        int starBdr = ultimateReady ? BORDER_ULTIMATE : 0xAA4CC9F0;
        for (int i = 0; i < 4; i++) {
            int sx = x + SurvivalInscriptionMenu.UPGRADE_STAR_X[i];
            int sy = y + SurvivalInscriptionMenu.UPGRADE_STAR_Y[i];
            drawSlotFrame(g, sx - 1, sy - 1, starBdr);
        }

        // 若未激活终极灌注且选中了单条附魔，在空星阵槽中显示对应材料幽灵提示
        if (!ultimateReady && this.selectedUpgradeId != null) {
            UpgradeOption opt = this.findSelectedUpgradeOption(targetItem);
            if (opt != null) {
                ItemStackHandler inv = this.menu.getInventoryHandler();
                List<SizedIngredient> reqs = opt.requirements;
                for (int i = 0; i < Math.min(4, reqs.size()); i++) {
                    if (inv.getStackInSlot(i + 1).isEmpty()) {
                        ItemStack ghost = pickCyclingStack(reqs.get(i));
                        if (!ghost.isEmpty()) {
                            this.renderGhostInSlot(g,
                                    x + SurvivalInscriptionMenu.UPGRADE_STAR_X[i],
                                    y + SurvivalInscriptionMenu.UPGRADE_STAR_Y[i],
                                    ghost, mouseX, mouseY);
                        }
                    }
                }
            }
        }

        // 底部星阵状态提示（悬停展示终极灌注四圣物配方提示）
        int capY = y + 125;
        Component cap = ultimateReady
                ? Component.translatable("lizi_enchantments.inscription.survival.ultimate_ready")
                : Component.translatable("lizi_enchantments.inscription.survival.upgrade_star_hint");
        g.drawCenteredString(this.font, this.font.plainSubstrByWidth(cap.getString(), lw - 10),
                lx + lw / 2, capY, ultimateReady ? BORDER_ULTIMATE : TEXT_TERTIARY);
        if (isInside(mouseX, mouseY, lx + 6, capY - 2, lw - 12, 12)) {
            this.hoveredTooltipLines = List.of(
                    Component.translatable("lizi_enchantments.inscription.survival.ultimate_hint_title")
                            .withStyle(ChatFormatting.GOLD),
                    Component.translatable("lizi_enchantments.inscription.survival.ultimate_hint_mats")
                            .withStyle(ChatFormatting.AQUA),
                    Component.translatable("lizi_enchantments.inscription.survival.ultimate_hint_effect")
                            .withStyle(ChatFormatting.GRAY)
            );
        }
    }

    private void renderStripAltar(
            GuiGraphics g,
            int x,
            int y,
            int lx,
            int lw,
            ItemStack targetItem,
            int mouseX,
            int mouseY
    ) {
        int gx = x + SurvivalInscriptionMenu.STRIP_TARGET_X;
        int gy = y + SurvivalInscriptionMenu.STRIP_TARGET_Y;
        int bx = x + SurvivalInscriptionMenu.STRIP_BOOK_X;
        int by = y + SurvivalInscriptionMenu.STRIP_BOOK_Y;
        int ox = x + SurvivalInscriptionMenu.STRIP_OUTPUT_X;
        int oy = y + SurvivalInscriptionMenu.STRIP_OUTPUT_Y;

        boolean willShatter = SurvivalInscriptionLogic.willStripShatterItem(targetItem);

        // 连接流光与符号（+ 与 →）
        LiziGuiRenderApi.drawGlowLine(g, gx + 17, gy + 8, bx - 1, by + 8, 1.2F,
                willShatter ? 0xAAEE5A42 : 0x664CC9F0, 0xAAE8C056, true);
        LiziGuiRenderApi.drawGlowLine(g, bx + 17, by + 8, ox - 1, oy + 8, 1.5F,
                0xAAE8C056, 0xDD70F3FF, true);
        g.drawCenteredString(this.font, "+", (gx + 16 + bx) / 2, gy + 4, TEXT_TERTIARY);
        g.drawCenteredString(this.font, "→", (bx + 16 + ox) / 2, gy + 4, TEXT_GOLD);

        // 槽位底框
        LiziGuiRenderApi.drawArcanePanel(g, gx - 4, gy - 4, 24, 24, 3.0F,
                willShatter ? 0xCC3B181C : 0xCC162136,
                0xCC0D1422, willShatter ? BORDER_DANGER : BORDER_GOLD, false);
        drawSlotFrame(g, gx - 1, gy - 1, willShatter ? BORDER_DANGER : BORDER_GOLD);
        drawSlotFrame(g, bx - 1, by - 1, 0xAA4CC9F0);
        LiziGuiRenderApi.drawArcanePanel(g, ox - 4, oy - 4, 24, 24, 3.0F,
                0xCC14293E, 0xCC0C1726, BORDER_CYAN, true);
        drawSlotFrame(g, ox - 1, oy - 1, BORDER_CYAN);

        // 槽位 1 空时渲染普通书幽灵提示
        if (this.menu.getInventoryHandler().getStackInSlot(1).isEmpty()) {
            this.renderGhostInSlot(g, bx, by, new ItemStack(Items.BOOK, 1), mouseX, mouseY);
        }

        // 下方槽位标签与耐久/碎器提示
        g.drawCenteredString(this.font, Component.translatable("lizi_enchantments.inscription.survival.slot_gear"),
                gx + 8, gy + 21, TEXT_TERTIARY);
        g.drawCenteredString(this.font, Component.translatable("lizi_enchantments.inscription.survival.slot_book"),
                bx + 8, by + 21, TEXT_TERTIARY);
        g.drawCenteredString(this.font, Component.translatable("lizi_enchantments.inscription.survival.slot_out"),
                ox + 8, oy + 21, BORDER_CYAN);

        if (!targetItem.isEmpty() && targetItem.isDamageableItem()) {
            int rem = Math.max(0, targetItem.getMaxDamage() - targetItem.getDamageValue());
            int loss = SurvivalInscriptionLogic.computeStripDurabilityLoss(targetItem);
            Component durLine = willShatter
                    ? Component.translatable("lizi_enchantments.inscription.survival.strip_shatter_banner")
                    : Component.translatable("lizi_enchantments.inscription.survival.strip_durability_info", rem, loss);
            g.drawCenteredString(this.font, this.font.plainSubstrByWidth(durLine.getString(), lw - 10),
                    lx + lw / 2, y + 116, willShatter ? TEXT_DANGER : TEXT_WARN);
        } else {
            g.drawCenteredString(this.font,
                    this.font.plainSubstrByWidth(
                            Component.translatable("lizi_enchantments.inscription.survival.strip_hint").getString(),
                            lw - 10),
                    lx + lw / 2, y + 116, TEXT_TERTIARY);
        }
    }

    private void renderRightColumn(
            GuiGraphics g,
            int x,
            int y,
            SurvivalTab tab,
            ItemStack targetItem,
            boolean ultimateReady,
            int mouseX,
            int mouseY
    ) {
        int rx = x + RIGHT_COL_OFFSET_X;
        int ry = y + 6;
        int rw = RIGHT_COL_W;
        int rh = this.imageHeight - 12;

        LiziGuiRenderApi.drawArcanePanel(g, rx, ry, rw, rh, 4.0F,
                0xD80D1320, 0xE20A0F1A, ultimateReady ? BORDER_ULTIMATE : BORDER_SUBTLE, false);

        // 顶部标题与创造视图切换按钮（仅创造模式可见）
        Component titleKey = switch (tab) {
            case INSCRIBE -> Component.translatable("lizi_enchantments.inscription.survival.list_inscribe",
                    this.filteredInscribeRecipes.size());
            case UPGRADE -> Component.translatable("lizi_enchantments.inscription.survival.list_upgrade");
            case STRIP -> Component.translatable("lizi_enchantments.inscription.survival.list_strip");
        };
        g.drawString(this.font, titleKey, rx + 7, ry + 5, TEXT_TERTIARY, false);

        if (this.minecraft != null && this.minecraft.player != null && this.minecraft.player.isCreative()) {
            Component swLabel = Component.translatable("lizi_enchantments.inscription.btn.to_creative");
            int swW = this.font.width(swLabel) + 8;
            int swH = 13;
            int swX = rx + rw - 5 - swW;
            int swY = ry + 3;
            boolean swHov = isInside(mouseX, mouseY, swX, swY, swW, swH);
            LiziGuiRenderApi.drawArcanePanel(g, swX, swY, swW, swH, 2.0F,
                    swHov ? 0xEE234268 : CARD_BG_TOP, CARD_BG_BOTTOM,
                    swHov ? BORDER_CYAN : BORDER_GOLD, false);
            g.drawCenteredString(this.font, swLabel, swX + swW / 2, swY + 3, swHov ? TEXT_PRIMARY : TEXT_GOLD);
            if (swHov) {
                this.hoveredTooltipLines = List.of(Component.translatable("lizi_enchantments.inscription.btn.to_creative.tooltip"));
            }
            this.fixedClickZones.add(new ClickZone(swX, swY, swW, swH, () -> {
                this.playUiClick(1.1F);
                PacketDistributor.sendToServer(new SwitchInscriptionModePayload(this.menu.getBlockPos(), false));
            }));
        }

        // 搜索框底框
        if (this.searchBox != null) {
            LiziGuiRenderApi.drawArcanePanel(g,
                    this.searchBox.getX() - 2, this.searchBox.getY() - 3,
                    this.searchBox.getWidth() + 4, 15, 2.5F,
                    0xEE0A0E18, 0xEE0E1422,
                    this.searchBox.isFocused() ? 0xDD70F3FF : BORDER_SUBTLE, false);
        }

        // Scissor 可滚动列表区
        int listX = rx + 5;
        int listW = rw - 13;
        int listTop = y + LIST_TOP_OFFSET;
        int listBottom = y + LIST_BOTTOM_OFFSET;
        int listH = Math.max(1, listBottom - listTop);
        boolean mouseInList = isInside(mouseX, mouseY, listX, listTop, listW, listH);

        int rowCount = switch (tab) {
            case INSCRIBE -> this.renderInscribeList(g, targetItem, listX, listTop, listBottom, listW, listH, mouseX, mouseY, mouseInList);
            case UPGRADE -> this.renderUpgradeList(g, targetItem, listX, listTop, listBottom, listW, listH, mouseX, mouseY, mouseInList);
            case STRIP -> this.renderStripList(g, targetItem, listX, listTop, listBottom, listW, listH, mouseX, mouseY, mouseInList);
        };

        // 细滚动条
        float maxScroll = Math.max(0.0F, rowCount * ROW_H - listH);
        this.targetScroll = Mth.clamp(this.targetScroll, 0.0F, maxScroll);
        if (maxScroll > 1.0F) {
            int barX = rx + rw - 5;
            int contentH = rowCount * ROW_H;
            int barH = Math.max(16, (int) (listH * ((float) listH / contentH)));
            int barY = listTop + (int) ((listH - barH) * (this.scrollOffset / maxScroll));
            g.fill(barX, listTop, barX + 2, listBottom, 0x443B4E6B);
            g.fill(barX, barY, barX + 2, barY + barH, 0xDD70F3FF);
        }

        // 底部材料总览与执行面板
        this.renderBottomExecPanel(g, rx + 5, y + EXEC_PANEL_TOP, rw - 10, EXEC_PANEL_H,
                tab, targetItem, ultimateReady, mouseX, mouseY);
    }

    private int renderInscribeList(
            GuiGraphics g,
            ItemStack targetItem,
            int listX,
            int listTop,
            int listBottom,
            int listW,
            int listH,
            int mouseX,
            int mouseY,
            boolean mouseInList
    ) {
        ItemEnchantments activeEnchants = targetItem.isEmpty()
                ? ItemEnchantments.EMPTY
                : EnchantmentHelper.getEnchantmentsForCrafting(targetItem);
        boolean hasItem = !targetItem.isEmpty();

        g.enableScissor(listX - 1, listTop, listX + listW + 1, listBottom);
        try {
            if (this.filteredInscribeRecipes.isEmpty()) {
                g.drawCenteredString(this.font, Component.translatable("lizi_enchantments.inscription.empty_list"),
                        listX + listW / 2, listTop + listH / 2 - 4, TEXT_TERTIARY);
            } else {
                for (int i = 0; i < this.filteredInscribeRecipes.size(); i++) {
                    RecipeOption opt = this.filteredInscribeRecipes.get(i);
                    int rowY = listTop + i * ROW_H - Math.round(this.scrollOffset);
                    if (rowY + ROW_H < listTop || rowY > listBottom) {
                        continue;
                    }
                    boolean selected = opt.recipe.enchantmentId().equals(this.selectedInscribeId);
                    boolean owned = hasItem && activeEnchants.getLevel(opt.holder) > 0;
                    boolean supported = !hasItem || SurvivalInscriptionLogic.supportsTargetItem(targetItem, opt.holder);
                    boolean conflicts = hasItem && !owned && SurvivalInscriptionLogic.hasConflict(targetItem, opt.holder);
                    boolean rowHov = mouseInList && isInside(mouseX, mouseY, listX, rowY, listW, ROW_H - 2);

                    int bgTop = selected ? 0xDD1F3D5E : (rowHov ? 0xAA18243A : (!supported && hasItem ? 0x620B0F18 : 0x8C121A2B));
                    int bgBot = selected ? 0xDD142840 : (rowHov ? 0xAA121B2D : 0x8C0D1320);
                    int bdr = selected ? BORDER_GOLD : (rowHov ? BORDER_CYAN : 0x55293548);
                    LiziGuiRenderApi.drawArcanePanel(g, listX, rowY, listW, ROW_H - 2, 2.0F, bgTop, bgBot, bdr, false);

                    String prefix = owned ? "✓ " : (conflicts ? "⚠ " : (!supported && hasItem ? "✕ " : ""));
                    int nameCol = owned ? TEXT_OK : (conflicts ? TEXT_WARN : (!supported && hasItem ? TEXT_DIM : (selected ? TEXT_GOLD : TEXT_PRIMARY)));
                    String xpTag = opt.recipe.xpCost() + "Lv";
                    int xpW = this.font.width(xpTag);
                    int nameMaxW = listW - xpW - 14;
                    g.drawString(this.font, this.font.plainSubstrByWidth(prefix + opt.displayName, nameMaxW),
                            listX + 5, rowY + 2, nameCol, false);
                    g.drawString(this.font, xpTag, listX + listW - xpW - 5, rowY + 2, TEXT_OK, false);

                    // 副行：珍宝/普通密卷 + 状态
                    String tierStr = Component.translatable(opt.recipe.treasure()
                            ? "lizi_enchantments.inscription.survival.tier_treasure"
                            : "lizi_enchantments.inscription.survival.tier_common").getString();
                    String stateStr = owned
                            ? " · " + Component.translatable("lizi_enchantments.inscription.survival.tag_owned").getString()
                            : (conflicts
                            ? " · " + Component.translatable("lizi_enchantments.inscription.tag.conflict").getString()
                            : (!supported && hasItem
                            ? " · " + Component.translatable("lizi_enchantments.inscription.tag.incompatible").getString()
                            : ""));
                    drawScaledSubtext(g, listX + 5, rowY + 12.2F, tierStr + stateStr, listW - 10,
                            opt.recipe.treasure() ? TEXT_GOLD : TEXT_TERTIARY);

                    this.listClickZones.add(new ClickZone(listX, rowY, listW, ROW_H - 2, () -> {
                        this.selectedInscribeId = opt.recipe.enchantmentId();
                        this.playUiClick(1.12F);
                    }));
                }
            }
        } finally {
            g.disableScissor();
        }
        return this.filteredInscribeRecipes.size();
    }

    private int renderUpgradeList(
            GuiGraphics g,
            ItemStack targetItem,
            int listX,
            int listTop,
            int listBottom,
            int listW,
            int listH,
            int mouseX,
            int mouseY,
            boolean mouseInList
    ) {
        List<UpgradeOption> options = this.collectUpgradeOptions(targetItem);
        if (this.selectedUpgradeId != null && options.stream().noneMatch(o -> o.id.equals(this.selectedUpgradeId))) {
            this.selectedUpgradeId = options.isEmpty() ? null : options.get(0).id;
        } else if (this.selectedUpgradeId == null && !options.isEmpty()) {
            this.selectedUpgradeId = options.get(0).id;
        }

        g.enableScissor(listX - 1, listTop, listX + listW + 1, listBottom);
        try {
            if (options.isEmpty()) {
                Component empty = targetItem.isEmpty()
                        ? Component.translatable("lizi_enchantments.inscription.hint.put_item")
                        : Component.translatable("lizi_enchantments.inscription.survival.no_upgradable");
                g.drawCenteredString(this.font, this.font.plainSubstrByWidth(empty.getString(), listW - 6),
                        listX + listW / 2, listTop + listH / 2 - 4, TEXT_TERTIARY);
            } else {
                for (int i = 0; i < options.size(); i++) {
                    UpgradeOption opt = options.get(i);
                    int rowY = listTop + i * ROW_H - Math.round(this.scrollOffset);
                    if (rowY + ROW_H < listTop || rowY > listBottom) {
                        continue;
                    }
                    boolean selected = opt.id.equals(this.selectedUpgradeId);
                    boolean rowHov = mouseInList && isInside(mouseX, mouseY, listX, rowY, listW, ROW_H - 2);
                    int bgTop = selected ? 0xDD1F3D5E : (rowHov ? 0xAA18243A : 0x8C121A2B);
                    int bgBot = selected ? 0xDD142840 : (rowHov ? 0xAA121B2D : 0x8C0D1320);
                    int bdr = selected ? BORDER_GOLD : (rowHov ? BORDER_CYAN : 0x55293548);
                    LiziGuiRenderApi.drawArcanePanel(g, listX, rowY, listW, ROW_H - 2, 2.0F, bgTop, bgBot, bdr, false);

                    String lvTransition = formatLevel(opt.currentLevel) + " → " + formatLevel(opt.nextLevel);
                    int trW = this.font.width(lvTransition);
                    g.drawString(this.font, this.font.plainSubstrByWidth(opt.displayName, listW - trW - 14),
                            listX + 5, rowY + 2, selected ? TEXT_GOLD : TEXT_PRIMARY, false);
                    g.drawString(this.font, lvTransition, listX + listW - trW - 5, rowY + 2, BORDER_CYAN, false);

                    String sub = opt.xpCost + "Lv · " + Component.translatable(opt.treasure
                            ? "lizi_enchantments.inscription.survival.tier_treasure"
                            : "lizi_enchantments.inscription.survival.tier_common").getString();
                    drawScaledSubtext(g, listX + 5, rowY + 12.2F, sub, listW - 10,
                            opt.treasure ? TEXT_GOLD : TEXT_TERTIARY);

                    this.listClickZones.add(new ClickZone(listX, rowY, listW, ROW_H - 2, () -> {
                        this.selectedUpgradeId = opt.id;
                        this.playUiClick(1.12F);
                    }));
                }
            }
        } finally {
            g.disableScissor();
        }
        return options.size();
    }

    private int renderStripList(
            GuiGraphics g,
            ItemStack targetItem,
            int listX,
            int listTop,
            int listBottom,
            int listW,
            int listH,
            int mouseX,
            int mouseY,
            boolean mouseInList
    ) {
        List<StripOption> options = this.collectStripOptions(targetItem);
        if (this.selectedStripId != null && options.stream().noneMatch(o -> o.id.equals(this.selectedStripId))) {
            this.selectedStripId = options.isEmpty() ? null : options.get(0).id;
        } else if (this.selectedStripId == null && !options.isEmpty()) {
            this.selectedStripId = options.get(0).id;
        }

        int durLoss = SurvivalInscriptionLogic.computeStripDurabilityLoss(targetItem);
        g.enableScissor(listX - 1, listTop, listX + listW + 1, listBottom);
        try {
            if (options.isEmpty()) {
                Component empty = targetItem.isEmpty()
                        ? Component.translatable("lizi_enchantments.inscription.hint.put_item")
                        : Component.translatable("lizi_enchantments.inscription.survival.no_strippable");
                g.drawCenteredString(this.font, this.font.plainSubstrByWidth(empty.getString(), listW - 6),
                        listX + listW / 2, listTop + listH / 2 - 4, TEXT_TERTIARY);
            } else {
                for (int i = 0; i < options.size(); i++) {
                    StripOption opt = options.get(i);
                    int rowY = listTop + i * ROW_H - Math.round(this.scrollOffset);
                    if (rowY + ROW_H < listTop || rowY > listBottom) {
                        continue;
                    }
                    boolean selected = opt.id.equals(this.selectedStripId);
                    boolean rowHov = mouseInList && isInside(mouseX, mouseY, listX, rowY, listW, ROW_H - 2);
                    int bgTop = selected ? 0xDD3E2030 : (rowHov ? 0xAA18243A : 0x8C121A2B);
                    int bgBot = selected ? 0xDD281420 : (rowHov ? 0xAA121B2D : 0x8C0D1320);
                    int bdr = selected ? BORDER_GOLD : (rowHov ? BORDER_CYAN : 0x55293548);
                    LiziGuiRenderApi.drawArcanePanel(g, listX, rowY, listW, ROW_H - 2, 2.0F, bgTop, bgBot, bdr, false);

                    String title = opt.displayName + " " + formatLevel(opt.level);
                    String xpTag = opt.xpCost + "Lv";
                    int xpW = this.font.width(xpTag);
                    g.drawString(this.font, this.font.plainSubstrByWidth(title, listW - xpW - 14),
                            listX + 5, rowY + 2, selected ? TEXT_GOLD : TEXT_PRIMARY, false);
                    g.drawString(this.font, xpTag, listX + listW - xpW - 5, rowY + 2, TEXT_WARN, false);

                    String sub = durLoss > 0
                            ? Component.translatable("lizi_enchantments.inscription.survival.strip_row_sub", durLoss).getString()
                            : Component.translatable("lizi_enchantments.inscription.survival.strip_row_no_loss").getString();
                    drawScaledSubtext(g, listX + 5, rowY + 12.2F, sub, listW - 10, TEXT_TERTIARY);

                    this.listClickZones.add(new ClickZone(listX, rowY, listW, ROW_H - 2, () -> {
                        this.selectedStripId = opt.id;
                        this.playUiClick(1.12F);
                    }));
                }
            }
        } finally {
            g.disableScissor();
        }
        return options.size();
    }

    private void renderBottomExecPanel(
            GuiGraphics g,
            int px,
            int py,
            int pw,
            int ph,
            SurvivalTab tab,
            ItemStack targetItem,
            boolean ultimateReady,
            int mouseX,
            int mouseY
    ) {
        int border = ultimateReady ? BORDER_ULTIMATE : 0x883B4E6B;
        int topC = ultimateReady ? 0xDD2E200B : 0xC80D1422;
        int botC = ultimateReady ? 0xDD1E1407 : 0xD20A0F1A;
        LiziGuiRenderApi.drawArcanePanel(g, px, py, pw, ph, 3.0F, topC, botC, border, false);

        int playerXp = (this.minecraft != null && this.minecraft.player != null)
                ? this.minecraft.player.experienceLevel : 0;
        boolean creative = this.minecraft != null && this.minecraft.player != null && this.minecraft.player.isCreative();

        int btnX = px + 5;
        int btnY = py + ph - 21;
        int btnW = pw - 10;
        int btnH = 17;

        switch (tab) {
            case INSCRIBE -> this.renderInscribeExecContent(g, px, py, pw, btnX, btnY, btnW, btnH,
                    targetItem, playerXp, creative, mouseX, mouseY);
            case UPGRADE -> this.renderUpgradeExecContent(g, px, py, pw, btnX, btnY, btnW, btnH,
                    targetItem, ultimateReady, playerXp, creative, mouseX, mouseY);
            case STRIP -> this.renderStripExecContent(g, px, py, pw, btnX, btnY, btnW, btnH,
                    targetItem, playerXp, creative, mouseX, mouseY);
        }
    }

    private void renderInscribeExecContent(
            GuiGraphics g, int px, int py, int pw,
            int btnX, int btnY, int btnW, int btnH,
            ItemStack targetItem, int playerXp, boolean creative, int mouseX, int mouseY
    ) {
        RecipeOption opt = this.findSelectedInscribeOption();
        if (opt == null) {
            g.drawCenteredString(this.font, Component.translatable("lizi_enchantments.inscription.survival.select_recipe"),
                    px + pw / 2, py + 12, TEXT_TERTIARY);
            drawExecButton(g, btnX, btnY, btnW, btnH,
                    Component.translatable("lizi_enchantments.inscription.survival.btn.inscribe"),
                    false, 0xDD1A3E5E, 0xDD102940, BORDER_CYAN, TEXT_PRIMARY, List.of(), mouseX, mouseY, () -> {});
            return;
        }

        // 图标列表（密卷 + 特性材料）
        List<SizedIngredient> displayReqs = new ArrayList<>(3);
        displayReqs.add(SizedIngredient.of(opt.recipe.getRequiredScrollItem(), 1));
        displayReqs.addAll(opt.recipe.materials());
        this.renderCostIconRow(g, px + 6, py + 5, displayReqs, mouseX, mouseY);

        int xpCost = opt.recipe.xpCost();
        boolean xpOk = creative || playerXp >= xpCost;
        String xpStr = Component.translatable("lizi_enchantments.inscription.survival.xp_cost", xpCost).getString();
        g.drawString(this.font, xpStr, px + pw - this.font.width(xpStr) - 6, py + 9, xpOk ? TEXT_OK : TEXT_DANGER, false);

        ItemStackHandler inv = this.menu.getInventoryHandler();
        boolean targetOk = !targetItem.isEmpty()
                && SurvivalInscriptionLogic.supportsTargetItem(targetItem, opt.holder)
                && EnchantmentHelper.getEnchantmentsForCrafting(targetItem).getLevel(opt.holder) <= 0
                && !SurvivalInscriptionLogic.hasConflict(targetItem, opt.holder);
        boolean scrollOk = inv.getStackInSlot(1).is(opt.recipe.getRequiredScrollItem()) && inv.getStackInSlot(1).getCount() >= 1;
        boolean matsOk = SurvivalInscriptionLogic.planUnorderedDeduction(inv, new int[]{2, 3}, opt.recipe.materials()) != null;
        boolean ready = targetOk && scrollOk && matsOk && xpOk;

        List<Component> tips = new ArrayList<>();
        if (ready) {
            tips.add(Component.translatable("lizi_enchantments.inscription.survival.btn.inscribe.ready", opt.displayName)
                    .withStyle(ChatFormatting.AQUA));
        } else {
            if (targetItem.isEmpty()) {
                tips.add(Component.translatable("lizi_enchantments.inscription.hint.put_item").withStyle(ChatFormatting.RED));
            } else if (!SurvivalInscriptionLogic.supportsTargetItem(targetItem, opt.holder)) {
                tips.add(Component.translatable("lizi_enchantments.inscription.survival.err.incompatible").withStyle(ChatFormatting.RED));
            } else if (EnchantmentHelper.getEnchantmentsForCrafting(targetItem).getLevel(opt.holder) > 0) {
                tips.add(Component.translatable("lizi_enchantments.inscription.survival.err.owned").withStyle(ChatFormatting.YELLOW));
            } else if (SurvivalInscriptionLogic.hasConflict(targetItem, opt.holder)) {
                tips.add(Component.translatable("lizi_enchantments.inscription.survival.err.conflict").withStyle(ChatFormatting.YELLOW));
            }
            if (!scrollOk || !matsOk) {
                tips.add(Component.translatable("lizi_enchantments.inscription.survival.err.missing_mats").withStyle(ChatFormatting.RED));
            }
            if (!xpOk) {
                tips.add(Component.translatable("lizi_enchantments.inscription.survival.err.missing_xp", xpCost).withStyle(ChatFormatting.RED));
            }
        }

        drawExecButton(g, btnX, btnY, btnW, btnH,
                Component.translatable("lizi_enchantments.inscription.survival.btn.inscribe"),
                ready, 0xDD1A4766, 0xDD102B40, BORDER_CYAN, TEXT_PRIMARY, tips, mouseX, mouseY, () -> {
                    this.playUiClick(1.18F);
                    PacketDistributor.sendToServer(SurvivalInscriptionActionPayload.inscribe(opt.recipe.enchantmentId()));
                });
    }

    private void renderUpgradeExecContent(
            GuiGraphics g, int px, int py, int pw,
            int btnX, int btnY, int btnW, int btnH,
            ItemStack targetItem, boolean ultimateReady, int playerXp, boolean creative, int mouseX, int mouseY
    ) {
        if (ultimateReady) {
            int xpCost = LiziEnchantmentsConfig.getUltimateInfusionXpCost();
            boolean xpOk = creative || playerXp >= xpCost;
            this.renderCostIconRow(g, px + 6, py + 5, SurvivalInscriptionLogic.buildUltimateInfusionRequirements(), mouseX, mouseY);
            String xpStr = Component.translatable("lizi_enchantments.inscription.survival.xp_cost", xpCost).getString();
            g.drawString(this.font, xpStr, px + pw - this.font.width(xpStr) - 6, py + 9, xpOk ? TEXT_GOLD : TEXT_DANGER, false);

            List<Component> tips = List.of(
                    Component.translatable("lizi_enchantments.inscription.survival.btn.ultimate.tooltip_title")
                            .withStyle(ChatFormatting.GOLD),
                    Component.translatable("lizi_enchantments.inscription.survival.btn.ultimate.tooltip_desc", xpCost)
                            .withStyle(xpOk ? ChatFormatting.AQUA : ChatFormatting.RED)
            );
            drawExecButton(g, btnX, btnY, btnW, btnH,
                    Component.translatable("lizi_enchantments.inscription.survival.btn.ultimate"),
                    xpOk, 0xEE6E4510, 0xEE472B08, BORDER_ULTIMATE, 0xFFFFF3C4, tips, mouseX, mouseY, () -> {
                        this.playUiClick(1.3F);
                        PacketDistributor.sendToServer(SurvivalInscriptionActionPayload.ultimateInfusion());
                    });
            return;
        }

        UpgradeOption opt = this.findSelectedUpgradeOption(targetItem);
        if (opt == null) {
            g.drawCenteredString(this.font,
                    Component.translatable("lizi_enchantments.inscription.survival.select_upgrade"),
                    px + pw / 2, py + 12, TEXT_TERTIARY);
            drawExecButton(g, btnX, btnY, btnW, btnH,
                    Component.translatable("lizi_enchantments.inscription.survival.btn.upgrade"),
                    false, 0xDD1A3E5E, 0xDD102940, BORDER_GOLD, TEXT_GOLD, List.of(), mouseX, mouseY, () -> {});
            return;
        }

        this.renderCostIconRow(g, px + 6, py + 5, opt.requirements, mouseX, mouseY);
        boolean xpOk = creative || playerXp >= opt.xpCost;
        String xpStr = Component.translatable("lizi_enchantments.inscription.survival.xp_cost", opt.xpCost).getString();
        g.drawString(this.font, xpStr, px + pw - this.font.width(xpStr) - 6, py + 9, xpOk ? TEXT_OK : TEXT_DANGER, false);

        boolean matsOk = SurvivalInscriptionLogic.planUnorderedDeduction(
                this.menu.getInventoryHandler(), new int[]{1, 2, 3, 4}, opt.requirements) != null;
        boolean ready = matsOk && xpOk;

        List<Component> tips = new ArrayList<>();
        if (ready) {
            tips.add(Component.translatable("lizi_enchantments.inscription.survival.btn.upgrade.ready",
                            opt.displayName, formatLevel(opt.nextLevel))
                    .withStyle(ChatFormatting.GOLD));
        } else {
            if (!matsOk) {
                tips.add(Component.translatable("lizi_enchantments.inscription.survival.err.missing_mats").withStyle(ChatFormatting.RED));
            }
            if (!xpOk) {
                tips.add(Component.translatable("lizi_enchantments.inscription.survival.err.missing_xp", opt.xpCost).withStyle(ChatFormatting.RED));
            }
        }

        drawExecButton(g, btnX, btnY, btnW, btnH,
                Component.translatable("lizi_enchantments.inscription.survival.btn.upgrade"),
                ready, 0xDD274463, 0xDD182C42, BORDER_GOLD, TEXT_GOLD, tips, mouseX, mouseY, () -> {
                    this.playUiClick(1.22F);
                    PacketDistributor.sendToServer(SurvivalInscriptionActionPayload.upgradeSingle(opt.id));
                });
    }

    private void renderStripExecContent(
            GuiGraphics g, int px, int py, int pw,
            int btnX, int btnY, int btnW, int btnH,
            ItemStack targetItem, int playerXp, boolean creative, int mouseX, int mouseY
    ) {
        StripOption opt = this.findSelectedStripOption(targetItem);
        if (opt == null) {
            g.drawCenteredString(this.font,
                    Component.translatable("lizi_enchantments.inscription.survival.select_strip"),
                    px + pw / 2, py + 12, TEXT_TERTIARY);
            drawExecButton(g, btnX, btnY, btnW, btnH,
                    Component.translatable("lizi_enchantments.inscription.survival.btn.strip"),
                    false, 0xDD441E30, 0xDD2C1320, BORDER_GOLD, TEXT_PRIMARY, List.of(), mouseX, mouseY, () -> {});
            return;
        }

        ItemStackHandler inv = this.menu.getInventoryHandler();
        boolean bookOk = inv.getStackInSlot(1).is(Items.BOOK) && inv.getStackInSlot(1).getCount() >= 1;
        boolean outEmpty = inv.getStackInSlot(2).isEmpty();
        boolean xpOk = creative || playerXp >= opt.xpCost;
        boolean willShatter = SurvivalInscriptionLogic.willStripShatterItem(targetItem);
        int durLoss = SurvivalInscriptionLogic.computeStripDurabilityLoss(targetItem);
        boolean ready = bookOk && outEmpty && xpOk;

        Component line1 = Component.translatable("lizi_enchantments.inscription.survival.strip_cost_summary",
                opt.xpCost, durLoss);
        g.drawString(this.font, this.font.plainSubstrByWidth(line1.getString(), pw - 12),
                px + 6, py + 6, xpOk ? TEXT_BODY : TEXT_DANGER, false);
        Component line2 = willShatter
                ? Component.translatable("lizi_enchantments.inscription.survival.strip_shatter_short")
                : Component.translatable(bookOk && outEmpty
                ? "lizi_enchantments.inscription.survival.strip_ready_short"
                : (!bookOk
                ? "lizi_enchantments.inscription.survival.err.need_book"
                : "lizi_enchantments.inscription.survival.err.output_occupied"));
        g.drawString(this.font, this.font.plainSubstrByWidth(line2.getString(), pw - 12),
                px + 6, py + 18, willShatter ? TEXT_DANGER : (ready ? TEXT_OK : TEXT_WARN), false);

        List<Component> tips = new ArrayList<>();
        if (willShatter) {
            tips.add(Component.translatable("lizi_enchantments.inscription.survival.strip_shatter_warning")
                    .withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
        }
        if (!bookOk) {
            tips.add(Component.translatable("lizi_enchantments.inscription.survival.err.need_book").withStyle(ChatFormatting.RED));
        }
        if (!outEmpty) {
            tips.add(Component.translatable("lizi_enchantments.inscription.survival.err.output_occupied").withStyle(ChatFormatting.YELLOW));
        }
        if (!xpOk) {
            tips.add(Component.translatable("lizi_enchantments.inscription.survival.err.missing_xp", opt.xpCost).withStyle(ChatFormatting.RED));
        }
        if (tips.isEmpty()) {
            tips.add(Component.translatable("lizi_enchantments.inscription.survival.btn.strip.ready",
                            opt.displayName, formatLevel(opt.level))
                    .withStyle(ChatFormatting.AQUA));
        }

        Component btnLabel = Component.translatable(willShatter
                ? "lizi_enchantments.inscription.survival.btn.strip_shatter"
                : "lizi_enchantments.inscription.survival.btn.strip");
        drawExecButton(g, btnX, btnY, btnW, btnH, btnLabel, ready,
                willShatter ? 0xEE6E1A24 : 0xDD273E5C,
                willShatter ? 0xEE4A1018 : 0xDD17283D,
                willShatter ? BORDER_DANGER : BORDER_GOLD,
                willShatter ? 0xFFFFD6DF : TEXT_GOLD,
                tips, mouseX, mouseY, () -> {
                    this.playUiClick(willShatter ? 0.78F : 1.05F);
                    PacketDistributor.sendToServer(SurvivalInscriptionActionPayload.strip(opt.id));
                });
    }

    private void renderCostIconRow(
            GuiGraphics g,
            int startX,
            int y,
            List<SizedIngredient> reqs,
            int mouseX,
            int mouseY
    ) {
        g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        int cx = startX;
        for (SizedIngredient req : reqs) {
            ItemStack stack = pickCyclingStack(req);
            if (stack.isEmpty()) {
                continue;
            }
            LiziGuiRenderApi.drawArcanePanel(g, cx - 1, y - 1, 18, 18, 1.5F,
                    0xB80A0F1A, 0xC40E1626, 0x883B4E6B, false);
            g.renderItem(stack, cx, y);
            g.renderItemDecorations(this.font, stack, cx, y);
            if (isInside(mouseX, mouseY, cx - 1, y - 1, 18, 18)) {
                this.hoveredTooltipItem = stack;
            }
            cx += 21;
        }
        g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private void renderGhostInSlot(GuiGraphics g, int sx, int sy, ItemStack ghost, int mouseX, int mouseY) {
        this.activeGhosts.add(new GhostPreview(sx, sy, ghost));
        g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        g.renderItem(ghost, sx, sy);
        // 半透明深蓝星辉遮罩，清晰区分“幽灵预览”与“已放入真实物品”
        g.fill(sx, sy, sx + 16, sy + 16, 0x8C0D1628);
        if (ghost.getCount() > 1) {
            String cnt = String.valueOf(ghost.getCount());
            g.pose().pushPose();
            g.pose().translate(0.0F, 0.0F, 220.0F);
            g.drawString(this.font, cnt, sx + 17 - this.font.width(cnt), sy + 9, 0xCC9DF6FF, true);
            g.pose().popPose();
        }
        g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        if (isInside(mouseX, mouseY, sx, sy, 16, 16)) {
            this.hoveredTooltipLines = List.of(
                    Component.translatable("lizi_enchantments.inscription.survival.ghost_need",
                                    ghost.getHoverName(), ghost.getCount())
                            .withStyle(ChatFormatting.AQUA)
            );
        }
    }

    private void drawExecButton(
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
            Runnable action
    ) {
        boolean hov = isInside(mouseX, mouseY, x, y, w, h);
        int topC = enabled ? (hov ? LiziGuiRenderApi.lerpArgb(bgTop, 0xFF33557A, 0.25F) : bgTop) : 0x99101520;
        int botC = enabled ? bgBot : 0x990C1018;
        int border = enabled ? (hov ? TEXT_GOLD : bdrCol) : 0x552E384A;
        int text = enabled ? txtCol : TEXT_DIM;
        LiziGuiRenderApi.drawArcanePanel(g, x, y, w, h, 2.5F, topC, botC, border, enabled);
        g.drawCenteredString(this.font, this.font.plainSubstrByWidth(label.getString(), w - 6),
                x + w / 2, y + Math.max(2, (h - 8) / 2), text);
        if (hov && !tooltips.isEmpty()) {
            this.hoveredTooltipLines = tooltips;
        }
        if (enabled) {
            this.fixedClickZones.add(new ClickZone(x, y, w, h, action));
        }
    }

    private boolean isUltimateInfusionReady(ItemStack targetItem) {
        if (!SurvivalInscriptionLogic.isEligibleForUltimateInfusion(targetItem)) {
            return false;
        }
        return SurvivalInscriptionLogic.planUnorderedDeduction(
                this.menu.getInventoryHandler(),
                new int[]{1, 2, 3, 4},
                SurvivalInscriptionLogic.buildUltimateInfusionRequirements()
        ) != null;
    }

    private List<UpgradeOption> collectUpgradeOptions(ItemStack targetItem) {
        List<UpgradeOption> list = new ArrayList<>();
        if (targetItem.isEmpty() || this.minecraft == null || this.minecraft.level == null) {
            return list;
        }
        String query = PinyinSearchHelper.normalizeQuery(this.searchQuery);
        ItemEnchantments active = EnchantmentHelper.getEnchantmentsForCrafting(targetItem);
        for (Holder<Enchantment> holder : active.keySet()) {
            int cur = active.getLevel(holder);
            int max = Math.max(1, holder.value().getMaxLevel());
            if (cur <= 0 || cur >= max) {
                continue;
            }
            ResourceLocation id = holder.unwrapKey().map(ResourceKey::location).orElse(null);
            if (id == null) {
                continue;
            }
            String name = holder.value().description().getString();
            if (!query.isEmpty() && !this.getPinyinIndex(id, name).matches(query)) {
                continue;
            }
            InscriptionRecipe recipe = InscriptionRecipeResolver.resolveForUpgrade(
                    this.minecraft.level, holder).orElse(null);
            int nextLv = cur + 1;
            boolean treasure = SurvivalInscriptionLogic.isTreasureEnchantment(holder, recipe);
            int xpCost = SurvivalInscriptionLogic.computeUpgradeXpCost(holder, recipe, nextLv);
            List<SizedIngredient> reqs = SurvivalInscriptionLogic.buildUpgradeRequirements(holder, recipe, nextLv);
            list.add(new UpgradeOption(id, holder, name, cur, nextLv, treasure, xpCost, reqs));
        }
        list.sort(Comparator.comparing(o -> o.id.toString()));
        return list;
    }

    private List<StripOption> collectStripOptions(ItemStack targetItem) {
        List<StripOption> list = new ArrayList<>();
        if (targetItem.isEmpty() || this.minecraft == null || this.minecraft.level == null) {
            return list;
        }
        String query = PinyinSearchHelper.normalizeQuery(this.searchQuery);
        ItemEnchantments active = EnchantmentHelper.getEnchantmentsForCrafting(targetItem);
        for (Holder<Enchantment> holder : active.keySet()) {
            if (holder.is(EnchantmentTags.CURSE)) {
                continue;
            }
            int cur = active.getLevel(holder);
            if (cur <= 0) {
                continue;
            }
            ResourceLocation id = holder.unwrapKey().map(ResourceKey::location).orElse(null);
            if (id == null) {
                continue;
            }
            String name = holder.value().description().getString();
            if (!query.isEmpty() && !this.getPinyinIndex(id, name).matches(query)) {
                continue;
            }
            InscriptionRecipe recipe = InscriptionRecipeResolver.resolveForUpgrade(
                    this.minecraft.level, holder).orElse(null);
            int xpCost = SurvivalInscriptionLogic.computeStripXpCost(holder, recipe, cur);
            list.add(new StripOption(id, holder, name, cur, xpCost));
        }
        list.sort(Comparator.comparing(o -> o.id.toString()));
        return list;
    }

    private PinyinSearchHelper.SearchIndex getPinyinIndex(ResourceLocation id, String displayName) {
        return this.pinyinCache.computeIfAbsent(id, k ->
                PinyinSearchHelper.buildIndex(displayName, k.toString(), k.getPath()));
    }

    @Nullable
    private RecipeOption findSelectedInscribeOption() {
        if (this.selectedInscribeId == null) {
            return null;
        }
        for (RecipeOption opt : this.filteredInscribeRecipes) {
            if (opt.recipe.enchantmentId().equals(this.selectedInscribeId)) {
                return opt;
            }
        }
        return null;
    }

    @Nullable
    private UpgradeOption findSelectedUpgradeOption(ItemStack targetItem) {
        if (this.selectedUpgradeId == null) {
            return null;
        }
        for (UpgradeOption opt : this.collectUpgradeOptions(targetItem)) {
            if (opt.id.equals(this.selectedUpgradeId)) {
                return opt;
            }
        }
        return null;
    }

    @Nullable
    private StripOption findSelectedStripOption(ItemStack targetItem) {
        if (this.selectedStripId == null) {
            return null;
        }
        for (StripOption opt : this.collectStripOptions(targetItem)) {
            if (opt.id.equals(this.selectedStripId)) {
                return opt;
            }
        }
        return null;
    }

    private void switchTab(SurvivalTab tab) {
        if (this.menu.getCurrentTab() == tab) {
            return;
        }
        this.menu.setCurrentTab(tab);
        this.scrollOffset = 0.0F;
        this.targetScroll = 0.0F;
        this.playUiClick(1.15F);
        PacketDistributor.sendToServer(SurvivalInscriptionActionPayload.setTab(tab));
    }

    private static ItemStack pickCyclingStack(SizedIngredient ingredient) {
        ItemStack[] items = ingredient.getItems();
        if (items.length == 0) {
            return ItemStack.EMPTY;
        }
        int idx = (int) ((System.currentTimeMillis() / 1200L) % items.length);
        return items[idx];
    }

    private void drawScaledSubtext(GuiGraphics g, int x, float y, String text, int maxW, int color) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0.0F);
        g.pose().scale(0.76F, 0.76F, 1.0F);
        g.drawString(this.font, this.font.plainSubstrByWidth(text, (int) (maxW / 0.76F)), 0, 0, color, false);
        g.pose().popPose();
    }

    private static String formatLevel(int lv) {
        return (lv >= 1 && lv <= ROMAN.length) ? ROMAN[lv - 1] : String.valueOf(lv);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        // 隐藏原版默认灰色 "Inventory" 与标题
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        this.renderTooltip(g, mouseX, mouseY);
        if (this.hoveredSlot == null || !this.hoveredSlot.hasItem()) {
            if (this.hoveredTooltipItem != null && !this.hoveredTooltipItem.isEmpty()) {
                g.renderTooltip(this.font, this.hoveredTooltipItem, mouseX, mouseY);
            } else if (this.hoveredTooltipLines != null && !this.hoveredTooltipLines.isEmpty()) {
                g.renderComponentTooltip(this.font, this.hoveredTooltipLines, mouseX, mouseY);
            }
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int mx = (int) mouseX;
        int my = (int) mouseY;

        if (button == 0) {
            for (ClickZone zone : this.fixedClickZones) {
                if (zone.contains(mx, my)) {
                    zone.action.run();
                    return true;
                }
            }
            int listX = this.leftPos + RIGHT_COL_OFFSET_X + 5;
            int listW = RIGHT_COL_W - 13;
            int listTop = this.topPos + LIST_TOP_OFFSET;
            int listBottom = this.topPos + LIST_BOTTOM_OFFSET;
            if (isInside(mx, my, listX, listTop, listW, listBottom - listTop)) {
                for (ClickZone zone : this.listClickZones) {
                    if (zone.contains(mx, my)) {
                        zone.action.run();
                        return true;
                    }
                }
            }
        }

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
        int listTop = this.topPos + LIST_TOP_OFFSET;
        int listBottom = this.topPos + LIST_BOTTOM_OFFSET;
        if (mouseX >= rx && mouseX <= rx + RIGHT_COL_W && mouseY >= listTop && mouseY <= listBottom) {
            this.targetScroll = Math.max(0.0F, this.targetScroll - (float) (scrollY * 24.0D));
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
            return this.searchBox.keyPressed(keyCode, scanCode, modifiers) || this.searchBox.canConsumeInput();
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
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

    private record RecipeOption(
            InscriptionRecipe recipe,
            Holder<Enchantment> holder,
            String displayName,
            PinyinSearchHelper.SearchIndex searchIndex
    ) {
    }

    private record UpgradeOption(
            ResourceLocation id,
            Holder<Enchantment> holder,
            String displayName,
            int currentLevel,
            int nextLevel,
            boolean treasure,
            int xpCost,
            List<SizedIngredient> requirements
    ) {
    }

    private record StripOption(
            ResourceLocation id,
            Holder<Enchantment> holder,
            String displayName,
            int level,
            int xpCost
    ) {
    }

    private record GhostPreview(int x, int y, ItemStack stack) {
    }

    private record ClickZone(int x, int y, int w, int h, Runnable action) {
        boolean contains(int mx, int my) {
            return isInside(mx, my, x, y, w, h);
        }
    }
}
