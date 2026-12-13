package com.lizi.enchantments.client.gui.grimoire;

import com.lizi.enchantments.LiziEnchantments;
import com.lizi.enchantments.client.gui.ConfigScreenHelper;
import com.lizi.enchantments.compat.MekanismCompat;
import com.lizi.enchantments.config.LiziCompatConfig;
import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.config.LiziEnchantmentsConfig.EnchantmentAccessConfig;
import com.lizi.enchantments.config.LiziEnchantmentsConfig.EnchantmentCategory;
import com.lizi.enchantments.config.LiziEnchantmentsConfig.EnchantmentConfigDescriptor;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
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
import net.minecraft.world.item.enchantment.Enchantment;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * 《栗子的附魔手册》自定义星辉魔导书 GUI（MVP）：
 * - 基于 GrimoireRenderPipeline 的深空暗夜蓝 + 烫金切角双页书本；
 * - 实时读取注册表（最高等级、适用物品、互斥组）与配置（启用/宝藏/获取途径/动态数值）；
 * - 内置微型程序化实时演武场与「万象投射·弹药图鉴（含 Mekanism 联动状态）」专题页。
 */
@OnlyIn(Dist.CLIENT)
public final class EnchantmentGrimoireScreen extends Screen {
    private static final String[] ROMAN = {"I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};

    private final Screen parent;
    private final long openTimeNanos;

    // 布局坐标
    private int bookX;
    private int bookY;
    private int bookW;
    private int bookH;
    private int leftPageX;
    private int leftPageW;
    private int rightPageX;
    private int rightPageW;
    private int listTopY;
    private int listBottomY;

    // 状态与动画
    private EnchantmentCategory selectedCategory = EnchantmentCategory.ALL;
    private boolean payloadAtlasMode = false;
    private boolean mainHandFilter = false;
    private String searchQuery = "";
    private final List<EnchantmentConfigDescriptor> filteredList = new ArrayList<>();
    private EnchantmentConfigDescriptor selectedDescriptor;
    private int previewLevel = 1;
    private float scrollOffset = 0.0F;
    private float targetScroll = 0.0F;
    private float pageFade = 1.0F;
    private EditBox searchBox;

    // 动态可点击区域（每帧刷新）
    private final List<ClickZone> tabZones = new ArrayList<>();
    private final List<ClickZone> levelZones = new ArrayList<>();
    private final List<ClickZone> conflictZones = new ArrayList<>();
    private ClickZone mainHandBtnZone;
    private ClickZone configShortcutZone;

    // 背景漂浮星尘种子
    private final float[] dustX = new float[24];
    private final float[] dustY = new float[24];
    private final float[] dustSpeed = new float[24];
    private final float[] dustSize = new float[24];

    public EnchantmentGrimoireScreen(Screen parent, String initialSectionKey) {
        super(Component.translatable("lizi_enchantments.grimoire.title"));
        this.parent = parent;
        this.openTimeNanos = System.nanoTime();

        // 确定性伪随机星尘参数
        for (int i = 0; i < dustX.length; i++) {
            float seed = (i + 1) * 1.6180339F;
            dustX[i] = (seed * 37.3F) % 1.0F;
            dustY[i] = (seed * 73.1F) % 1.0F;
            dustSpeed[i] = 0.015F + (i % 5) * 0.008F;
            dustSize[i] = 1.6F + (i % 3) * 0.9F;
        }

        if (initialSectionKey != null && !initialSectionKey.isBlank()) {
            for (EnchantmentConfigDescriptor desc : LiziEnchantmentsConfig.getAllEnchantmentDescriptors()) {
                if (desc.sectionKey().equals(initialSectionKey)) {
                    this.selectedDescriptor = desc;
                    break;
                }
            }
        }
        if (this.selectedDescriptor == null && !LiziEnchantmentsConfig.getAllEnchantmentDescriptors().isEmpty()) {
            this.selectedDescriptor = LiziEnchantmentsConfig.getAllEnchantmentDescriptors().get(0);
        }
    }

    @Override
    protected void init() {
        this.bookW = Math.min(430, this.width - 20);
        this.bookH = Math.min(262, this.height - 52);
        this.bookX = (this.width - this.bookW) / 2;
        this.bookY = Math.max(26, (this.height - this.bookH) / 2 + 10);

        this.leftPageX = this.bookX + 10;
        this.leftPageW = Math.max(132, (int) (this.bookW * 0.38F));
        this.rightPageX = this.leftPageX + this.leftPageW + 14;
        this.rightPageW = this.bookX + this.bookW - 10 - this.rightPageX;

        int searchY = this.bookY + 28;
        int filterBtnW = 42;
        int searchW = Math.max(60, this.leftPageW - filterBtnW - 4);
        this.searchBox = new EditBox(this.font, this.leftPageX, searchY, searchW, 15,
                Component.translatable("lizi_enchantments.grimoire.search"));
        this.searchBox.setBordered(false);
        this.searchBox.setTextColor(0xFFEAF6FF);
        this.searchBox.setHint(Component.translatable("lizi_enchantments.grimoire.search_hint").withStyle(ChatFormatting.DARK_GRAY));
        this.searchBox.setValue(this.searchQuery);
        this.searchBox.setResponder(text -> {
            this.searchQuery = text;
            this.rebuildFilteredList();
        });
        this.addRenderableWidget(this.searchBox);

        this.mainHandBtnZone = new ClickZone(
                this.leftPageX + searchW + 4, searchY - 2, filterBtnW, 17,
                () -> {
                    this.mainHandFilter = !this.mainHandFilter;
                    this.playClickSound(1.15F);
                    this.rebuildFilteredList();
                }
        );

        this.listTopY = searchY + 21;
        this.listBottomY = this.bookY + this.bookH - 12;

        this.rebuildFilteredList();
    }

    private void rebuildFilteredList() {
        this.filteredList.clear();
        String query = this.searchQuery == null ? "" : this.searchQuery.trim().toLowerCase(Locale.ROOT);
        ItemStack mainHand = this.minecraft != null && this.minecraft.player != null
                ? this.minecraft.player.getMainHandItem() : ItemStack.EMPTY;

        for (EnchantmentConfigDescriptor desc : LiziEnchantmentsConfig.getAllEnchantmentDescriptors()) {
            if (this.selectedCategory != EnchantmentCategory.ALL && desc.category() != this.selectedCategory) {
                continue;
            }
            if (this.mainHandFilter && !mainHand.isEmpty() && !this.canApplyToItem(desc.sectionKey(), mainHand)) {
                continue;
            }
            if (!query.isEmpty()) {
                String localized = Component.translatable(desc.nameLangKey()).getString().toLowerCase(Locale.ROOT);
                String descText = Component.translatable(desc.nameLangKey() + ".desc").getString().toLowerCase(Locale.ROOT);
                if (!localized.contains(query) && !desc.sectionKey().contains(query) && !descText.contains(query)) {
                    continue;
                }
            }
            this.filteredList.add(desc);
        }

        if (!this.filteredList.isEmpty() && (this.selectedDescriptor == null || !this.filteredList.contains(this.selectedDescriptor))) {
            this.selectedDescriptor = this.filteredList.get(0);
            this.previewLevel = 1;
            this.pageFade = 0.0F;
        }
        this.clampScroll();
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        // 自定义深邃星辉幕布，替代原版灰暗背景
        float elapsed = (System.nanoTime() - this.openTimeNanos) / 1_000_000_000.0F;
        float bgAlpha = Mth.clamp(elapsed / 0.20F, 0.0F, 1.0F);
        int topCol = GrimoireRenderPipeline.withAlpha(0x060916, 0.72F * bgAlpha);
        int botCol = GrimoireRenderPipeline.withAlpha(0x0D142B, 0.84F * bgAlpha);
        graphics.fillGradient(0, 0, this.width, this.height, topCol, botCol);

        // 漂浮星尘微粒
        for (int i = 0; i < dustX.length; i++) {
            float yNorm = (dustY[i] - elapsed * dustSpeed[i]) % 1.0F;
            if (yNorm < 0.0F) {
                yNorm += 1.0F;
            }
            float px = dustX[i] * this.width + Mth.sin(elapsed * 0.8F + i) * 8.0F;
            float py = yNorm * this.height;
            float twinkle = 0.30F + 0.40F * Mth.sin(elapsed * 2.5F + i * 1.7F);
            int rgb = (i % 3 == 0) ? 0xE8C056 : 0x64DFDF;
            GrimoireRenderPipeline.drawGlowDisc(graphics, px, py, dustSize[i],
                    GrimoireRenderPipeline.withAlpha(rgb, twinkle * bgAlpha), true);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        this.renderBackground(graphics, mouseX, mouseY, partialTick);

        float timeSec = (System.nanoTime() - this.openTimeNanos) / 1_000_000_000.0F;
        // 0.24s 弹簧展开动效（ease-out-back）
        float openT = Mth.clamp(timeSec / 0.24F, 0.0F, 1.0F);
        float c1 = 1.70158F;
        float c3 = c1 + 1.0F;
        float eased = openT >= 1.0F ? 1.0F : 1.0F + c3 * (float) Math.pow(openT - 1.0F, 3.0D) + c1 * (float) Math.pow(openT - 1.0F, 2.0D);
        float scale = Mth.lerp(eased, 0.86F, 1.0F);

        // 丝滑惯性滚动与切页渐显
        this.scrollOffset = Mth.lerp(0.28F, this.scrollOffset, this.targetScroll);
        this.pageFade = Math.min(1.0F, this.pageFade + 0.14F);

        graphics.pose().pushPose();
        if (openT < 1.0F) {
            float cx = this.bookX + this.bookW * 0.5F;
            float cy = this.bookY + this.bookH * 0.5F;
            graphics.pose().translate(cx, cy, 0.0F);
            graphics.pose().scale(scale, scale, 1.0F);
            graphics.pose().translate(-cx, -cy, 0.0F);
        }

        // 1. 顶部外置分类书签栏
        this.renderCategoryTabs(graphics, mouseX, mouseY, timeSec);

        // 2. 魔导书本体（外封烫金底板 + 深蓝星辉书页 + 中缝立体书脊阴影）
        GrimoireRenderPipeline.drawArcanePanel(
                graphics, this.bookX - 3, this.bookY - 3, this.bookW + 6, this.bookH + 6, 7.0F,
                0xF2121933, 0xF50B1022, 0xDCE8C056, true
        );
        GrimoireRenderPipeline.drawArcanePanel(
                graphics, this.bookX, this.bookY, this.bookW, this.bookH, 5.0F,
                0xEE151E3D, 0xF20E152C, 0x777EA6E8, false
        );

        // 立体书脊中缝渐变阴影
        int spineX = this.leftPageX + this.leftPageW + 6;
        GrimoireRenderPipeline.drawHorizontalGradient(graphics, spineX - 10, this.bookY + 5, 10, this.bookH - 10, 0x00050712, 0xAA040610, false);
        GrimoireRenderPipeline.drawHorizontalGradient(graphics, spineX, this.bookY + 5, 10, this.bookH - 10, 0xAA040610, 0x00050712, false);
        GrimoireRenderPipeline.drawGlowLine(graphics, spineX, this.bookY + 8, spineX, this.bookY + this.bookH - 8, 1.1F, 0x33E8C056, 0x88E8C056, true);

        // 3. 左页：书名、搜索框、主手过滤按钮与附魔目录
        this.renderLeftPage(graphics, mouseX, mouseY, timeSec);

        // 4. 右页：详情或万象弹药图鉴
        if (this.payloadAtlasMode) {
            this.renderPayloadAtlasRightPage(graphics, mouseX, mouseY, timeSec);
        } else {
            this.renderEnchantmentDetailRightPage(graphics, mouseX, mouseY, timeSec);
        }

        // 5. 渲染原生输入框 Widget（仅搜索框）
        super.render(graphics, mouseX, mouseY, partialTick);

        graphics.pose().popPose();
    }

    private void renderCategoryTabs(GuiGraphics g, int mouseX, int mouseY, float timeSec) {
        this.tabZones.clear();
        EnchantmentCategory[] cats = EnchantmentCategory.values();
        int totalTabs = cats.length + 1;
        int tabGap = 3;
        int tabW = Math.min(58, (this.bookW - 14 - tabGap * (totalTabs - 1)) / totalTabs);
        int startX = this.bookX + 7;

        int tabBottom = this.bookY - 4;
        for (int i = 0; i < totalTabs; i++) {
            boolean isAtlas = (i == cats.length);
            boolean active = isAtlas ? this.payloadAtlasMode : (!this.payloadAtlasMode && this.selectedCategory == cats[i]);
            int tx = startX + i * (tabW + tabGap);
            int th = active ? 18 : 16;
            int ty = tabBottom - th;
            boolean hovered = isInside(mouseX, mouseY, tx, ty, tabW, th);

            int topCol = isAtlas
                    ? (active ? 0xF53B275E : 0xCC24183D)
                    : (active ? 0xF5213263 : 0xCC121A36);
            int botCol = active ? 0xF5151E3D : 0xCC0D1328;
            int border = isAtlas
                    ? (active || hovered ? 0xFF70F3FF : 0x99B388FF)
                    : (active || hovered ? 0xFFE8C056 : 0x666D8AC8);

            GrimoireRenderPipeline.drawArcanePanel(g, tx, ty, tabW, th, 3.0F, topCol, botCol, border, false);
            if (active) {
                int glowCol = isAtlas ? 0xEE70F3FF : 0xEEE8C056;
                GrimoireRenderPipeline.drawGlowLine(g, tx + 4, tabBottom, tx + tabW - 4, tabBottom, 1.5F,
                        glowCol & 0x00FFFFFF, glowCol, true);
            }

            Component label = isAtlas
                    ? Component.translatable("lizi_enchantments.grimoire.tab.payload_atlas")
                    : Component.translatable(cats[i].getTranslationKey());
            String trimmed = this.font.plainSubstrByWidth(label.getString(), tabW - 6);
            int textColor = isAtlas
                    ? (active ? 0xFF9DF6FF : 0xFFD2B4FF)
                    : (active ? 0xFFFFE599 : (hovered ? 0xFFE4F0FF : 0xFFA3B4D6));
            g.drawCenteredString(this.font, trimmed, tx + tabW / 2, ty + (active ? 5 : 4), textColor);

            final int idx = i;
            this.tabZones.add(new ClickZone(tx, ty, tabW, th, () -> {
                this.playClickSound(isAtlas ? 1.25F : 1.05F);
                if (isAtlas) {
                    this.payloadAtlasMode = true;
                } else {
                    this.payloadAtlasMode = false;
                    this.selectedCategory = cats[idx];
                    this.rebuildFilteredList();
                }
                this.pageFade = 0.0F;
            }));
        }
    }

    private void renderLeftPage(GuiGraphics g, int mouseX, int mouseY, float timeSec) {
        // 顶部魔导书标题 + 细金分隔线
        Component header = Component.translatable("lizi_enchantments.grimoire.header");
        g.drawCenteredString(this.font, header, this.leftPageX + this.leftPageW / 2, this.bookY + 10, 0xFFFFE49E);
        GrimoireRenderPipeline.drawGlowLine(
                g, this.leftPageX + 4, this.bookY + 22, this.leftPageX + this.leftPageW - 4, this.bookY + 22,
                1.0F, 0x15E8C056, 0xAAE8C056, true
        );

        // 搜索框深空底座
        if (this.searchBox != null) {
            GrimoireRenderPipeline.drawArcanePanel(
                    g, this.searchBox.getX() - 3, this.searchBox.getY() - 3,
                    this.searchBox.getWidth() + 5, 17, 2.5F,
                    0xEE0A0F20, 0xEE0F172E, this.searchBox.isFocused() ? 0xCC70F3FF : 0x775A77B0, false
            );
        }

        // 「主手过滤」紧凑切换按钮
        if (this.mainHandBtnZone != null) {
            boolean hov = this.mainHandBtnZone.contains(mouseX, mouseY);
            int topC = this.mainHandFilter ? 0xEE1D4E5F : 0xDD111A33;
            int botC = this.mainHandFilter ? 0xEE123446 : 0xDD0B1124;
            int bdr = this.mainHandFilter ? 0xFF70F3FF : (hov ? 0xCCE8C056 : 0x775A77B0);
            GrimoireRenderPipeline.drawArcanePanel(g, mainHandBtnZone.x, mainHandBtnZone.y, mainHandBtnZone.w, mainHandBtnZone.h,
                    2.5F, topC, botC, bdr, false);
            String label = Component.translatable("lizi_enchantments.grimoire.filter.hand").getString();
            g.drawCenteredString(this.font, this.font.plainSubstrByWidth(label, mainHandBtnZone.w - 4),
                    mainHandBtnZone.x + mainHandBtnZone.w / 2, mainHandBtnZone.y + 4,
                    this.mainHandFilter ? 0xFF9DF6FF : 0xFFB8C7E2);
        }

        // 目录列表容器
        int listH = this.listBottomY - this.listTopY;
        g.enableScissor(this.leftPageX - 2, this.listTopY, this.leftPageX + this.leftPageW + 2, this.listBottomY);
        try {
            if (this.filteredList.isEmpty()) {
                Component empty = Component.translatable("lizi_enchantments.grimoire.empty_list");
                g.drawCenteredString(this.font, empty, this.leftPageX + this.leftPageW / 2, this.listTopY + listH / 2 - 4, 0xFF8393B3);
            } else {
                int rowH = 19;
                for (int i = 0; i < this.filteredList.size(); i++) {
                    EnchantmentConfigDescriptor desc = this.filteredList.get(i);
                    float ry = this.listTopY + i * rowH - this.scrollOffset;
                    if (ry + rowH < this.listTopY || ry > this.listBottomY) {
                        continue;
                    }
                    boolean selected = !this.payloadAtlasMode && desc == this.selectedDescriptor;
                    boolean hovered = isInside(mouseX, mouseY, this.leftPageX, (int) ry, this.leftPageW, rowH - 1)
                            && mouseY >= this.listTopY && mouseY <= this.listBottomY;

                    if (selected) {
                        GrimoireRenderPipeline.drawHorizontalGradient(g, this.leftPageX, ry, this.leftPageW, rowH - 2,
                                0xAA25497A, 0x223B72B0, false);
                        GrimoireRenderPipeline.drawGlowLine(g, this.leftPageX, ry + 1, this.leftPageX, ry + rowH - 3,
                                2.2F, 0xFF70F3FF, 0xFFE8C056, true);
                    } else if (hovered) {
                        GrimoireRenderPipeline.drawHorizontalGradient(g, this.leftPageX, ry, this.leftPageW, rowH - 2,
                                0x5522365E, 0x1022365E, false);
                    }

                    boolean enabled = desc.access().isEnabled();
                    boolean treasure = desc.access().isTreasureEnchantment();

                    // 左侧状态微光点
                    int dotCol = !enabled ? 0xCCFF595E : (treasure ? 0xFFE8C056 : 0xCC64DFDF);
                    GrimoireRenderPipeline.drawGlowDisc(g, this.leftPageX + 6.5F, ry + (rowH - 2) * 0.5F,
                            selected ? 3.2F : 2.2F, dotCol, true);

                    String name = Component.translatable(desc.nameLangKey()).getString();
                    String clipped = this.font.plainSubstrByWidth(name, this.leftPageW - 26);
                    int textCol = !enabled ? 0xFF9C5E66 : (selected ? 0xFFFFFFFF : (hovered ? 0xFFE5F2FF : 0xFFBCCCE8));
                    g.drawString(this.font, clipped, this.leftPageX + 13, (int) ry + 5, textCol, false);

                    if (treasure && enabled) {
                        g.drawString(this.font, "★", this.leftPageX + this.leftPageW - 10, (int) ry + 5, 0xFFFFD866, false);
                    }
                }
            }
        } finally {
            g.disableScissor();
        }

        // 极细星辉滚动条
        float maxScroll = this.getMaxScroll();
        if (maxScroll > 1.0F) {
            int barX = this.leftPageX + this.leftPageW + 1;
            int barH = Math.max(16, (int) (listH * (listH / (listH + maxScroll))));
            int barY = this.listTopY + (int) ((listH - barH) * (this.scrollOffset / maxScroll));
            g.fill(barX, this.listTopY, barX + 2, this.listBottomY, 0x33465D8F);
            g.fill(barX, barY, barX + 2, barY + barH, 0xCCE8C056);
        }
    }

    private void renderEnchantmentDetailRightPage(GuiGraphics g, int mouseX, int mouseY, float timeSec) {
        this.levelZones.clear();
        this.conflictZones.clear();
        this.configShortcutZone = null;

        if (this.selectedDescriptor == null) {
            return;
        }
        EnchantmentConfigDescriptor desc = this.selectedDescriptor;
        EnchantmentAccessConfig access = desc.access();
        Enchantment enchObj = this.lookupEnchantment(desc.sectionKey());
        int maxLevel = enchObj != null ? Math.max(1, enchObj.getMaxLevel()) : 1;
        this.previewLevel = Mth.clamp(this.previewLevel, 1, maxLevel);

        int rx = this.rightPageX;
        int rw = this.rightPageW;
        int y = this.bookY + 10;

        // 1. 顶部附魔标题 + 稀有度徽章 + 「配置」快捷跳转按钮
        Component title = Component.translatable(desc.nameLangKey()).withStyle(ChatFormatting.BOLD);
        int titleCol = !access.isEnabled() ? 0xFFFF758F : (access.isTreasureEnchantment() ? 0xFFFFDF73 : 0xFFAEEBFF);
        g.drawString(this.font, title, rx, y, titleCol, true);

        // 右上角快捷配置按钮
        int cfgW = 36;
        int cfgX = rx + rw - cfgW;
        boolean cfgHov = isInside(mouseX, mouseY, cfgX, y - 2, cfgW, 13);
        GrimoireRenderPipeline.drawArcanePanel(g, cfgX, y - 2, cfgW, 13, 2.0F,
                cfgHov ? 0xEE2B447A : 0xCC162344, 0xCC0D152C, cfgHov ? 0xFFE8C056 : 0x886480B8, false);
        g.drawCenteredString(this.font, Component.translatable("lizi_enchantments.grimoire.btn.config"),
                cfgX + cfgW / 2, y, cfgHov ? 0xFFFFE599 : 0xFFBCD0F2);
        this.configShortcutZone = new ClickZone(cfgX, y - 2, cfgW, 13, () -> {
            this.playClickSound(1.15F);
            ConfigScreenHelper.openSectionScreen(this, LiziEnchantmentsConfig.SPEC, desc.sectionKey(),
                    Component.translatable(desc.nameLangKey()));
        });

        // 副标状态徽章（宝藏 / 普通 / 已禁用）
        y += 13;
        Component badgeText = !access.isEnabled()
                ? Component.translatable("lizi_enchantments.grimoire.badge.disabled")
                : (access.isTreasureEnchantment()
                ? Component.translatable("lizi_enchantments.grimoire.badge.treasure")
                : Component.translatable("lizi_enchantments.grimoire.badge.standard"));
        int badgeCol = !access.isEnabled() ? 0xFFFF6B7A : (access.isTreasureEnchantment() ? 0xFFE8C056 : 0xFF6CE5B1);
        g.drawString(this.font, badgeText, rx, y, badgeCol, false);

        // 2. 微型实时演武预览窗
        y += 12;
        int stageH = 58;
        List<ItemStack> icons = this.resolveSupportedIcons(desc.sectionKey(), enchObj);
        GrimoireMiniDemoRenderer.renderDemoStage(g, desc.sectionKey(), rx, y, rw, stageH, timeSec, this.previewLevel, icons);

        // 3. 实时获取途径状态徽章（直接读取 DynamicTagPack 同源配置）
        y += stageH + 6;
        int pillGap = 4;
        int pillW = (rw - pillGap * 2) / 3;
        drawAccessPill(g, rx, y, pillW, Component.translatable("lizi_enchantments.grimoire.source.table"),
                access.canUseEnchantingTable());
        drawAccessPill(g, rx + pillW + pillGap, y, pillW, Component.translatable("lizi_enchantments.grimoire.source.villager"),
                access.canUseVillagerTrade());
        drawAccessPill(g, rx + (pillW + pillGap) * 2, y, pillW, Component.translatable("lizi_enchantments.grimoire.source.loot"),
                access.canUseLootAndFishing() || access.isFishingOnlyFallback());

        // 4. 动态等级推演条（Lv.I ~ Max）+ 实时配置数值
        y += 18;
        g.drawString(this.font, Component.translatable("lizi_enchantments.grimoire.level_preview"), rx, y + 2, 0xFF9FB4DC, false);
        int lvBtnX = rx + this.font.width(Component.translatable("lizi_enchantments.grimoire.level_preview")) + 6;
        for (int lv = 1; lv <= maxLevel; lv++) {
            String roman = lv <= ROMAN.length ? ROMAN[lv - 1] : String.valueOf(lv);
            int bw = Math.max(15, this.font.width(roman) + 8);
            boolean active = (lv == this.previewLevel);
            boolean hov = isInside(mouseX, mouseY, lvBtnX, y, bw, 12);
            GrimoireRenderPipeline.drawArcanePanel(g, lvBtnX, y, bw, 12, 2.0F,
                    active ? 0xEE2B5580 : 0xCC111933, 0xCC0B1124,
                    active ? 0xFF70F3FF : (hov ? 0xCCE8C056 : 0x665672A8), false);
            g.drawCenteredString(this.font, roman, lvBtnX + bw / 2, y + 2, active ? 0xFFFFFFFF : 0xFFAABCE0);
            final int targetLv = lv;
            this.levelZones.add(new ClickZone(lvBtnX, y, bw, 12, () -> {
                this.previewLevel = targetLv;
                this.playClickSound(1.0F + targetLv * 0.08F);
            }));
            lvBtnX += bw + 3;
        }

        // 实时推演参数行
        y += 15;
        List<Component> stats = GrimoireMiniDemoRenderer.buildDynamicStats(desc.sectionKey(), this.previewLevel);
        if (!stats.isEmpty()) {
            GrimoireRenderPipeline.drawArcanePanel(g, rx, y, rw, 15, 2.0F, 0xBB101A36, 0xBB0C1329, 0x664CC9F0, false);
            StringBuilder joined = new StringBuilder();
            for (int i = 0; i < stats.size(); i++) {
                if (i > 0) {
                    joined.append("  ·  ");
                }
                joined.append(stats.get(i).getString());
            }
            String statLine = this.font.plainSubstrByWidth(joined.toString(), rw - 10);
            g.drawString(this.font, statLine, rx + 5, y + 4, 0xFF9DF6FF, false);
            y += 19;
        } else {
            y += 3;
        }

        // 5. 核心机制精炼说明（自动换行，留出底部互斥胶囊区）
        int bottomReserve = 24;
        int maxDescY = this.bookY + this.bookH - bottomReserve;
        Component descComp = Component.translatable(desc.nameLangKey() + ".desc");
        List<FormattedCharSequence> wrapped = this.font.split(descComp, rw - 4);
        for (FormattedCharSequence line : wrapped) {
            if (y + 10 > maxDescY) {
                break;
            }
            g.drawString(this.font, line, rx + 1, y, 0xFFD9E4FA, false);
            y += 10;
        }

        // 6. 底部互斥附魔可点击跳转胶囊（动态读取注册表 exclusiveSet）
        int conflictY = this.bookY + this.bookH - 21;
        List<ConflictEntry> conflicts = this.resolveExclusiveEnchantments(desc.sectionKey(), enchObj);
        if (!conflicts.isEmpty()) {
            Component prefix = Component.translatable("lizi_enchantments.grimoire.exclusive_prefix");
            g.drawString(this.font, prefix, rx, conflictY + 2, 0xFFFF8FA3, false);
            int cx = rx + this.font.width(prefix) + 4;
            for (ConflictEntry entry : conflicts) {
                int cw = this.font.width(entry.label) + 8;
                if (cx + cw > rx + rw) {
                    break;
                }
                boolean hov = entry.internalSectionKey != null && isInside(mouseX, mouseY, cx, conflictY, cw, 12);
                GrimoireRenderPipeline.drawArcanePanel(g, cx, conflictY, cw, 12, 2.0F,
                        hov ? 0xEE5C2438 : 0xCC331424, 0xCC1E0C17,
                        hov ? 0xFFFF99AC : 0x99CC5870, false);
                g.drawCenteredString(this.font, entry.label, cx + cw / 2, conflictY + 2,
                        entry.internalSectionKey != null ? 0xFFFFCAD4 : 0xFFD6A0AC);
                if (entry.internalSectionKey != null) {
                    final String jumpKey = entry.internalSectionKey;
                    this.conflictZones.add(new ClickZone(cx, conflictY, cw, 12, () -> this.jumpToSection(jumpKey)));
                }
                cx += cw + 3;
            }
        }
    }

    /**
     * 独立专题页：【万象投射·弹药图鉴】（自动感知 Mekanism 联动状态）。
     */
    private void renderPayloadAtlasRightPage(GuiGraphics g, int mouseX, int mouseY, float timeSec) {
        this.levelZones.clear();
        this.conflictZones.clear();
        this.configShortcutZone = null;

        int rx = this.rightPageX;
        int rw = this.rightPageW;
        int y = this.bookY + 10;

        g.drawString(this.font, Component.translatable("lizi_enchantments.grimoire.atlas.title").withStyle(ChatFormatting.BOLD),
                rx, y, 0xFF9DF6FF, true);
        y += 14;

        // 迷你反物质/万象演武窗
        int stageH = 52;
        GrimoireMiniDemoRenderer.renderDemoStage(g, "_payload_showcase", rx, y, rw, stageH, timeSec, 1,
                GrimoireMiniDemoRenderer.fallbackIcons("_payload_showcase"));
        y += stageH + 7;

        boolean mekLoaded = MekanismCompat.isMekanismLoaded();
        boolean mekEnabled = mekLoaded && LiziCompatConfig.isMekanismCompatEnabled();

        String[][] cards = {
                {"lizi_enchantments.grimoire.atlas.card.mobs.title", "lizi_enchantments.grimoire.atlas.card.mobs.desc", "0x6CE5B1"},
                {"lizi_enchantments.grimoire.atlas.card.blocks.title", "lizi_enchantments.grimoire.atlas.card.blocks.desc", "0xF4C562"},
                {"lizi_enchantments.grimoire.atlas.card.endgame.title", "lizi_enchantments.grimoire.atlas.card.endgame.desc", "0xC77DFF"},
                {"lizi_enchantments.grimoire.atlas.card.interact.title", "lizi_enchantments.grimoire.atlas.card.interact.desc", "0x70F3FF"},
                {
                        mekLoaded ? "lizi_enchantments.grimoire.atlas.card.mek.title_active" : "lizi_enchantments.grimoire.atlas.card.mek.title_optional",
                        "lizi_enchantments.grimoire.atlas.card.mek.desc",
                        mekEnabled ? "0x72EFDD" : "0x8C9BB8"
                }
        };

        int cardH = 30;
        for (String[] card : cards) {
            if (y + cardH > this.bookY + this.bookH - 6) {
                break;
            }
            int accent = Integer.decode(card[2]);
            GrimoireRenderPipeline.drawArcanePanel(g, rx, y, rw, cardH - 3, 2.5F,
                    0xCC111936, 0xCC0B1124, GrimoireRenderPipeline.withAlpha(accent, 0.55F), false);
            g.drawString(this.font, Component.translatable(card[0]), rx + 5, y + 3, 0xFF000000 | accent, false);
            String descStr = this.font.plainSubstrByWidth(Component.translatable(card[1]).getString(), rw - 10);
            g.drawString(this.font, descStr, rx + 5, y + 14, 0xFFCAD8F2, false);
            y += cardH;
        }
    }

    private void drawAccessPill(GuiGraphics g, int x, int y, int w, Component label, boolean active) {
        int topC = active ? 0xDD153F4B : 0xBB151824;
        int botC = active ? 0xDD0E2B36 : 0xBB0F111A;
        int bdr = active ? 0xCC5CE1E6 : 0x554E5870;
        GrimoireRenderPipeline.drawArcanePanel(g, x, y, w, 13, 2.0F, topC, botC, bdr, false);
        String prefix = active ? "✓ " : "✕ ";
        String text = this.font.plainSubstrByWidth(prefix + label.getString(), w - 6);
        g.drawCenteredString(this.font, text, x + w / 2, y + 3, active ? 0xFF9DF6FF : 0xFF717D96);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return super.mouseClicked(mouseX, mouseY, button);
        }
        int mx = (int) mouseX;
        int my = (int) mouseY;

        for (ClickZone zone : this.tabZones) {
            if (zone.contains(mx, my)) {
                zone.action.run();
                return true;
            }
        }
        if (this.mainHandBtnZone != null && this.mainHandBtnZone.contains(mx, my)) {
            this.mainHandBtnZone.action.run();
            return true;
        }
        if (this.configShortcutZone != null && this.configShortcutZone.contains(mx, my)) {
            this.configShortcutZone.action.run();
            return true;
        }
        for (ClickZone zone : this.levelZones) {
            if (zone.contains(mx, my)) {
                zone.action.run();
                return true;
            }
        }
        for (ClickZone zone : this.conflictZones) {
            if (zone.contains(mx, my)) {
                zone.action.run();
                return true;
            }
        }

        // 点击左页附魔目录条目
        if (mx >= this.leftPageX && mx <= this.leftPageX + this.leftPageW && my >= this.listTopY && my <= this.listBottomY) {
            int rowH = 19;
            int idx = (int) ((my - this.listTopY + this.scrollOffset) / rowH);
            if (idx >= 0 && idx < this.filteredList.size()) {
                EnchantmentConfigDescriptor clicked = this.filteredList.get(idx);
                this.payloadAtlasMode = false;
                if (clicked != this.selectedDescriptor) {
                    this.selectedDescriptor = clicked;
                    this.previewLevel = 1;
                    this.pageFade = 0.0F;
                }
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
            this.targetScroll -= (float) (scrollY * 22.0D);
            this.clampScroll();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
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

    private void jumpToSection(String sectionKey) {
        for (EnchantmentConfigDescriptor desc : LiziEnchantmentsConfig.getAllEnchantmentDescriptors()) {
            if (desc.sectionKey().equals(sectionKey)) {
                this.payloadAtlasMode = false;
                this.selectedCategory = EnchantmentCategory.ALL;
                this.mainHandFilter = false;
                this.searchQuery = "";
                if (this.searchBox != null) {
                    this.searchBox.setValue("");
                }
                this.rebuildFilteredList();
                this.selectedDescriptor = desc;
                this.previewLevel = 1;
                this.pageFade = 0.0F;
                this.playClickSound(1.2F);
                return;
            }
        }
    }

    private float getMaxScroll() {
        int contentH = this.filteredList.size() * 19;
        int viewH = Math.max(1, this.listBottomY - this.listTopY);
        return Math.max(0.0F, contentH - viewH);
    }

    private void clampScroll() {
        this.targetScroll = Mth.clamp(this.targetScroll, 0.0F, this.getMaxScroll());
    }

    private Enchantment lookupEnchantment(String sectionKey) {
        if (this.minecraft == null || this.minecraft.level == null) {
            return null;
        }
        RegistryAccess access = this.minecraft.level.registryAccess();
        Optional<Registry<Enchantment>> reg = access.registry(Registries.ENCHANTMENT);
        if (reg.isEmpty()) {
            return null;
        }
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(LiziEnchantments.MOD_ID, sectionKey);
        return reg.get().get(id);
    }

    private boolean canApplyToItem(String sectionKey, ItemStack stack) {
        Enchantment ench = this.lookupEnchantment(sectionKey);
        return ench == null || ench.isSupportedItem(stack);
    }

    private List<ItemStack> resolveSupportedIcons(String sectionKey, Enchantment ench) {
        if (ench != null) {
            HolderSet<Item> supported = ench.definition().supportedItems();
            List<ItemStack> result = new ArrayList<>();
            for (Holder<Item> holder : supported) {
                result.add(new ItemStack(holder.value()));
                if (result.size() >= 8) {
                    break;
                }
            }
            if (!result.isEmpty()) {
                return result;
            }
        }
        return GrimoireMiniDemoRenderer.fallbackIcons(sectionKey);
    }

    private List<ConflictEntry> resolveExclusiveEnchantments(String sectionKey, Enchantment ench) {
        List<ConflictEntry> list = new ArrayList<>();
        if (ench == null) {
            return list;
        }
        Set<ResourceLocation> seen = new LinkedHashSet<>();
        for (Holder<Enchantment> holder : ench.exclusiveSet()) {
            Optional<ResourceKey<Enchantment>> keyOpt = holder.unwrapKey();
            if (keyOpt.isEmpty()) {
                continue;
            }
            ResourceLocation id = keyOpt.get().location();
            if (id.getNamespace().equals(LiziEnchantments.MOD_ID) && id.getPath().equals(sectionKey)) {
                continue;
            }
            if (!seen.add(id)) {
                continue;
            }
            String label = holder.value().description().getString();
            String jumpKey = id.getNamespace().equals(LiziEnchantments.MOD_ID) ? id.getPath() : null;
            list.add(new ConflictEntry(label, jumpKey));
        }
        return list;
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

    private record ConflictEntry(String label, String internalSectionKey) {
    }
}
