package com.lizi.enchantments.client.gui.grimoire;

import com.lizi.enchantments.LiziEnchantments;
import com.lizi.enchantments.api.client.LiziGuiRenderApi;
import com.lizi.enchantments.api.client.LiziHandbookApi;
import com.lizi.enchantments.api.client.LiziHandbookApi.DetailSection;
import com.lizi.enchantments.api.client.LiziHandbookApi.EntryStatus;
import com.lizi.enchantments.api.client.LiziHandbookApi.HandbookCategory;
import com.lizi.enchantments.api.client.LiziHandbookApi.HandbookEntry;
import com.lizi.enchantments.api.client.LiziHandbookApi.HandbookModule;
import com.lizi.enchantments.client.util.PinyinSearchHelper;
import com.lizi.enchantments.network.GrimoireCreativeActionPayload;
import com.lizi.enchantments.network.GrimoireCreativeActionPayload.ActionType;
import com.lizi.enchantments.recipe.InscriptionRecipe;
import com.lizi.enchantments.recipe.InscriptionRecipeResolver;
import com.mojang.blaze3d.systems.RenderSystem;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 《栗子的附魔手册》双层导航可滚动星辉魔导书界面（v1.0.2 重构版）。
 * <ul>
 *     <li>顶部：模组专题书签栏（全部 / 本体 / 附属专题，支持超出可视宽度时的左右翻页箭头）；</li>
 *     <li>左侧：搜索框 + 「主手」过滤 + 7 颗紧凑装备/功能分类筛选胶囊 + 惯性滚动词条目录；</li>
 *     <li>右侧：固定顶部主标题/配置按钮 + Scissor 裁剪可滚动详情视口（紧凑静态展示条、实时获取状态条、
 *     推演等级与动态数值、完整自动折行正文、动态高度拓展说明卡片、互斥附魔跳转胶囊）。</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public final class EnchantmentGrimoireScreen extends Screen {
    private static final String[] ROMAN = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};

    // 高对比度压暗底板与严格三阶字色规范
    private static final int PANEL_OUTER_TOP = 0xEB0D121D;
    private static final int PANEL_OUTER_BOTTOM = 0xF0090D16;
    private static final int PANEL_INNER_TOP = 0xE60F1420;
    private static final int PANEL_INNER_BOTTOM = 0xEB0D121D;
    private static final int CARD_BG_TOP = 0xCC161E2E;
    private static final int CARD_BG_BOTTOM = 0xD6121928;
    private static final int BORDER_SUBTLE = 0xAA3B4E6B;
    private static final int BORDER_GOLD = 0xD8E8C056;

    /** 一级焦点色：纯白 / 淡金 / 亮金 */
    private static final int TEXT_PRIMARY = 0xFFF8FAFC;
    private static final int TEXT_TAB_HOVER = 0xFFF1F5F9;
    private static final int TEXT_TAB_INACTIVE = 0xFFCBD5E1;
    private static final int TEXT_LIST_SELECTED = 0xFFFFF7D6;
    private static final int TEXT_LIST_INACTIVE = 0xFFD1DAE6;
    private static final int TEXT_GOLD = 0xFFFFE49E;
    /** 二级正文色：高对比柔和白灰 */
    private static final int TEXT_BODY = 0xFFE2E8F0;
    /** 三级辅助色：中亮冷灰蓝 */
    private static final int TEXT_TERTIARY = 0xFF94A3B8;

    private static final int MAX_VISIBLE_MODULES = 5;

    private final Screen parent;
    private final long openTimeNanos;

    // 整体布局坐标
    private int bookX;
    private int bookY;
    private int bookW;
    private int bookH;
    private int leftPageX;
    private int leftPageW;
    private int rightPageX;
    private int rightPageW;
    private int categoryBarY;
    private int listTopY;
    private int listBottomY;
    private int detailTopY;
    private int detailBottomY;

    // 双层导航与筛选状态
    private ResourceLocation selectedModuleId = LiziHandbookApi.MODULE_ALL;
    private int modulePageOffset = 0;
    @Nullable
    private HandbookCategory selectedCategory = null; // null 表示“全部分类”
    private boolean mainHandFilter = false;
    private String searchQuery = "";

    private final List<HandbookEntry> filteredList = new ArrayList<>();
    private final Map<ResourceLocation, PinyinSearchHelper.SearchIndex> searchIndexCache = new HashMap<>();
    @Nullable
    private HandbookEntry selectedEntry;
    private int previewLevel = 1;

    // 左右双独立平滑滚动状态
    private float leftScrollOffset = 0.0F;
    private float leftTargetScroll = 0.0F;
    private float rightScrollOffset = 0.0F;
    private float rightTargetScroll = 0.0F;
    private int rightContentHeight = 0;

    private EditBox searchBox;

    // 每帧刷新的交互命中区（严格区分为视口外固定区与右侧 Scissor 视口内区）
    private final List<ClickZone> moduleTabZones = new ArrayList<>();
    private final List<ClickZone> categoryChipZones = new ArrayList<>();
    private final List<ClickZone> detailScrollClickZones = new ArrayList<>();
    @Nullable
    private ClickZone mainHandBtnZone;
    @Nullable
    private ClickZone configShortcutZone;

    // 悬停提示（于最顶层绘制，不被 Scissor 截断）
    @Nullable
    private Component hoveredTooltipText = null;
    @Nullable
    private ItemStack hoveredTooltipStack = null;

    public EnchantmentGrimoireScreen(@Nullable Screen parent, @Nullable String initialSectionKey) {
        this(parent, initialSectionKey != null && !initialSectionKey.isBlank()
                ? ResourceLocation.fromNamespaceAndPath(LiziEnchantments.MOD_ID, initialSectionKey)
                : null);
    }

    public EnchantmentGrimoireScreen(@Nullable Screen parent, @Nullable ResourceLocation initialEnchantmentId) {
        super(Component.translatable("lizi_enchantments.grimoire.title"));
        CoreHandbookEntries.ensureRegistered();
        this.parent = parent;
        this.openTimeNanos = System.nanoTime();

        if (initialEnchantmentId != null) {
            Optional<HandbookEntry> found = LiziHandbookApi.findEntryByEnchantment(initialEnchantmentId);
            if (found.isPresent()) {
                this.selectedEntry = found.get();
                this.selectedModuleId = found.get().moduleId();
                ensureModuleVisible(this.selectedModuleId);
            }
        }
        if (this.selectedEntry == null) {
            List<HandbookEntry> all = LiziHandbookApi.getAllEntries();
            if (!all.isEmpty()) {
                this.selectedEntry = all.get(0);
            }
        }
    }

    @Override
    protected void init() {
        CoreHandbookEntries.ensureRegistered();
        this.bookW = Math.min(448, this.width - 20);
        this.bookH = Math.min(268, this.height - 52);
        this.bookX = (this.width - this.bookW) / 2;
        this.bookY = Math.max(28, (this.height - this.bookH) / 2 + 10);

        this.leftPageX = this.bookX + 10;
        this.leftPageW = Math.max(138, (int) (this.bookW * 0.36F));
        this.rightPageX = this.leftPageX + this.leftPageW + 14;
        this.rightPageW = this.bookX + this.bookW - 10 - this.rightPageX;

        int searchY = this.bookY + 26;
        int filterBtnW = 38;
        int searchW = Math.max(66, this.leftPageW - filterBtnW - 4);
        this.searchBox = new EditBox(this.font, this.leftPageX + 2, searchY, searchW - 4, 14,
                Component.translatable("lizi_enchantments.grimoire.search"));
        this.searchBox.setBordered(false);
        this.searchBox.setTextColor(TEXT_PRIMARY);
        this.searchBox.setHint(Component.translatable("lizi_enchantments.grimoire.search_hint")
                .withStyle(ChatFormatting.GRAY));
        this.searchBox.setValue(this.searchQuery);
        this.searchBox.setResponder(text -> {
            this.searchQuery = text;
            this.rebuildFilteredList();
        });
        this.addRenderableWidget(this.searchBox);

        this.mainHandBtnZone = new ClickZone(
                this.leftPageX + searchW + 4, searchY - 3, filterBtnW, 16,
                () -> {
                    this.mainHandFilter = !this.mainHandFilter;
                    this.playClickSound(1.15F);
                    this.rebuildFilteredList();
                }
        );

        // 左侧紧凑装备/功能分类筛选条（紧贴搜索框下方）
        this.categoryBarY = searchY + 17;
        this.listTopY = this.categoryBarY + 18;
        this.listBottomY = this.bookY + this.bookH - 10;

        // 右侧固定顶栏下方的 Scissor 滚动视口
        this.detailTopY = this.bookY + 39;
        this.detailBottomY = this.bookY + this.bookH - 9;

        this.searchIndexCache.clear();
        this.rebuildFilteredList();
    }

    private void rebuildFilteredList() {
        this.filteredList.clear();
        String query = PinyinSearchHelper.normalizeQuery(this.searchQuery);
        ItemStack mainHand = this.minecraft != null && this.minecraft.player != null
                ? this.minecraft.player.getMainHandItem() : ItemStack.EMPTY;

        for (HandbookEntry entry : LiziHandbookApi.getAllEntries()) {
            // 1. 顶部模组专题交集过滤
            if (!LiziHandbookApi.MODULE_ALL.equals(this.selectedModuleId)
                    && !this.selectedModuleId.equals(entry.moduleId())) {
                continue;
            }
            // 2. 左侧装备/功能分类交集过滤
            if (this.selectedCategory != null && entry.category() != this.selectedCategory) {
                continue;
            }
            // 3. 「主手」可用过滤
            if (this.mainHandFilter && !mainHand.isEmpty() && entry.enchantmentKey() != null) {
                if (!this.canApplyToItem(entry.enchantmentKey().location(), mainHand)) {
                    continue;
                }
            }
            // 4. 实时多维检索（中文原文 / 英文 ID / 全拼 / 首字母 / 描述与拓展卡片）
            if (!query.isEmpty() && !this.matchesSearchQuery(entry, query)) {
                continue;
            }
            this.filteredList.add(entry);
        }

        if (this.filteredList.isEmpty()) {
            this.selectedEntry = null;
        } else if (this.selectedEntry == null || !this.filteredList.contains(this.selectedEntry)) {
            this.selectEntry(this.filteredList.get(0));
        }
        this.clampLeftScroll();
    }

    private boolean matchesSearchQuery(HandbookEntry entry, String normalizedQuery) {
        PinyinSearchHelper.SearchIndex index = this.searchIndexCache.computeIfAbsent(entry.id(), id -> {
            List<String> extras = new ArrayList<>(4 + entry.sections().size() * 2);
            extras.add(entry.id().toString());
            if (entry.enchantmentKey() != null) {
                extras.add(entry.enchantmentKey().location().toString());
                extras.add(entry.enchantmentKey().location().getPath());
            }
            extras.add(entry.description().getString());
            for (DetailSection section : entry.sections()) {
                extras.add(section.heading().getString());
                extras.add(section.body().getString());
            }
            return PinyinSearchHelper.buildIndex(
                    entry.title().getString(),
                    extras.toArray(String[]::new)
            );
        });
        return index.matches(normalizedQuery);
    }

    private void selectEntry(@Nullable HandbookEntry entry) {
        if (entry != this.selectedEntry) {
            this.selectedEntry = entry;
            this.previewLevel = 1;
            this.rightScrollOffset = 0.0F;
            this.rightTargetScroll = 0.0F;
            this.rightContentHeight = 0;
        }
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        float elapsed = (System.nanoTime() - this.openTimeNanos) / 1_000_000_000.0F;
        float bgAlpha = Mth.clamp(elapsed / 0.18F, 0.0F, 1.0F);
        int topCol = LiziGuiRenderApi.withAlpha(0x050811, 0.80F * bgAlpha);
        int botCol = LiziGuiRenderApi.withAlpha(0x0A101E, 0.88F * bgAlpha);
        graphics.fillGradient(0, 0, this.width, this.height, topCol, botCol);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        this.renderBackground(graphics, mouseX, mouseY, partialTick);
        this.hoveredTooltipText = null;
        this.hoveredTooltipStack = null;

        float elapsed = (System.nanoTime() - this.openTimeNanos) / 1_000_000_000.0F;
        float openT = Mth.clamp(elapsed / 0.22F, 0.0F, 1.0F);
        float scale = Mth.lerp(LiziGuiRenderApi.easeOutBack(openT), 0.90F, 1.0F);

        // 左右两侧独立惯性阻尼滚动
        this.leftScrollOffset = Mth.lerp(0.30F, this.leftScrollOffset, this.leftTargetScroll);
        this.rightScrollOffset = Mth.lerp(0.30F, this.rightScrollOffset, this.rightTargetScroll);

        graphics.pose().pushPose();
        if (openT < 1.0F) {
            float cx = this.bookX + this.bookW * 0.5F;
            float cy = this.bookY + this.bookH * 0.5F;
            graphics.pose().translate(cx, cy, 0.0F);
            graphics.pose().scale(scale, scale, 1.0F);
            graphics.pose().translate(-cx, -cy, 0.0F);
        }

        // 1. 顶部模组专题主书签栏（支持横向翻页箭头）
        this.renderModuleTabs(graphics, mouseX, mouseY);

        // 2. 魔导书本体双层压暗高对比底板 + 立体中缝分隔线
        GrimoireRenderPipeline.drawArcanePanel(
                graphics, this.bookX - 3, this.bookY - 3, this.bookW + 6, this.bookH + 6, 7.0F,
                PANEL_OUTER_TOP, PANEL_OUTER_BOTTOM, BORDER_GOLD, true
        );
        GrimoireRenderPipeline.drawArcanePanel(
                graphics, this.bookX, this.bookY, this.bookW, this.bookH, 5.0F,
                PANEL_INNER_TOP, PANEL_INNER_BOTTOM, BORDER_SUBTLE, false
        );

        int spineX = this.leftPageX + this.leftPageW + 6;
        GrimoireRenderPipeline.drawHorizontalGradient(graphics, spineX - 8, this.bookY + 5, 8, this.bookH - 10, 0x0004060D, 0x9904060D, false);
        GrimoireRenderPipeline.drawHorizontalGradient(graphics, spineX, this.bookY + 5, 8, this.bookH - 10, 0x9904060D, 0x0004060D, false);
        GrimoireRenderPipeline.drawGlowLine(graphics, spineX, this.bookY + 8, spineX, this.bookY + this.bookH - 8, 1.0F, 0x443B4E6B, 0x99E8C056, true);

        // 3. 左页：标题、搜索框、「主手」按钮、7 颗装备分类筛选胶囊与词条列表
        this.renderLeftPage(graphics, mouseX, mouseY);

        // 4. 右页：固定顶栏 + Scissor 裁剪可滚动详情视口
        this.renderRightPage(graphics, mouseX, mouseY);

        // 5. 仅渲染子控件（搜索框）：严禁再次调用 super.render() 触发第二次 renderBackground() 盖暗书页与物品图标
        for (Renderable renderable : this.renderables) {
            renderable.render(graphics, mouseX, mouseY, partialTick);
        }

        graphics.pose().popPose();
        graphics.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        // 6. 顶层悬浮提示（不受 Scissor 裁剪）
        if (this.hoveredTooltipStack != null) {
            graphics.renderTooltip(this.font, this.hoveredTooltipStack, mouseX, mouseY);
        } else if (this.hoveredTooltipText != null) {
            graphics.renderTooltip(this.font, this.hoveredTooltipText, mouseX, mouseY);
        }
    }

    /**
     * 顶部主书签栏（Module Tabs）：仅显示 全部 / 本体 / 附属专题，超宽自动启用左右 `<` / `>` 翻页按钮。
     */
    private void renderModuleTabs(GuiGraphics g, int mouseX, int mouseY) {
        this.moduleTabZones.clear();
        List<HandbookModule> modules = LiziHandbookApi.getRegisteredModules();
        int maxSlots = Math.min(MAX_VISIBLE_MODULES, Math.max(2, (this.bookW - 56) / 72));
        boolean needPaging = modules.size() > maxSlots;
        int visibleCount = needPaging ? maxSlots : modules.size();
        int maxOffset = Math.max(0, modules.size() - visibleCount);
        this.modulePageOffset = Mth.clamp(this.modulePageOffset, 0, maxOffset);

        int tabBottom = this.bookY - 4;
        int arrowW = 18;
        int gap = 4;
        int availStartX = this.bookX + 6 + (needPaging ? arrowW + gap : 0);
        int availW = this.bookW - 12 - (needPaging ? (arrowW + gap) * 2 : 0);
        int tabW = Math.min(88, Math.max(48, (availW - gap * Math.max(0, visibleCount - 1)) / Math.max(1, visibleCount)));

        if (needPaging) {
            // 左翻页按钮 `<`
            int leftArrowX = this.bookX + 6;
            int arrowY = tabBottom - 17;
            boolean canLeft = this.modulePageOffset > 0;
            boolean hovLeft = canLeft && isInside(mouseX, mouseY, leftArrowX, arrowY, arrowW, 17);
            GrimoireRenderPipeline.drawArcanePanel(g, leftArrowX, arrowY, arrowW, 17, 2.5F,
                    hovLeft ? 0xEE22324F : CARD_BG_TOP, CARD_BG_BOTTOM,
                    canLeft ? (hovLeft ? 0xFFFFD97D : BORDER_SUBTLE) : 0x552B364B, false);
            g.drawCenteredString(this.font, "<", leftArrowX + arrowW / 2, arrowY + 4, canLeft ? TEXT_PRIMARY : 0xFF4B5568);
            if (canLeft) {
                this.moduleTabZones.add(new ClickZone(leftArrowX, arrowY, arrowW, 17, () -> {
                    this.modulePageOffset = Math.max(0, this.modulePageOffset - 1);
                    this.playClickSound(1.0F);
                }));
            }

            // 右翻页按钮 `>`
            int rightArrowX = this.bookX + this.bookW - 6 - arrowW;
            boolean canRight = this.modulePageOffset < maxOffset;
            boolean hovRight = canRight && isInside(mouseX, mouseY, rightArrowX, arrowY, arrowW, 17);
            GrimoireRenderPipeline.drawArcanePanel(g, rightArrowX, arrowY, arrowW, 17, 2.5F,
                    hovRight ? 0xEE22324F : CARD_BG_TOP, CARD_BG_BOTTOM,
                    canRight ? (hovRight ? 0xFFFFD97D : BORDER_SUBTLE) : 0x552B364B, false);
            g.drawCenteredString(this.font, ">", rightArrowX + arrowW / 2, arrowY + 4, canRight ? TEXT_PRIMARY : 0xFF4B5568);
            if (canRight) {
                this.moduleTabZones.add(new ClickZone(rightArrowX, arrowY, arrowW, 17, () -> {
                    this.modulePageOffset = Math.min(maxOffset, this.modulePageOffset + 1);
                    this.playClickSound(1.1F);
                }));
            }
        }

        for (int i = 0; i < visibleCount; i++) {
            HandbookModule module = modules.get(this.modulePageOffset + i);
            boolean active = module.id().equals(this.selectedModuleId);
            int tx = availStartX + i * (tabW + gap);
            int th = active ? 20 : 17;
            int ty = tabBottom - th;
            boolean hovered = isInside(mouseX, mouseY, tx, ty, tabW, th);

            int accent = module.accentColorRgb();
            int topCol = active ? 0xF5213250 : 0xDE141C2D;
            int botCol = active ? 0xF5152036 : 0xDE0E1421;
            int border = active ? (0xFF000000 | accent) : (hovered ? LiziGuiRenderApi.withAlpha(accent, 0.90F) : BORDER_SUBTLE);

            GrimoireRenderPipeline.drawArcanePanel(g, tx, ty, tabW, th, 3.0F, topCol, botCol, border, false);
            if (active) {
                int glow = 0xEE000000 | accent;
                GrimoireRenderPipeline.drawGlowLine(g, tx + 4, tabBottom, tx + tabW - 4, tabBottom, 1.6F,
                        glow & 0x00FFFFFF, glow, true);
            }

            boolean hasIcon = !module.icon().isEmpty() && tabW >= 54;
            int textLeft = tx + (hasIcon ? 18 : 4);
            int textAvailW = tabW - (hasIcon ? 21 : 8);
            if (hasIcon) {
                this.renderItemScaledSafe(g, module.icon(), tx + 4, ty + (active ? 4 : 2), 0.72F);
            }

            String rawTitle = module.title().getString();
            String clipped = this.font.plainSubstrByWidth(rawTitle, textAvailW);
            int textCol = active ? TEXT_PRIMARY : (hovered ? TEXT_TAB_HOVER : TEXT_TAB_INACTIVE);
            if (hasIcon) {
                g.drawString(this.font, clipped, textLeft, ty + (active ? 6 : 5), textCol, true);
            } else {
                g.drawCenteredString(this.font, clipped, tx + tabW / 2, ty + (active ? 6 : 5), textCol);
            }

            if (hovered && !clipped.equals(rawTitle)) {
                this.hoveredTooltipText = module.title();
            }

            this.moduleTabZones.add(new ClickZone(tx, ty, tabW, th, () -> {
                if (!module.id().equals(this.selectedModuleId)) {
                    this.selectedModuleId = module.id();
                    this.leftScrollOffset = 0.0F;
                    this.leftTargetScroll = 0.0F;
                    this.playClickSound(1.12F);
                    this.rebuildFilteredList();
                }
            }));
        }
    }

    /**
     * 左页：书名、搜索框、「主手」开关、7 颗装备分类筛选胶囊与可滚动附魔目录。
     */
    private void renderLeftPage(GuiGraphics g, int mouseX, int mouseY) {
        // 顶部标题
        g.drawCenteredString(this.font, Component.translatable("lizi_enchantments.grimoire.header"),
                this.leftPageX + this.leftPageW / 2, this.bookY + 9, TEXT_GOLD);
        GrimoireRenderPipeline.drawGlowLine(
                g, this.leftPageX + 4, this.bookY + 20, this.leftPageX + this.leftPageW - 4, this.bookY + 20,
                1.0F, 0x20E8C056, 0xAAE8C056, true
        );

        // 搜索框高对比深底
        if (this.searchBox != null) {
            GrimoireRenderPipeline.drawArcanePanel(
                    g, this.searchBox.getX() - 2, this.searchBox.getY() - 3,
                    this.searchBox.getWidth() + 4, 16, 2.5F,
                    0xEE0A0E18, 0xEE0E1422,
                    this.searchBox.isFocused() ? 0xDD70F3FF : BORDER_SUBTLE, false
            );
        }

        // 「主手」一键过滤按钮
        if (this.mainHandBtnZone != null) {
            boolean hov = this.mainHandBtnZone.contains(mouseX, mouseY);
            int topC = this.mainHandFilter ? 0xEE1A455A : CARD_BG_TOP;
            int botC = this.mainHandFilter ? 0xEE112F40 : CARD_BG_BOTTOM;
            int bdr = this.mainHandFilter ? 0xFF70F3FF : (hov ? BORDER_GOLD : BORDER_SUBTLE);
            GrimoireRenderPipeline.drawArcanePanel(g, mainHandBtnZone.x, mainHandBtnZone.y, mainHandBtnZone.w, mainHandBtnZone.h,
                    2.5F, topC, botC, bdr, false);
            String handLabel = Component.translatable("lizi_enchantments.grimoire.filter.hand").getString();
            g.drawCenteredString(this.font, this.font.plainSubstrByWidth(handLabel, mainHandBtnZone.w - 4),
                    mainHandBtnZone.x + mainHandBtnZone.w / 2, mainHandBtnZone.y + 4,
                    this.mainHandFilter ? 0xFF9DF6FF : TEXT_TAB_INACTIVE);
            if (hov) {
                this.hoveredTooltipText = Component.translatable("lizi_enchantments.grimoire.filter.hand.tooltip");
            }
        }

        // 左侧装备/功能分类筛选条（全 / 工 / 远 / 近 / 防 / 控 / 特）
        this.renderCategoryFilterChips(g, mouseX, mouseY);

        // 附魔列表容器（Scissor 裁剪 + 惯性滚动）
        int listH = this.listBottomY - this.listTopY;
        g.enableScissor(this.leftPageX - 2, this.listTopY, this.leftPageX + this.leftPageW + 2, this.listBottomY);
        try {
            if (this.filteredList.isEmpty()) {
                g.drawCenteredString(this.font, Component.translatable("lizi_enchantments.grimoire.empty_list"),
                        this.leftPageX + this.leftPageW / 2, this.listTopY + listH / 2 - 4, TEXT_TERTIARY);
            } else {
                int rowH = 19;
                for (int i = 0; i < this.filteredList.size(); i++) {
                    HandbookEntry entry = this.filteredList.get(i);
                    float ry = this.listTopY + i * rowH - this.leftScrollOffset;
                    if (ry + rowH < this.listTopY || ry > this.listBottomY) {
                        continue;
                    }
                    boolean selected = entry.equals(this.selectedEntry);
                    boolean hovered = isInside(mouseX, mouseY, this.leftPageX, (int) ry, this.leftPageW, rowH - 1)
                            && mouseY >= this.listTopY && mouseY <= this.listBottomY;

                    if (selected) {
                        GrimoireRenderPipeline.drawHorizontalGradient(g, this.leftPageX, ry, this.leftPageW, rowH - 2,
                                0xCC1E3A5F, 0x441C3152, false);
                        GrimoireRenderPipeline.drawGlowLine(g, this.leftPageX, ry + 1, this.leftPageX, ry + rowH - 3,
                                2.2F, 0xFF70F3FF, 0xFFFFD97D, true);
                    } else if (hovered) {
                        GrimoireRenderPipeline.drawHorizontalGradient(g, this.leftPageX, ry, this.leftPageW, rowH - 2,
                                0x771C2840, 0x221C2840, false);
                    }

                    EntryStatus status = entry.resolveStatus();
                    boolean enabled = status.enabled();
                    boolean treasure = status.isTreasure();

                    int dotCol = !enabled ? 0xDDFF6B7A : (treasure ? TEXT_GOLD : (0xDD000000 | entry.themeColorRgb()));
                    GrimoireRenderPipeline.drawGlowDisc(g, this.leftPageX + 6.5F, ry + (rowH - 2) * 0.5F,
                            selected ? 3.1F : 2.2F, dotCol, true);

                    String name = entry.title().getString();
                    String clipped = this.font.plainSubstrByWidth(name, this.leftPageW - 26);
                    int textCol = !enabled ? 0xFFFF99AC : (selected ? TEXT_LIST_SELECTED : (hovered ? TEXT_PRIMARY : TEXT_LIST_INACTIVE));
                    g.drawString(this.font, clipped, this.leftPageX + 13, (int) ry + 5, textCol, false);

                    if (treasure && enabled) {
                        g.drawString(this.font, "★", this.leftPageX + this.leftPageW - 10, (int) ry + 5, TEXT_GOLD, false);
                    }
                }
            }
        } finally {
            g.disableScissor();
        }

        // 左侧目录滚动条
        float maxScroll = this.getMaxLeftScroll();
        if (maxScroll > 1.0F) {
            int barX = this.leftPageX + this.leftPageW + 1;
            int barH = Math.max(16, (int) (listH * (listH / (listH + maxScroll))));
            int barY = this.listTopY + (int) ((listH - barH) * (this.leftScrollOffset / maxScroll));
            g.fill(barX, this.listTopY, barX + 2, this.listBottomY, 0x443B4E6B);
            g.fill(barX, barY, barX + 2, barY + barH, 0xDDE8C056);
        }
    }

    private void renderCategoryFilterChips(GuiGraphics g, int mouseX, int mouseY) {
        this.categoryChipZones.clear();
        HandbookCategory[] cats = HandbookCategory.values();
        int totalChips = 1 + cats.length; // 1 ("全") + 6 分类
        int gap = 2;
        int chipW = Math.max(16, (this.leftPageW - gap * (totalChips - 1)) / totalChips);
        int chipH = 14;
        int y = this.categoryBarY;

        for (int i = 0; i < totalChips; i++) {
            HandbookCategory cat = (i == 0) ? null : cats[i - 1];
            boolean active = (this.selectedCategory == cat);
            int x = this.leftPageX + i * (chipW + gap);
            boolean hov = isInside(mouseX, mouseY, x, y, chipW, chipH);

            int accent = (cat == null) ? 0xFFD97D : cat.getAccentColorRgb();
            int topC = active ? 0xEE223859 : CARD_BG_TOP;
            int botC = active ? 0xEE182944 : CARD_BG_BOTTOM;
            int bdr = active ? (0xFF000000 | accent) : (hov ? LiziGuiRenderApi.withAlpha(accent, 0.8F) : 0x88364864);

            GrimoireRenderPipeline.drawArcanePanel(g, x, y, chipW, chipH, 2.0F, topC, botC, bdr, false);
            Component shortLabel = (cat == null)
                    ? Component.translatable("lizi_enchantments.grimoire.cat.short.all")
                    : Component.translatable(cat.getShortLabelKey());
            Component fullLabel = (cat == null)
                    ? Component.translatable("lizi_enchantments.grimoire.cat.full.all")
                    : Component.translatable(cat.getFullLabelKey());

            g.drawCenteredString(this.font, shortLabel, x + chipW / 2, y + 3,
                    active ? TEXT_PRIMARY : (hov ? TEXT_TAB_HOVER : TEXT_TAB_INACTIVE));
            if (hov) {
                this.hoveredTooltipText = fullLabel;
            }

            final HandbookCategory targetCat = cat;
            this.categoryChipZones.add(new ClickZone(x, y, chipW, chipH, () -> {
                if (this.selectedCategory != targetCat) {
                    this.selectedCategory = targetCat;
                    this.leftScrollOffset = 0.0F;
                    this.leftTargetScroll = 0.0F;
                    this.playClickSound(1.08F);
                    this.rebuildFilteredList();
                }
            }));
        }
    }

    /**
     * 右页：顶部固定标题/副标/配置按钮 + 下方 Scissor 裁剪平滑滚动详情容器。
     */
    private void renderRightPage(GuiGraphics g, int mouseX, int mouseY) {
        this.configShortcutZone = null;
        this.detailScrollClickZones.clear();

        if (this.selectedEntry == null) {
            g.drawCenteredString(this.font, Component.translatable("lizi_enchantments.grimoire.empty_list"),
                    this.rightPageX + this.rightPageW / 2,
                    (this.detailTopY + this.detailBottomY) / 2 - 4,
                    TEXT_TERTIARY);
            return;
        }

        HandbookEntry entry = this.selectedEntry;
        EntryStatus status = entry.resolveStatus();
        ResourceLocation enchId = entry.enchantmentKey() != null ? entry.enchantmentKey().location() : null;
        Enchantment enchObj = enchId != null ? this.lookupEnchantment(enchId) : null;
        int maxLevel = enchObj != null ? Math.max(1, enchObj.getMaxLevel()) : 1;
        this.previewLevel = Mth.clamp(this.previewLevel, 1, maxLevel);

        int rx = this.rightPageX;
        int rw = this.rightPageW;
        int headerY = this.bookY + 10;

        // 1. 固定顶栏：一级焦点主标题 (#FFF8FAFC) + 右上角「配置」按钮 + 三级辅助状态副标 (#FF94A3B8)
        Component title = entry.title().copy().withStyle(ChatFormatting.BOLD);
        int titleCol = !status.enabled() ? 0xFFFF99AC : TEXT_PRIMARY;
        int maxTitleW = entry.configScreenOpener() != null ? rw - 44 : rw - 4;
        g.drawString(this.font, this.font.plainSubstrByWidth(title.getString(), maxTitleW), rx, headerY, titleCol, true);

        if (entry.configScreenOpener() != null) {
            int cfgW = 38;
            int cfgX = rx + rw - cfgW;
            boolean cfgHov = isInside(mouseX, mouseY, cfgX, headerY - 2, cfgW, 14);
            GrimoireRenderPipeline.drawArcanePanel(g, cfgX, headerY - 2, cfgW, 14, 2.0F,
                    cfgHov ? 0xEE263B63 : CARD_BG_TOP, CARD_BG_BOTTOM,
                    cfgHov ? BORDER_GOLD : BORDER_SUBTLE, false);
            g.drawCenteredString(this.font, Component.translatable("lizi_enchantments.grimoire.btn.config"),
                    cfgX + cfgW / 2, headerY + 1, cfgHov ? TEXT_GOLD : TEXT_TAB_INACTIVE);
            this.configShortcutZone = new ClickZone(cfgX, headerY - 2, cfgW, 14, () -> {
                this.playClickSound(1.15F);
                entry.configScreenOpener().accept(this);
            });
        }

        Component statusBadge = !status.enabled()
                ? Component.translatable("lizi_enchantments.grimoire.badge.disabled")
                : (status.isTreasure()
                ? Component.translatable("lizi_enchantments.grimoire.badge.treasure")
                : Component.translatable("lizi_enchantments.grimoire.badge.standard"));
        Component catLabel = Component.translatable(entry.category().getFullLabelKey());
        String subLine = statusBadge.getString() + "  ·  " + catLabel.getString();
        int subCol = !status.enabled() ? 0xFFFF8FA3 : (status.isTreasure() ? TEXT_GOLD : TEXT_TERTIARY);
        g.drawString(this.font, this.font.plainSubstrByWidth(subLine, rw - 4), rx, headerY + 13, subCol, false);

        // 固定顶栏分隔线
        GrimoireRenderPipeline.drawGlowLine(g, rx, this.detailTopY - 4, rx + rw, this.detailTopY - 4,
                1.0F, LiziGuiRenderApi.withAlpha(entry.themeColorRgb(), 0.75F), 0x333B4E6B, true);

        // 2. 下方 Scissor 裁剪可滚动详情视口（预留 6px 给最右侧细滚动条）
        int contentW = rw - 6;
        int viewTop = this.detailTopY;
        int viewBottom = this.detailBottomY;
        int viewH = Math.max(1, viewBottom - viewTop);
        boolean mouseInViewport = isInside(mouseX, mouseY, rx, viewTop, contentW, viewH);

        int cursorY = viewTop - Math.round(this.rightScrollOffset);
        int startCursorY = cursorY;

        g.enableScissor(rx - 1, viewTop, rx + contentW + 1, viewBottom);
        try {
            // (a) 紧凑静态展示条（高度 38px：左装备图标带悬停 Tooltip + 右特性徽章胶囊）
            int showcaseH = 38;
            List<ItemStack> icons = !entry.showcaseIcons().isEmpty()
                    ? entry.showcaseIcons()
                    : (enchObj != null ? this.resolveSupportedIconsFromRegistry(enchObj) : List.of());
            this.renderCompactShowcaseStrip(g, entry, status, icons, rx, cursorY, contentW, showcaseH,
                    mouseX, mouseY, mouseInViewport);
            cursorY += showcaseH + 6;

            // (b) 实时获取途径状态条（附魔台 / 村民 / 宝箱钓鱼）
            int pillGap = 4;
            int pillW = (contentW - pillGap * 2) / 3;
            drawAccessPill(g, rx, cursorY, pillW, Component.translatable("lizi_enchantments.grimoire.source.table"),
                    status.enabled() && status.allowEnchantingTable());
            drawAccessPill(g, rx + pillW + pillGap, cursorY, pillW, Component.translatable("lizi_enchantments.grimoire.source.villager"),
                    status.enabled() && status.allowVillagerTrade());
            drawAccessPill(g, rx + (pillW + pillGap) * 2, cursorY, pillW, Component.translatable("lizi_enchantments.grimoire.source.loot"),
                    status.enabled() && status.allowLootAndFishing());
            cursorY += 18;

            // (c) 推演等级选择条 + 自动折行动态数值面板
            Component lvLabel = Component.translatable("lizi_enchantments.grimoire.level_preview");
            g.drawString(this.font, lvLabel, rx, cursorY + 2, TEXT_TERTIARY, false);
            int lvBtnX = rx + this.font.width(lvLabel) + 6;
            for (int lv = 1; lv <= maxLevel; lv++) {
                String roman = lv <= ROMAN.length ? ROMAN[lv - 1] : String.valueOf(lv);
                int bw = Math.max(16, this.font.width(roman) + 8);
                boolean active = (lv == this.previewLevel);
                boolean hov = mouseInViewport && isInside(mouseX, mouseY, lvBtnX, cursorY, bw, 13);
                GrimoireRenderPipeline.drawArcanePanel(g, lvBtnX, cursorY, bw, 13, 2.0F,
                        active ? 0xEE23476E : CARD_BG_TOP, active ? 0xEE183354 : CARD_BG_BOTTOM,
                        active ? 0xFF70F3FF : (hov ? BORDER_GOLD : BORDER_SUBTLE), false);
                g.drawCenteredString(this.font, roman, lvBtnX + bw / 2, cursorY + 3, active ? TEXT_PRIMARY : TEXT_TAB_INACTIVE);
                final int targetLv = lv;
                this.detailScrollClickZones.add(new ClickZone(lvBtnX, cursorY, bw, 13, () -> {
                    this.previewLevel = targetLv;
                    this.playClickSound(1.0F + targetLv * 0.08F);
                }));
                lvBtnX += bw + 3;
            }
            boolean showCreativeBar = this.minecraft != null
                    && this.minecraft.player != null
                    && this.minecraft.player.isCreative()
                    && enchId != null
                    && enchObj != null;
            if (showCreativeBar) {
                cursorY = this.renderCreativeQuickActionBar(
                        g, entry, enchId, rx, contentW, lvBtnX, cursorY, mouseX, mouseY, mouseInViewport
                );
            } else {
                cursorY += 17;
            }

            List<Component> stats = entry.dynamicStatsProvider() != null
                    ? entry.dynamicStatsProvider().apply(this.previewLevel)
                    : List.of();
            if (stats != null && !stats.isEmpty()) {
                StringBuilder joined = new StringBuilder();
                for (int i = 0; i < stats.size(); i++) {
                    if (i > 0) {
                        joined.append("  ·  ");
                    }
                    joined.append(stats.get(i).getString());
                }
                List<FormattedCharSequence> statLines = this.font.split(Component.literal(joined.toString()), contentW - 10);
                int statBoxH = Math.max(16, statLines.size() * 10 + 6);
                GrimoireRenderPipeline.drawArcanePanel(g, rx, cursorY, contentW, statBoxH, 2.5F,
                        CARD_BG_TOP, CARD_BG_BOTTOM, 0x994CC9F0, false);
                int sy = cursorY + 4;
                for (FormattedCharSequence line : statLines) {
                    g.drawString(this.font, line, rx + 5, sy, TEXT_BODY, false);
                    sy += 10;
                }
                cursorY += statBoxH + 7;
            }

            // (d) 附魔核心机制正文（完整自动折行，使用高对比柔和白灰 #FFE2E8F0）
            List<FormattedCharSequence> descLines = this.font.split(entry.description(), contentW - 2);
            for (FormattedCharSequence line : descLines) {
                g.drawString(this.font, line, rx + 1, cursorY, TEXT_BODY, false);
                cursorY += 11;
            }
            cursorY += 6;

            // (d2) 秘传铭刻台触媒配方卡片（经由统一解析器读取，自动尊重黑名单、原版开关与第三方兜底）
            if (enchId != null && this.minecraft != null && this.minecraft.level != null) {
                Optional<InscriptionRecipe> recipeOpt =
                        InscriptionRecipeResolver.resolveForInscribe(this.minecraft.level, enchId);
                if (recipeOpt.isPresent()) {
                    cursorY = this.renderInscriptionRecipeCard(g, recipeOpt.get(), rx, cursorY, contentW,
                            mouseX, mouseY, mouseInViewport);
                    cursorY += 6;
                }
            }

            // (e) 拓展说明卡片列表（DetailSection：自动折行 + 动态高度 + 悬停图标 Tooltip）
            if (!entry.sections().isEmpty()) {
                for (DetailSection section : entry.sections()) {
                    cursorY = this.renderDetailSectionCard(g, section, rx, cursorY, contentW,
                            mouseX, mouseY, mouseInViewport);
                    cursorY += 6;
                }
            }

            // (f) 互斥附魔可点击跳转胶囊（自动换行，支持本体与附属互相跳转）
            if (enchId != null && enchObj != null) {
                List<ConflictEntry> conflicts = this.resolveExclusiveEnchantments(enchId, enchObj);
                if (!conflicts.isEmpty()) {
                    cursorY = this.renderConflictPillsWrapped(g, mouseX, mouseY, mouseInViewport,
                            rx, contentW, cursorY, conflicts);
                    cursorY += 4;
                }
            }
        } finally {
            g.disableScissor();
        }

        // 记录右侧内容总高度并钳制滚动
        this.rightContentHeight = Math.max(0, cursorY - startCursorY);
        this.clampRightScroll();

        // 右侧细滚动条（仅在内容超出视口高度时显示）
        float maxRightScroll = this.getMaxRightScroll();
        if (maxRightScroll > 1.0F) {
            int barX = rx + rw - 3;
            int barH = Math.max(18, (int) (viewH * ((float) viewH / this.rightContentHeight)));
            int barY = viewTop + (int) ((viewH - barH) * (this.rightScrollOffset / maxRightScroll));
            g.fill(barX, viewTop, barX + 2, viewBottom, 0x443B4E6B);
            g.fill(barX, barY, barX + 2, barY + barH, 0xDD70F3FF);
        }
    }

    /**
     * 渲染紧凑静态展示条（高度 38px，零逐帧动画，左侧真实物品图标 + 右侧特性徽章胶囊）。
     */
    private void renderCompactShowcaseStrip(
            GuiGraphics g,
            HandbookEntry entry,
            EntryStatus status,
            List<ItemStack> icons,
            int x,
            int y,
            int w,
            int h,
            int mouseX,
            int mouseY,
            boolean mouseInViewport
    ) {
        int themeRgb = entry.themeColorRgb();
        GrimoireRenderPipeline.drawArcanePanel(g, x, y, w, h, 3.0F,
                CARD_BG_TOP, CARD_BG_BOTTOM, LiziGuiRenderApi.withAlpha(themeRgb, 0.72F), false);
        GrimoireRenderPipeline.drawHorizontalGradient(g, x + 2, y + 2, w - 4, h - 4,
                LiziGuiRenderApi.withAlpha(themeRgb, 0.16F), LiziGuiRenderApi.withAlpha(themeRgb, 0.02F), false);

        // 左侧横向渲染最多 4 个适用装备图标（带浅框底座与悬停名称 Tooltip）
        int iconCount = Math.min(4, icons.size());
        int ix = x + 6;
        int iy = y + (h - 16) / 2;
        for (int i = 0; i < iconCount; i++) {
            ItemStack icon = icons.get(i);
            GrimoireRenderPipeline.drawArcanePanel(g, ix - 2, iy - 2, 20, 20, 2.0F,
                    0xCC0D1320, 0xCC131B2C, 0x883B4E6B, false);
            this.renderItemSafe(g, icon, ix, iy);
            if (mouseInViewport && isInside(mouseX, mouseY, ix - 2, iy - 2, 20, 20)) {
                this.hoveredTooltipStack = icon;
            }
            ix += 22;
        }

        // 右侧特性徽章列表（宝藏附魔自动前置亮金“★ 宝藏”徽章）
        List<BadgeVisual> badges = new ArrayList<>();
        if (status.isTreasure()) {
            badges.add(new BadgeVisual(
                    Component.translatable("lizi_enchantments.grimoire.mech.treasure").getString(),
                    0xFFD97D, true
            ));
        }
        for (Component badge : entry.mechanicBadges()) {
            badges.add(new BadgeVisual(badge.getString(), themeRgb, false));
        }

        int badgeAreaLeft = Math.max(x + 8, ix + 4);
        int badgeAreaRight = x + w - 5;
        if (badgeAreaLeft >= badgeAreaRight || badges.isEmpty()) {
            return;
        }

        int bx = badgeAreaLeft;
        int by = y + (badges.size() <= 2 ? (h - 13) / 2 : 5);
        for (BadgeVisual bv : badges) {
            int bw = this.font.width(bv.text) + 8;
            if (bx + bw > badgeAreaRight && bx > badgeAreaLeft) {
                bx = badgeAreaLeft;
                by += 15;
            }
            if (by + 12 > y + h - 2) {
                break;
            }
            if (bx + bw > badgeAreaRight) {
                bw = Math.max(18, badgeAreaRight - bx);
            }
            int bgTop = bv.gold ? 0xDD3D3014 : 0xCC182338;
            int bgBot = bv.gold ? 0xDD29200D : 0xCC11192A;
            int bdr = bv.gold ? 0xEEFFD97D : LiziGuiRenderApi.withAlpha(bv.accentRgb, 0.72F);
            int txtCol = bv.gold ? TEXT_GOLD : TEXT_PRIMARY;
            GrimoireRenderPipeline.drawArcanePanel(g, bx, by, bw, 12, 2.0F, bgTop, bgBot, bdr, false);
            g.drawCenteredString(this.font, this.font.plainSubstrByWidth(bv.text, bw - 4),
                    bx + bw / 2, by + 2, txtCol);
            bx += bw + 3;
        }
    }

    /**
     * 渲染单张可自动折行、动态高度的 {@link DetailSection} 拓展说明卡片，返回卡片底部 Y 坐标。
     */
    private int renderDetailSectionCard(
            GuiGraphics g,
            DetailSection section,
            int x,
            int y,
            int w,
            int mouseX,
            int mouseY,
            boolean mouseInViewport
    ) {
        int accent = section.accentColorRgb();
        boolean hasIcons = !section.icons().isEmpty();
        int headerH = hasIcons ? 18 : 13;
        List<FormattedCharSequence> bodyLines = this.font.split(section.body(), w - 12);
        int cardH = headerH + bodyLines.size() * 10 + 7;

        GrimoireRenderPipeline.drawArcanePanel(g, x, y, w, cardH, 3.0F,
                CARD_BG_TOP, CARD_BG_BOTTOM, LiziGuiRenderApi.withAlpha(accent, 0.68F), false);

        // 卡片顶栏左侧标题（提亮主题色或亮金 #FFFFE49E，确保深蓝底板高可读）
        int iconStripW = hasIcons ? Math.min(4, section.icons().size()) * 16 + 4 : 0;
        String headingText = this.font.plainSubstrByWidth(section.heading().getString(), Math.max(40, w - 12 - iconStripW));
        int headingCol = brightenCardHeadingColor(accent);
        g.drawString(this.font, headingText, x + 6, y + (hasIcons ? 5 : 4), headingCol, false);

        // 卡片顶栏右侧微型物品图标（显式复位着色保证原色高亮）
        if (hasIcons) {
            int count = Math.min(4, section.icons().size());
            int startIx = x + w - 6 - count * 16;
            for (int i = 0; i < count; i++) {
                ItemStack icon = section.icons().get(i);
                int ix = startIx + i * 16;
                int iy = y + 2;
                this.renderItemScaledSafe(g, icon, ix, iy, 0.85F);
                if (mouseInViewport && isInside(mouseX, mouseY, ix, iy, 14, 14)) {
                    this.hoveredTooltipStack = icon;
                }
            }
        }

        // 卡片正文（高对比柔和白灰 #FFE2E8F0，完整自动折行）
        int ty = y + headerH + 2;
        for (FormattedCharSequence line : bodyLines) {
            g.drawString(this.font, line, x + 6, ty, TEXT_BODY, false);
            ty += 10;
        }
        return y + cardH;
    }

    /**
     * 渲染轻量「秘传铭刻配方」小卡：展示所需密卷、特性材料图标（带数量与悬停物品 Tooltip）及经验消耗。
     */
    private int renderInscriptionRecipeCard(
            GuiGraphics g,
            InscriptionRecipe recipe,
            int x,
            int y,
            int w,
            int mouseX,
            int mouseY,
            boolean mouseInViewport
    ) {
        int cardH = 38;
        int accent = recipe.treasure() ? 0xFFE8C056 : 0xFF4CC9F0;
        GrimoireRenderPipeline.drawArcanePanel(g, x, y, w, cardH, 3.0F,
                CARD_BG_TOP, CARD_BG_BOTTOM, LiziGuiRenderApi.withAlpha(accent, 0.72F), false);

        // 顶行：标题 + 密卷级别 + 经验消耗
        Component heading = Component.translatable("lizi_enchantments.grimoire.inscription_recipe.title");
        g.drawString(this.font, heading, x + 6, y + 4, recipe.treasure() ? TEXT_GOLD : 0xFF9DF6FF, false);

        Component xpText = Component.translatable("lizi_enchantments.grimoire.inscription_recipe.xp", recipe.xpCost());
        int xpW = this.font.width(xpText);
        g.drawString(this.font, xpText, x + w - xpW - 6, y + 4, 0xFF86EFAC, false);

        // 底行：密卷 + 最多 2 项特性材料图标（带数量角标与原色高亮）+ 右侧密卷级别徽标
        List<ItemStack> icons = new ArrayList<>(3);
        icons.add(new ItemStack(recipe.getRequiredScrollItem(), 1));
        for (SizedIngredient mat : recipe.materials()) {
            ItemStack[] items = mat.getItems();
            if (items.length > 0) {
                int idx = (int) ((System.currentTimeMillis() / 1200L) % items.length);
                icons.add(items[idx]);
            }
        }

        int ix = x + 6;
        int iy = y + 17;
        g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        for (ItemStack icon : icons) {
            GrimoireRenderPipeline.drawArcanePanel(g, ix - 1, iy - 1, 18, 18, 1.5F,
                    0xB80A0F1A, 0xC40E1626, 0x883B4E6B, false);
            g.renderItem(icon, ix, iy);
            g.renderItemDecorations(this.font, icon, ix, iy);
            if (mouseInViewport && isInside(mouseX, mouseY, ix - 1, iy - 1, 18, 18)) {
                this.hoveredTooltipStack = icon;
            }
            ix += 22;
        }
        g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);

        Component tierLabel = Component.translatable(recipe.treasure()
                ? "lizi_enchantments.grimoire.inscription_recipe.tier_treasure"
                : "lizi_enchantments.grimoire.inscription_recipe.tier_common");
        int tierW = this.font.width(tierLabel);
        if (ix + tierW + 6 <= x + w) {
            g.drawString(this.font, tierLabel, x + w - tierW - 6, iy + 5,
                    recipe.treasure() ? TEXT_GOLD : TEXT_TERTIARY, false);
        }
        return y + cardH;
    }

    /**
     * 渲染支持自动换行的互斥附魔跳转胶囊行，返回底部 Y 坐标。
     */
    private int renderConflictPillsWrapped(
            GuiGraphics g,
            int mouseX,
            int mouseY,
            boolean mouseInViewport,
            int rx,
            int rw,
            int startY,
            List<ConflictEntry> conflicts
    ) {
        Component prefix = Component.translatable("lizi_enchantments.grimoire.exclusive_prefix");
        g.drawString(this.font, prefix, rx, startY + 2, TEXT_TERTIARY, false);
        int cx = rx + this.font.width(prefix) + 5;
        int cy = startY;
        for (ConflictEntry entry : conflicts) {
            int cw = this.font.width(entry.label) + 10;
            if (cx + cw > rx + rw && cx > rx) {
                cx = rx;
                cy += 15;
            }
            boolean clickable = entry.jumpEnchantmentId != null;
            boolean hov = clickable && mouseInViewport && isInside(mouseX, mouseY, cx, cy, cw, 13);
            GrimoireRenderPipeline.drawArcanePanel(g, cx, cy, cw, 13, 2.0F,
                    hov ? 0xEE5C2438 : 0xCC2C1524, 0xCC1E0E19,
                    hov ? 0xFFFF99AC : 0xB8CC5870, false);
            g.drawCenteredString(this.font, entry.label, cx + cw / 2, cy + 3,
                    clickable ? 0xFFFFD6DF : 0xFFE2B0BC);
            if (clickable) {
                final ResourceLocation jumpId = entry.jumpEnchantmentId;
                this.detailScrollClickZones.add(new ClickZone(cx, cy, cw, 13, () -> this.jumpToEnchantment(jumpId)));
            }
            cx += cw + 4;
        }
        return cy + 14;
    }

    /**
     * 渲染创造模式专属快捷操作栏（附魔主手 / 获取魔咒书 / 移除），仅创造模式且词条绑定有效附魔时显示。
     * 空间充足时紧邻「推演等级」同行右侧，空间不足则置于其正下方紧凑一行，并严格受 Scissor 视口裁剪。
     */
    private int renderCreativeQuickActionBar(
            GuiGraphics g,
            HandbookEntry entry,
            ResourceLocation enchId,
            int rx,
            int contentW,
            int lvEndX,
            int rowY,
            int mouseX,
            int mouseY,
            boolean mouseInViewport
    ) {
        Component applyLabel = Component.translatable("lizi_enchantments.grimoire.creative.apply");
        Component bookLabel = Component.translatable("lizi_enchantments.grimoire.creative.book");
        Component removeLabel = Component.translatable("lizi_enchantments.grimoire.creative.remove");

        int btnGap = 3;
        int pad = 6;
        int applyW = this.font.width(applyLabel) + pad;
        int bookW = this.font.width(bookLabel) + pad;
        int removeW = this.font.width(removeLabel) + pad;
        int totalW = applyW + bookW + removeW + btnGap * 2;

        boolean sameRow = (lvEndX + 5 + totalW <= rx + contentW);
        int barX = sameRow ? (rx + contentW - totalW) : rx;
        int barY = sameRow ? rowY : (rowY + 16);

        ItemStack mainHand = this.minecraft.player.getMainHandItem();
        boolean mainHandEmpty = mainHand.isEmpty();
        boolean mainHandCanApply = !mainHandEmpty && (mainHand.is(Items.BOOK) || this.canApplyToItem(enchId, mainHand));
        boolean mainHandHasEnch = this.hasEnchantmentOnItem(enchId, mainHand);
        String roman = this.previewLevel <= ROMAN.length
                ? ROMAN[this.previewLevel - 1]
                : String.valueOf(this.previewLevel);
        int themeRgb = entry.themeColorRgb();
        int targetLevel = this.previewLevel;

        // 1. 「附魔主手」按钮（主手为空或明显不适用时视觉置灰并提示原因，点击仍发包由服务端 ActionBar 兜底提示）
        int applyX = barX;
        boolean applyHov = mouseInViewport && isInside(mouseX, mouseY, applyX, barY, applyW, 13);
        int applyTop = mainHandCanApply ? (applyHov ? 0xEE234268 : 0xDD172A45) : (applyHov ? 0xCC1B2230 : 0xBB111622);
        int applyBot = mainHandCanApply ? (applyHov ? 0xEE18304E : 0xDD101F36) : 0xBB0D111A;
        int applyBdr = mainHandCanApply
                ? (applyHov ? BORDER_GOLD : LiziGuiRenderApi.withAlpha(themeRgb, 0.92F))
                : (applyHov ? 0xAA64748B : 0x7736455E);
        int applyTxt = mainHandCanApply ? TEXT_PRIMARY : 0xFF7B879B;
        LiziGuiRenderApi.drawArcanePanel(g, applyX, barY, applyW, 13, 2.0F, applyTop, applyBot, applyBdr, false);
        g.drawCenteredString(this.font, applyLabel, applyX + applyW / 2, barY + 3, applyTxt);
        if (applyHov) {
            if (mainHandCanApply) {
                this.hoveredTooltipText = Component.translatable("lizi_enchantments.grimoire.creative.apply.tooltip",
                        entry.title(), roman);
            } else if (mainHandEmpty) {
                this.hoveredTooltipText = Component.translatable("lizi_enchantments.grimoire.creative.apply.tooltip_empty");
            } else {
                this.hoveredTooltipText = Component.translatable("lizi_enchantments.grimoire.creative.apply.tooltip_incompatible");
            }
        }
        this.detailScrollClickZones.add(new ClickZone(applyX, barY, applyW, 13, () -> {
            this.playClickSound(mainHandCanApply ? 1.25F : 0.85F);
            PacketDistributor.sendToServer(new GrimoireCreativeActionPayload(
                    enchId, targetLevel, ActionType.APPLY_MAIN_HAND));
        }));

        // 2. 「获取魔咒书」按钮（随时可用）
        int bookX = applyX + applyW + btnGap;
        boolean bookHov = mouseInViewport && isInside(mouseX, mouseY, bookX, barY, bookW, 13);
        int bookTop = bookHov ? 0xEE1F3D5C : 0xDD142840;
        int bookBot = bookHov ? 0xEE152D46 : 0xDD0E1D30;
        int bookBdr = bookHov ? 0xFFFFE49E : 0xCC70C8E8;
        LiziGuiRenderApi.drawArcanePanel(g, bookX, barY, bookW, 13, 2.0F, bookTop, bookBot, bookBdr, false);
        g.drawCenteredString(this.font, bookLabel, bookX + bookW / 2, barY + 3, bookHov ? TEXT_GOLD : TEXT_PRIMARY);
        if (bookHov) {
            this.hoveredTooltipText = Component.translatable("lizi_enchantments.grimoire.creative.book.tooltip",
                    entry.title(), roman);
        }
        this.detailScrollClickZones.add(new ClickZone(bookX, barY, bookW, 13, () -> {
            this.playClickSound(1.18F);
            PacketDistributor.sendToServer(new GrimoireCreativeActionPayload(
                    enchId, targetLevel, ActionType.GIVE_BOOK));
        }));

        // 3. 「移除」按钮（仅当主手已拥有当前附魔时亮起并可点击，否则置灰不可点击）
        int removeX = bookX + bookW + btnGap;
        boolean removeHov = mouseInViewport && isInside(mouseX, mouseY, removeX, barY, removeW, 13);
        int removeTop = mainHandHasEnch ? (removeHov ? 0xEE592030 : 0xDD3D1B26) : 0x99101520;
        int removeBot = mainHandHasEnch ? (removeHov ? 0xEE3F1521 : 0xDD291119) : 0x990C1018;
        int removeBdr = mainHandHasEnch ? (removeHov ? 0xFFFF8FA3 : 0xDDD97745) : 0x552E384A;
        int removeTxt = mainHandHasEnch ? (removeHov ? 0xFFFFE4E6 : 0xFFFFC2B3) : 0xFF5D677A;
        LiziGuiRenderApi.drawArcanePanel(g, removeX, barY, removeW, 13, 2.0F, removeTop, removeBot, removeBdr, false);
        g.drawCenteredString(this.font, removeLabel, removeX + removeW / 2, barY + 3, removeTxt);
        if (removeHov) {
            this.hoveredTooltipText = mainHandHasEnch
                    ? Component.translatable("lizi_enchantments.grimoire.creative.remove.tooltip", entry.title())
                    : Component.translatable("lizi_enchantments.grimoire.creative.remove.tooltip_disabled");
        }
        if (mainHandHasEnch) {
            this.detailScrollClickZones.add(new ClickZone(removeX, barY, removeW, 13, () -> {
                this.playClickSound(0.92F);
                PacketDistributor.sendToServer(new GrimoireCreativeActionPayload(
                        enchId, targetLevel, ActionType.REMOVE_MAIN_HAND));
            }));
        }

        return barY + 17;
    }

    private void drawAccessPill(GuiGraphics g, int x, int y, int w, Component label, boolean active) {
        int topC = active ? 0xDD153A48 : 0xCC151B28;
        int botC = active ? 0xDD0E2833 : 0xCC101520;
        int bdr = active ? 0xCC5CE1E6 : 0x773B4E6B;
        GrimoireRenderPipeline.drawArcanePanel(g, x, y, w, 14, 2.0F, topC, botC, bdr, false);
        String prefix = active ? "✓ " : "✕ ";
        String text = this.font.plainSubstrByWidth(prefix + label.getString(), w - 6);
        g.drawCenteredString(this.font, text, x + w / 2, y + 3, active ? TEXT_PRIMARY : TEXT_TERTIARY);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        int mx = (int) mouseX;
        int my = (int) mouseY;

        // 1. 顶部模组专题书签与翻页箭头
        for (ClickZone zone : this.moduleTabZones) {
            if (zone.contains(mx, my)) {
                zone.action.run();
                return true;
            }
        }
        // 2. 左侧「主手」按钮与 7 颗分类胶囊
        if (this.mainHandBtnZone != null && this.mainHandBtnZone.contains(mx, my)) {
            this.mainHandBtnZone.action.run();
            return true;
        }
        for (ClickZone zone : this.categoryChipZones) {
            if (zone.contains(mx, my)) {
                zone.action.run();
                return true;
            }
        }
        // 3. 右上角固定「配置」按钮
        if (this.configShortcutZone != null && this.configShortcutZone.contains(mx, my)) {
            this.configShortcutZone.action.run();
            return true;
        }
        // 4. 右侧 Scissor 视口内控件（严格先校验鼠标在可视区域内，防止误点滚出视野的隐藏按钮！）
        if (isInside(mx, my, this.rightPageX, this.detailTopY, this.rightPageW - 6, this.detailBottomY - this.detailTopY)) {
            for (ClickZone zone : this.detailScrollClickZones) {
                if (zone.contains(mx, my)) {
                    zone.action.run();
                    return true;
                }
            }
        }
        // 5. 左侧附魔目录列表点击
        if (mx >= this.leftPageX && mx <= this.leftPageX + this.leftPageW && my >= this.listTopY && my <= this.listBottomY) {
            int rowH = 19;
            int idx = (int) ((my - this.listTopY + this.leftScrollOffset) / rowH);
            if (idx >= 0 && idx < this.filteredList.size()) {
                this.selectEntry(this.filteredList.get(idx));
                this.playClickSound(1.0F);
                return true;
            }
        }

        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX >= this.leftPageX - 4 && mouseX <= this.leftPageX + this.leftPageW + 6
                && mouseY >= this.listTopY && mouseY <= this.listBottomY) {
            this.leftTargetScroll -= (float) (scrollY * 22.0D);
            this.clampLeftScroll();
            return true;
        }
        if (mouseX >= this.rightPageX - 2 && mouseX <= this.rightPageX + this.rightPageW + 2
                && mouseY >= this.detailTopY && mouseY <= this.detailBottomY) {
            this.rightTargetScroll -= (float) (scrollY * 24.0D);
            this.clampRightScroll();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (this.searchBox != null && this.searchBox.isFocused()) {
            return super.keyPressed(keyCode, scanCode, modifiers);
        }
        if (GrimoireTooltipHotkeyHandler.isOpenKeyPressed(keyCode, scanCode)) {
            this.onClose();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.setScreen(this.parent);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private void jumpToEnchantment(ResourceLocation enchantmentId) {
        if (enchantmentId == null) {
            return;
        }
        Optional<HandbookEntry> found = LiziHandbookApi.findEntryByEnchantment(enchantmentId);
        if (found.isEmpty()) {
            return;
        }
        HandbookEntry target = found.get();
        this.selectedModuleId = LiziHandbookApi.MODULE_ALL;
        this.selectedCategory = null;
        this.mainHandFilter = false;
        this.searchQuery = "";
        if (this.searchBox != null) {
            this.searchBox.setValue("");
        }
        this.rebuildFilteredList();
        this.selectEntry(target);
        int idx = this.filteredList.indexOf(target);
        if (idx >= 0) {
            this.leftTargetScroll = Math.max(0.0F, idx * 19.0F - 38.0F);
            this.clampLeftScroll();
        }
        this.playClickSound(1.2F);
    }

    private void ensureModuleVisible(ResourceLocation moduleId) {
        List<HandbookModule> modules = LiziHandbookApi.getRegisteredModules();
        for (int i = 0; i < modules.size(); i++) {
            if (modules.get(i).id().equals(moduleId)) {
                if (i >= MAX_VISIBLE_MODULES) {
                    this.modulePageOffset = i - MAX_VISIBLE_MODULES + 1;
                }
                return;
            }
        }
    }

    private float getMaxLeftScroll() {
        int contentH = this.filteredList.size() * 19;
        int viewH = Math.max(1, this.listBottomY - this.listTopY);
        return Math.max(0.0F, contentH - viewH);
    }

    private void clampLeftScroll() {
        this.leftTargetScroll = Mth.clamp(this.leftTargetScroll, 0.0F, this.getMaxLeftScroll());
    }

    private float getMaxRightScroll() {
        int viewH = Math.max(1, this.detailBottomY - this.detailTopY);
        return Math.max(0.0F, this.rightContentHeight - viewH);
    }

    private void clampRightScroll() {
        this.rightTargetScroll = Mth.clamp(this.rightTargetScroll, 0.0F, this.getMaxRightScroll());
    }

    @Nullable
    private Enchantment lookupEnchantment(@Nullable ResourceLocation enchantmentId) {
        if (this.minecraft == null || this.minecraft.level == null || enchantmentId == null) {
            return null;
        }
        RegistryAccess access = this.minecraft.level.registryAccess();
        Optional<Registry<Enchantment>> reg = access.registry(Registries.ENCHANTMENT);
        return reg.map(r -> r.get(enchantmentId)).orElse(null);
    }

    private boolean canApplyToItem(@Nullable ResourceLocation enchantmentId, ItemStack stack) {
        if (this.minecraft == null || this.minecraft.level == null || enchantmentId == null) {
            return true;
        }
        Optional<Registry<Enchantment>> reg = this.minecraft.level.registryAccess().registry(Registries.ENCHANTMENT);
        if (reg.isEmpty()) {
            return true;
        }
        Optional<Holder.Reference<Enchantment>> holderOpt =
                reg.get().getHolder(ResourceKey.create(Registries.ENCHANTMENT, enchantmentId));
        return holderOpt.map(stack::supportsEnchantment).orElse(true);
    }

    private boolean hasEnchantmentOnItem(@Nullable ResourceLocation enchantmentId, ItemStack stack) {
        if (stack.isEmpty() || this.minecraft == null || this.minecraft.level == null || enchantmentId == null) {
            return false;
        }
        Optional<Registry<Enchantment>> reg = this.minecraft.level.registryAccess().registry(Registries.ENCHANTMENT);
        if (reg.isEmpty()) {
            return false;
        }
        Optional<Holder.Reference<Enchantment>> holderOpt =
                reg.get().getHolder(ResourceKey.create(Registries.ENCHANTMENT, enchantmentId));
        return holderOpt.map(holder -> EnchantmentHelper.getEnchantmentsForCrafting(stack).getLevel(holder) > 0)
                .orElse(false);
    }

    private List<ItemStack> resolveSupportedIconsFromRegistry(Enchantment ench) {
        HolderSet<Item> supported = ench.definition().supportedItems();
        List<ItemStack> result = new ArrayList<>();
        for (Holder<Item> holder : supported) {
            result.add(new ItemStack(holder.value()));
            if (result.size() >= 4) {
                break;
            }
        }
        return result;
    }

    private List<ConflictEntry> resolveExclusiveEnchantments(ResourceLocation selfId, Enchantment ench) {
        List<ConflictEntry> list = new ArrayList<>();
        Set<ResourceLocation> seen = new LinkedHashSet<>();
        for (Holder<Enchantment> holder : ench.exclusiveSet()) {
            Optional<ResourceKey<Enchantment>> keyOpt = holder.unwrapKey();
            if (keyOpt.isEmpty()) {
                continue;
            }
            ResourceLocation id = keyOpt.get().location();
            if (id.equals(selfId) || !seen.add(id)) {
                continue;
            }
            String label = holder.value().description().getString();
            boolean jumpable = LiziHandbookApi.findEntryByEnchantment(id).isPresent();
            list.add(new ConflictEntry(label, jumpable ? id : null));
        }
        return list;
    }

    /**
     * 安全渲染物品图标：在调用前后显式复位着色与混合状态，确保图标以 100% 原色高亮显示。
     */
    private void renderItemSafe(GuiGraphics g, ItemStack stack, int x, int y) {
        g.flush();
        g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        g.renderItem(stack, x, y);
        g.flush();
        g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private void renderItemScaledSafe(GuiGraphics g, ItemStack stack, int x, int y, float scale) {
        g.flush();
        g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        g.pose().pushPose();
        g.pose().translate(x, y, 0.0F);
        g.pose().scale(scale, scale, 1.0F);
        g.renderItem(stack, 0, 0);
        g.pose().popPose();
        g.flush();
        g.setColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /**
     * 保障拓展卡片标题在深蓝底板上的亮度：过暗的主题色自动向亮白提亮，灰暗色回退至亮金 #FFFFE49E。
     */
    private static int brightenCardHeadingColor(int rgb) {
        int r = (rgb >>> 16) & 0xFF;
        int g = (rgb >>> 8) & 0xFF;
        int b = rgb & 0xFF;
        float luma = 0.299F * r + 0.587F * g + 0.114F * b;
        if (luma < 140.0F) {
            return TEXT_GOLD;
        }
        int nr = Math.min(255, (int) Mth.lerp(0.22F, r, 255));
        int ng = Math.min(255, (int) Mth.lerp(0.22F, g, 255));
        int nb = Math.min(255, (int) Mth.lerp(0.22F, b, 255));
        return 0xFF000000 | (nr << 16) | (ng << 8) | nb;
    }

    private void playClickSound(float pitch) {
        if (this.minecraft != null) {
            this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, pitch, 0.55F));
        }
    }

    private static boolean isInside(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private record ClickZone(int x, int y, int w, int h, Runnable action) {
        boolean contains(int mx, int my) {
            return isInside(mx, my, x, y, w, h);
        }
    }

    private record ConflictEntry(String label, @Nullable ResourceLocation jumpEnchantmentId) {
    }

    private record BadgeVisual(String text, int accentRgb, boolean gold) {
    }
}
