package com.lizi.enchantments.client.gui;

import com.lizi.enchantments.config.LiziCompatConfig;
import com.lizi.enchantments.config.LiziCompatConfig.CompatModuleDescriptor;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.fml.ModList;

/**
 * 【联动设置】第三方模组联动总览界面：
 * 动态遍历 {@link LiziCompatConfig#getCompatModules()} 注册表自动生成条目，
 * 显示每个联动模组的实时安装状态（[已安装]/[未安装]）、快捷总开关与独立细化子配置页入口。
 */
@OnlyIn(Dist.CLIENT)
public final class CompatSettingsScreen extends Screen {
    private final Screen parent;
    @Nullable
    private Component statusFeedback;

    public CompatSettingsScreen(Screen parent) {
        super(Component.translatable("lizi_enchantments.configuration.compat_settings.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int contentWidth = Math.min(440, this.width - 24);
        int left = (this.width - contentWidth) / 2;
        int gap = 6;
        int btn3W = (contentWidth - gap * 2) / 3;
        int topRowY = 30;

        this.addRenderableWidget(Button.builder(
                        Component.translatable("lizi_enchantments.configuration.compat.enable_all"),
                        btn -> {
                            LiziCompatConfig.setAllModulesEnabled(true);
                            this.statusFeedback = Component.translatable("lizi_enchantments.configuration.feedback.compat_enabled_all");
                            this.rebuildWidgets();
                        })
                .bounds(left, topRowY, btn3W, 20)
                .build());

        this.addRenderableWidget(Button.builder(
                        Component.translatable("lizi_enchantments.configuration.compat.disable_all"),
                        btn -> {
                            LiziCompatConfig.setAllModulesEnabled(false);
                            this.statusFeedback = Component.translatable("lizi_enchantments.configuration.feedback.compat_disabled_all");
                            this.rebuildWidgets();
                        })
                .bounds(left + btn3W + gap, topRowY, btn3W, 20)
                .build());

        this.addRenderableWidget(Button.builder(
                        Component.translatable("lizi_enchantments.configuration.compat.reset_all")
                                .withStyle(ChatFormatting.RED),
                        btn -> this.minecraft.setScreen(new ConfirmScreen(
                                confirmed -> {
                                    if (confirmed) {
                                        LiziCompatConfig.resetAllToDefaults();
                                        this.statusFeedback = Component.translatable("lizi_enchantments.configuration.feedback.reset_compat");
                                    }
                                    this.minecraft.setScreen(this);
                                },
                                Component.translatable("lizi_enchantments.configuration.confirm.reset_compat.title"),
                                Component.translatable("lizi_enchantments.configuration.confirm.reset_compat.message")
                        )))
                .bounds(left + (btn3W + gap) * 2, topRowY, contentWidth - (btn3W + gap) * 2, 20)
                .build());

        int listTop = 58;
        int listBottom = this.height - 44;
        int listHeight = Math.max(60, listBottom - listTop);
        CompatListWidget listWidget = new CompatListWidget(this.minecraft, this.width, listHeight, listTop, 36, contentWidth);
        for (CompatModuleDescriptor module : LiziCompatConfig.getCompatModules()) {
            listWidget.addCompatEntry(new CompatRowEntry(module));
        }
        this.addRenderableWidget(listWidget);

        this.addRenderableWidget(Button.builder(CommonComponents.GUI_BACK, btn -> this.onClose())
                .bounds(this.width / 2 - 100, this.height - 26, 200, 20)
                .build());
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        int centerX = this.width / 2;
        guiGraphics.drawCenteredString(this.font, this.title, centerX, 11, 0xFFFFFF);

        Component footer = this.statusFeedback != null
                ? this.statusFeedback
                : Component.translatable("lizi_enchantments.configuration.compat.footer_hint");
        int footerColor = this.statusFeedback != null ? 0x80FF99 : 0xAAAAAA;
        guiGraphics.drawCenteredString(this.font, footer, centerX, this.height - 39, footerColor);
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }

    private final class CompatListWidget extends ContainerObjectSelectionList<CompatRowEntry> {
        private final int rowWidth;

        CompatListWidget(Minecraft minecraft, int width, int height, int y, int itemHeight, int rowWidth) {
            super(minecraft, width, height, y, itemHeight);
            this.rowWidth = rowWidth;
        }

        void addCompatEntry(CompatRowEntry entry) {
            this.addEntry(entry);
        }

        @Override
        public int getRowWidth() {
            return this.rowWidth;
        }
    }

    private final class CompatRowEntry extends ContainerObjectSelectionList.Entry<CompatRowEntry> {
        private final CompatModuleDescriptor module;
        private final boolean installed;
        private final Button toggleButton;
        private final Button editButton;

        CompatRowEntry(CompatModuleDescriptor module) {
            this.module = module;
            this.installed = ModList.get().isLoaded(module.modId());

            this.toggleButton = Button.builder(buildToggleLabel(module.isEnabled()), btn -> {
                        boolean next = !module.isEnabled();
                        module.enabledValue().set(next);
                        LiziCompatConfig.SPEC.save();
                        btn.setMessage(buildToggleLabel(next));
                        CompatSettingsScreen.this.statusFeedback = Component.translatable(
                                next ? "lizi_enchantments.configuration.feedback.single_enabled"
                                        : "lizi_enchantments.configuration.feedback.single_disabled",
                                Component.translatable(module.displayNameKey()));
                    })
                    .bounds(0, 0, 56, 20)
                    .tooltip(Tooltip.create(Component.translatable("lizi_enchantments.configuration.compat.toggle.tooltip")))
                    .build();

            this.editButton = Button.builder(
                            Component.translatable("lizi_enchantments.configuration.row.configure"),
                            btn -> ConfigScreenHelper.openSectionScreen(
                                    CompatSettingsScreen.this,
                                    LiziCompatConfig.SPEC,
                                    module.sectionKey(),
                                    Component.translatable(module.displayNameKey())
                            ))
                    .bounds(0, 0, 74, 20)
                    .tooltip(Tooltip.create(Component.translatable(module.descriptionKey())))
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
            Component titleComp = Component.translatable(this.module.displayNameKey())
                    .withStyle(this.installed ? ChatFormatting.WHITE : ChatFormatting.GRAY);
            Component installBadge = Component.translatable(this.installed
                            ? "lizi_enchantments.configuration.compat.installed"
                            : "lizi_enchantments.configuration.compat.not_installed")
                    .withStyle(this.installed ? ChatFormatting.GREEN : ChatFormatting.DARK_GRAY);

            guiGraphics.drawString(CompatSettingsScreen.this.font, titleComp, left + 4, top + 4, 0xFFFFFF);
            int badgeX = left + 4 + CompatSettingsScreen.this.font.width(titleComp) + 6;
            guiGraphics.drawString(CompatSettingsScreen.this.font, installBadge, badgeX, top + 4, 0xFFFFFF);

            int rightButtonsWidth = 56 + 4 + 74;
            int maxDescWidth = Math.max(80, width - rightButtonsWidth - 12);
            String descText = Component.translatable(this.module.descriptionKey()).getString();
            String clipped = CompatSettingsScreen.this.font.plainSubstrByWidth(descText, maxDescWidth);
            guiGraphics.drawString(CompatSettingsScreen.this.font, clipped, left + 4, top + 18, 0x999999);

            this.toggleButton.setPosition(left + width - rightButtonsWidth, top + 6);
            this.editButton.setPosition(left + width - 74, top + 6);
            this.toggleButton.render(guiGraphics, mouseX, mouseY, partialTick);
            this.editButton.render(guiGraphics, mouseX, mouseY, partialTick);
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
