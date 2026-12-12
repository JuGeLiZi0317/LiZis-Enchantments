package com.lizi.enchantments.client.gui;

import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.config.LiziEnchantmentsConfig.AcquisitionPreset;
import com.lizi.enchantments.config.LiziEnchantmentsConfig.EnchantmentCategory;
import com.lizi.enchantments.config.LiziEnchantmentsConfig.EnchantmentConfigDescriptor;
import java.util.List;
import java.util.Locale;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * 【模组设置】全局附魔管理界面：
 * - 顶部快捷操作栏：全开/全关、三套获取途径预设、Boss 生效全局开关、防地形破坏模式、通用全局设置与恢复默认。
 * - 中部 6 分类标签筛选 + 实时关键词搜索框。
 * - 可滚动附魔清单：行内即时启用切换 + 直达 NeoForge 原生细化子配置页。
 */
@OnlyIn(Dist.CLIENT)
public final class ModSettingsScreen extends Screen {
    private final Screen parent;
    private EnchantmentCategory selectedCategory = EnchantmentCategory.ALL;
    private String searchQuery = "";
    @Nullable
    private Component statusFeedback;

    private EditBox searchBox;
    private EnchantmentListWidget listWidget;

    public ModSettingsScreen(Screen parent) {
        super(Component.translatable("lizi_enchantments.configuration.mod_settings.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int contentWidth = Math.min(440, this.width - 24);
        int left = (this.width - contentWidth) / 2;

        // ===== 第 1 行快捷操作：全开 / 全关 / 通用全局 / 恢复本体默认 =====
        int row1Y = 28;
        int gap = 4;
        int btn4W = (contentWidth - gap * 3) / 4;

        this.addRenderableWidget(Button.builder(
                        Component.translatable("lizi_enchantments.configuration.quick.enable_all"),
                        btn -> {
                            LiziEnchantmentsConfig.setAllEnchantmentsEnabled(true);
                            this.statusFeedback = Component.translatable("lizi_enchantments.configuration.feedback.enabled_all");
                            this.rebuildWidgets();
                        })
                .bounds(left, row1Y, btn4W, 18)
                .tooltip(Tooltip.create(Component.translatable("lizi_enchantments.configuration.quick.enable_all.tooltip")))
                .build());

        this.addRenderableWidget(Button.builder(
                        Component.translatable("lizi_enchantments.configuration.quick.disable_all"),
                        btn -> {
                            LiziEnchantmentsConfig.setAllEnchantmentsEnabled(false);
                            this.statusFeedback = Component.translatable("lizi_enchantments.configuration.feedback.disabled_all");
                            this.rebuildWidgets();
                        })
                .bounds(left + (btn4W + gap), row1Y, btn4W, 18)
                .tooltip(Tooltip.create(Component.translatable("lizi_enchantments.configuration.quick.disable_all.tooltip")))
                .build());

        this.addRenderableWidget(Button.builder(
                        Component.translatable("lizi_enchantments.configuration.hub.general_shortcut"),
                        btn -> ConfigScreenHelper.openSectionScreen(
                                this,
                                LiziEnchantmentsConfig.SPEC,
                                "general",
                                Component.translatable("lizi_enchantments.configuration.general")
                        ))
                .bounds(left + (btn4W + gap) * 2, row1Y, btn4W, 18)
                .tooltip(Tooltip.create(Component.translatable("lizi_enchantments.configuration.general.tooltip")))
                .build());

        this.addRenderableWidget(Button.builder(
                        Component.translatable("lizi_enchantments.configuration.quick.reset_mod")
                                .withStyle(ChatFormatting.RED),
                        btn -> this.minecraft.setScreen(new ConfirmScreen(
                                confirmed -> {
                                    if (confirmed) {
                                        LiziEnchantmentsConfig.resetAllToDefaults();
                                        this.statusFeedback = Component.translatable("lizi_enchantments.configuration.feedback.reset_mod");
                                    }
                                    this.minecraft.setScreen(this);
                                },
                                Component.translatable("lizi_enchantments.configuration.confirm.reset_mod.title"),
                                Component.translatable("lizi_enchantments.configuration.confirm.reset_mod.message")
                        )))
                .bounds(left + (btn4W + gap) * 3, row1Y, contentWidth - (btn4W + gap) * 3, 18)
                .tooltip(Tooltip.create(Component.translatable("lizi_enchantments.configuration.quick.reset_mod.tooltip")))
                .build());

        // ===== 第 2 行快捷操作：三套获取途径预设 + 全局 Boss 开关 + 防地形破坏开关 =====
        int row2Y = 50;
        int btn5W = (contentWidth - gap * 4) / 5;

        this.addRenderableWidget(Button.builder(
                        Component.translatable("lizi_enchantments.configuration.quick.preset_default"),
                        btn -> {
                            LiziEnchantmentsConfig.applyAcquisitionPreset(AcquisitionPreset.RECOMMENDED_TREASURE);
                            this.statusFeedback = Component.translatable("lizi_enchantments.configuration.feedback.preset_default");
                            this.rebuildWidgets();
                        })
                .bounds(left, row2Y, btn5W, 18)
                .tooltip(Tooltip.create(Component.translatable("lizi_enchantments.configuration.quick.preset_default.tooltip")))
                .build());

        this.addRenderableWidget(Button.builder(
                        Component.translatable("lizi_enchantments.configuration.quick.preset_table"),
                        btn -> {
                            LiziEnchantmentsConfig.applyAcquisitionPreset(AcquisitionPreset.ALL_ENCHANTING_TABLE);
                            this.statusFeedback = Component.translatable("lizi_enchantments.configuration.feedback.preset_table");
                            this.rebuildWidgets();
                        })
                .bounds(left + (btn5W + gap), row2Y, btn5W, 18)
                .tooltip(Tooltip.create(Component.translatable("lizi_enchantments.configuration.quick.preset_table.tooltip")))
                .build());

        this.addRenderableWidget(Button.builder(
                        Component.translatable("lizi_enchantments.configuration.quick.preset_explore"),
                        btn -> {
                            LiziEnchantmentsConfig.applyAcquisitionPreset(AcquisitionPreset.EXPLORATION_ONLY);
                            this.statusFeedback = Component.translatable("lizi_enchantments.configuration.feedback.preset_explore");
                            this.rebuildWidgets();
                        })
                .bounds(left + (btn5W + gap) * 2, row2Y, btn5W, 18)
                .tooltip(Tooltip.create(Component.translatable("lizi_enchantments.configuration.quick.preset_explore.tooltip")))
                .build());

        boolean bossAllowed = LiziEnchantmentsConfig.isAnyAllowBossesEnabled();
        this.addRenderableWidget(Button.builder(
                        Component.translatable(bossAllowed
                                        ? "lizi_enchantments.configuration.quick.boss_on"
                                        : "lizi_enchantments.configuration.quick.boss_off")
                                .withStyle(bossAllowed ? ChatFormatting.GOLD : ChatFormatting.GRAY),
                        btn -> {
                            boolean next = !LiziEnchantmentsConfig.isAnyAllowBossesEnabled();
                            LiziEnchantmentsConfig.setAllAllowBosses(next);
                            this.statusFeedback = Component.translatable(next
                                    ? "lizi_enchantments.configuration.feedback.boss_on"
                                    : "lizi_enchantments.configuration.feedback.boss_off");
                            this.rebuildWidgets();
                        })
                .bounds(left + (btn5W + gap) * 3, row2Y, btn5W, 18)
                .tooltip(Tooltip.create(Component.translatable("lizi_enchantments.configuration.quick.boss.tooltip")))
                .build());

        boolean terrainSafe = LiziEnchantmentsConfig.isTerrainSafeModeActive();
        this.addRenderableWidget(Button.builder(
                        Component.translatable(terrainSafe
                                        ? "lizi_enchantments.configuration.quick.terrain_safe_on"
                                        : "lizi_enchantments.configuration.quick.terrain_safe_off")
                                .withStyle(terrainSafe ? ChatFormatting.GREEN : ChatFormatting.GRAY),
                        btn -> {
                            boolean next = !LiziEnchantmentsConfig.isTerrainSafeModeActive();
                            LiziEnchantmentsConfig.setTerrainSafeMode(next);
                            this.statusFeedback = Component.translatable(next
                                    ? "lizi_enchantments.configuration.feedback.terrain_safe_on"
                                    : "lizi_enchantments.configuration.feedback.terrain_safe_off");
                            this.rebuildWidgets();
                        })
                .bounds(left + (btn5W + gap) * 4, row2Y, contentWidth - (btn5W + gap) * 4, 18)
                .tooltip(Tooltip.create(Component.translatable("lizi_enchantments.configuration.quick.terrain_safe.tooltip")))
                .build());

        // ===== 第 3 行：6 个分类筛选标签 + 搜索框 =====
        int row3Y = 73;
        int searchW = Math.min(110, contentWidth / 4);
        int tabsAreaW = contentWidth - searchW - gap;
        EnchantmentCategory[] categories = EnchantmentCategory.values();
        int tabW = (tabsAreaW - gap * (categories.length - 1)) / categories.length;

        for (int i = 0; i < categories.length; i++) {
            EnchantmentCategory cat = categories[i];
            boolean active = cat == this.selectedCategory;
            Component label = Component.translatable(cat.getTranslationKey())
                    .withStyle(active ? ChatFormatting.YELLOW : ChatFormatting.WHITE);
            int x = left + i * (tabW + gap);
            int w = (i == categories.length - 1) ? (tabsAreaW - i * (tabW + gap)) : tabW;
            Button tabBtn = Button.builder(label, btn -> {
                        this.selectedCategory = cat;
                        this.refreshListEntries();
                        this.rebuildWidgets();
                    })
                    .bounds(x, row3Y, w, 18)
                    .build();
            tabBtn.active = !active;
            this.addRenderableWidget(tabBtn);
        }

        this.searchBox = new EditBox(this.font, left + tabsAreaW + gap, row3Y, searchW, 18,
                Component.translatable("lizi_enchantments.configuration.search"));
        this.searchBox.setHint(Component.translatable("lizi_enchantments.configuration.search.hint"));
        this.searchBox.setValue(this.searchQuery);
        this.searchBox.setResponder(text -> {
            this.searchQuery = text;
            this.refreshListEntries();
        });
        this.addRenderableWidget(this.searchBox);

        // ===== 中部可滚动附魔清单 =====
        int listTop = 98;
        int listBottom = this.height - 44;
        int listHeight = Math.max(60, listBottom - listTop);
        this.listWidget = new EnchantmentListWidget(this.minecraft, this.width, listHeight, listTop, 26, contentWidth);
        this.refreshListEntries();
        this.addRenderableWidget(this.listWidget);

        // ===== 底部返回按钮 =====
        this.addRenderableWidget(Button.builder(CommonComponents.GUI_BACK, btn -> this.onClose())
                .bounds(this.width / 2 - 100, this.height - 26, 200, 20)
                .build());
    }

    private void refreshListEntries() {
        if (this.listWidget == null) {
            return;
        }
        String query = this.searchQuery == null ? "" : this.searchQuery.trim().toLowerCase(Locale.ROOT);
        this.listWidget.clearAllEntries();
        for (EnchantmentConfigDescriptor desc : LiziEnchantmentsConfig.getAllEnchantmentDescriptors()) {
            if (this.selectedCategory != EnchantmentCategory.ALL && desc.category() != this.selectedCategory) {
                continue;
            }
            if (!query.isEmpty()) {
                String localizedName = Component.translatable(desc.nameLangKey()).getString().toLowerCase(Locale.ROOT);
                if (!localizedName.contains(query) && !desc.sectionKey().toLowerCase(Locale.ROOT).contains(query)) {
                    continue;
                }
            }
            this.listWidget.addEnchantmentEntry(new EnchantmentRowEntry(desc));
        }
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        int centerX = this.width / 2;
        guiGraphics.drawCenteredString(this.font, this.title, centerX, 10, 0xFFFFFF);

        Component footer = this.statusFeedback != null
                ? this.statusFeedback
                : Component.translatable("lizi_enchantments.configuration.reload_hint");
        int footerColor = this.statusFeedback != null ? 0x80FF99 : 0xFFCC66;
        guiGraphics.drawCenteredString(this.font, footer, centerX, this.height - 39, footerColor);
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }

    private final class EnchantmentListWidget extends ContainerObjectSelectionList<EnchantmentRowEntry> {
        private final int rowWidth;

        EnchantmentListWidget(Minecraft minecraft, int width, int height, int y, int itemHeight, int rowWidth) {
            super(minecraft, width, height, y, itemHeight);
            this.rowWidth = rowWidth;
        }

        void clearAllEntries() {
            this.clearEntries();
            this.setScrollAmount(0.0D);
        }

        void addEnchantmentEntry(EnchantmentRowEntry entry) {
            this.addEntry(entry);
        }

        @Override
        public int getRowWidth() {
            return this.rowWidth;
        }
    }

    private final class EnchantmentRowEntry extends ContainerObjectSelectionList.Entry<EnchantmentRowEntry> {
        private final EnchantmentConfigDescriptor descriptor;
        private final Button toggleButton;
        private final Button editButton;

        EnchantmentRowEntry(EnchantmentConfigDescriptor descriptor) {
            this.descriptor = descriptor;
            this.toggleButton = Button.builder(buildToggleLabel(descriptor.access().isEnabled()), btn -> {
                        boolean next = !descriptor.access().isEnabled();
                        descriptor.access().enabled.set(next);
                        LiziEnchantmentsConfig.SPEC.save();
                        btn.setMessage(buildToggleLabel(next));
                        ModSettingsScreen.this.statusFeedback = Component.translatable(
                                next ? "lizi_enchantments.configuration.feedback.single_enabled"
                                        : "lizi_enchantments.configuration.feedback.single_disabled",
                                Component.translatable(descriptor.nameLangKey()));
                    })
                    .bounds(0, 0, 56, 20)
                    .tooltip(Tooltip.create(Component.translatable("lizi_enchantments.configuration.enabled.tooltip")))
                    .build();

            this.editButton = Button.builder(
                            Component.translatable("lizi_enchantments.configuration.row.configure"),
                            btn -> ConfigScreenHelper.openSectionScreen(
                                    ModSettingsScreen.this,
                                    LiziEnchantmentsConfig.SPEC,
                                    descriptor.sectionKey(),
                                    Component.translatable(descriptor.nameLangKey())
                            ))
                    .bounds(0, 0, 74, 20)
                    .tooltip(Tooltip.create(Component.translatable(descriptor.nameLangKey() + ".desc")))
                    .build();
        }

        private Component buildToggleLabel(boolean enabled) {
            return Component.translatable(enabled
                            ? "lizi_enchantments.configuration.state.on"
                            : "lizi_enchantments.configuration.state.off")
                    .withStyle(enabled ? ChatFormatting.GREEN : ChatFormatting.RED);
        }

        @Override
        public void render(
                GuiGraphics guiGraphics,
                int index,
                int top,
                int left,
                int width,
                int height,
                int mouseX,
                int mouseY,
                boolean hovering,
                float partialTick
        ) {
            boolean enabled = this.descriptor.access().isEnabled();
            Component name = Component.translatable(this.descriptor.nameLangKey())
                    .withStyle(enabled ? ChatFormatting.WHITE : ChatFormatting.DARK_GRAY);
            guiGraphics.drawString(ModSettingsScreen.this.font, name, left + 4, top + 6, 0xFFFFFF);

            // 右侧状态徽标：已禁用 / 仅交易 / 宝藏级 / 附魔台
            Component badge = resolveBadge();
            int rightButtonsWidth = 56 + 4 + 74;
            int badgeX = left + width - rightButtonsWidth - ModSettingsScreen.this.font.width(badge) - 8;
            if (badgeX > left + ModSettingsScreen.this.font.width(name) + 10) {
                guiGraphics.drawString(ModSettingsScreen.this.font, badge, badgeX, top + 6, 0xFFFFFF);
            }

            this.toggleButton.setPosition(left + width - rightButtonsWidth, top + 2);
            this.editButton.setPosition(left + width - 74, top + 2);
            this.toggleButton.render(guiGraphics, mouseX, mouseY, partialTick);
            this.editButton.render(guiGraphics, mouseX, mouseY, partialTick);
        }

        private Component resolveBadge() {
            LiziEnchantmentsConfig.EnchantmentAccessConfig access = this.descriptor.access();
            if (!access.isEnabled()) {
                return Component.translatable("lizi_enchantments.configuration.badge.disabled")
                        .withStyle(ChatFormatting.RED);
            }
            if (!access.canUseEnchantingTable()) {
                if (access.canUseVillagerTrade() && !access.canUseLootAndFishing()) {
                    return Component.translatable("lizi_enchantments.configuration.badge.trade_only")
                            .withStyle(ChatFormatting.YELLOW);
                }
                return Component.translatable("lizi_enchantments.configuration.badge.treasure")
                        .withStyle(ChatFormatting.GOLD);
            }
            return Component.translatable("lizi_enchantments.configuration.badge.table")
                    .withStyle(ChatFormatting.AQUA);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return List.of(this.toggleButton, this.editButton);
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return List.of(this.toggleButton, this.editButton);
        }
    }
}
