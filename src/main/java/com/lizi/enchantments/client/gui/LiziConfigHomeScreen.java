package com.lizi.enchantments.client.gui;

import com.lizi.enchantments.config.LiziClientConfig;
import com.lizi.enchantments.config.LiziCompatConfig;
import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.fml.ModList;

/**
 * 栗子的附魔配置中心主入口界面：
 * 顶层清晰拆分为【模组设置】与【联动设置】两大板块，并附带快捷全局设置与一键重置默认。
 */
@OnlyIn(Dist.CLIENT)
public final class LiziConfigHomeScreen extends Screen {
    private final Screen parent;

    public LiziConfigHomeScreen(Screen parent) {
        super(Component.translatable("lizi_enchantments.configuration.hub.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int centerX = this.width / 2;
        int cardWidth = Math.min(280, this.width - 40);
        int cardX = centerX - cardWidth / 2;
        int topY = Math.max(58, this.height / 2 - 74);

        // 统计实时附魔启用与宝藏数量
        int totalEnchants = LiziEnchantmentsConfig.getAllEnchantmentDescriptors().size();
        int enabledEnchants = 0;
        int treasureEnchants = 0;
        for (LiziEnchantmentsConfig.EnchantmentConfigDescriptor desc : LiziEnchantmentsConfig.getAllEnchantmentDescriptors()) {
            if (desc.access().isEnabled()) {
                enabledEnchants++;
            }
            if (desc.access().isTreasureEnchantment()) {
                treasureEnchants++;
            }
        }

        // 统计已安装联动模组数量
        int totalCompats = LiziCompatConfig.getCompatModules().size();
        int installedCompats = 0;
        for (LiziCompatConfig.CompatModuleDescriptor module : LiziCompatConfig.getCompatModules()) {
            if (ModList.get().isLoaded(module.modId())) {
                installedCompats++;
            }
        }

        // 1. 【模组设置】主入口按钮
        Button modSettingsBtn = Button.builder(
                        Component.translatable("lizi_enchantments.configuration.hub.mod_settings")
                                .withStyle(ChatFormatting.BOLD),
                        btn -> this.minecraft.setScreen(new ModSettingsScreen(this))
                )
                .bounds(cardX, topY, cardWidth, 26)
                .tooltip(Tooltip.create(Component.translatable(
                        "lizi_enchantments.configuration.hub.mod_settings.tooltip",
                        enabledEnchants, totalEnchants, treasureEnchants)))
                .build();
        this.addRenderableWidget(modSettingsBtn);

        // 2. 【联动设置】主入口按钮
        Button compatSettingsBtn = Button.builder(
                        Component.translatable("lizi_enchantments.configuration.hub.compat_settings")
                                .withStyle(ChatFormatting.BOLD),
                        btn -> this.minecraft.setScreen(new CompatSettingsScreen(this))
                )
                .bounds(cardX, topY + 46, cardWidth, 26)
                .tooltip(Tooltip.create(Component.translatable(
                        "lizi_enchantments.configuration.hub.compat_settings.tooltip",
                        installedCompats, totalCompats)))
                .build();
        this.addRenderableWidget(compatSettingsBtn);

        // 3. 快捷辅助行：通用全局设置 + 客户端视觉设置 + 重置全部默认
        int gap = 6;
        int thirdWidth = (cardWidth - gap * 2) / 3;
        Button generalBtn = Button.builder(
                        Component.translatable("lizi_enchantments.configuration.hub.general_shortcut"),
                        btn -> ConfigScreenHelper.openSectionScreen(
                                this,
                                LiziEnchantmentsConfig.SPEC,
                                "general",
                                Component.translatable("lizi_enchantments.configuration.general")
                        )
                )
                .bounds(cardX, topY + 96, thirdWidth, 20)
                .tooltip(Tooltip.create(Component.translatable("lizi_enchantments.configuration.general.tooltip")))
                .build();
        this.addRenderableWidget(generalBtn);

        Button clientVisualBtn = Button.builder(
                        Component.translatable("lizi_enchantments.configuration.hub.client_visuals"),
                        btn -> ConfigScreenHelper.openSectionScreen(
                                this,
                                LiziClientConfig.SPEC,
                                "visual_effects",
                                Component.translatable("lizi_enchantments.configuration.visual_effects")
                        )
                )
                .bounds(cardX + thirdWidth + gap, topY + 96, thirdWidth, 20)
                .tooltip(Tooltip.create(Component.translatable("lizi_enchantments.configuration.visual_effects.tooltip")))
                .build();
        this.addRenderableWidget(clientVisualBtn);

        Button resetAllBtn = Button.builder(
                        Component.translatable("lizi_enchantments.configuration.hub.reset_all")
                                .withStyle(ChatFormatting.RED),
                        btn -> this.minecraft.setScreen(new ConfirmScreen(
                                confirmed -> {
                                    if (confirmed) {
                                        LiziEnchantmentsConfig.resetAllToDefaults();
                                        LiziCompatConfig.resetAllToDefaults();
                                        LiziClientConfig.resetAllToDefaults();
                                    }
                                    this.minecraft.setScreen(this);
                                },
                                Component.translatable("lizi_enchantments.configuration.confirm.reset_all.title"),
                                Component.translatable("lizi_enchantments.configuration.confirm.reset_all.message")
                        ))
                )
                .bounds(cardX + (thirdWidth + gap) * 2, topY + 96, cardWidth - (thirdWidth + gap) * 2, 20)
                .tooltip(Tooltip.create(Component.translatable("lizi_enchantments.configuration.hub.reset_all.tooltip")))
                .build();
        this.addRenderableWidget(resetAllBtn);

        // 4. 底部完成按钮
        this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, btn -> this.onClose())
                .bounds(centerX - 100, this.height - 28, 200, 20)
                .build());
    }

    @Override
    public void render(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
        super.render(guiGraphics, mouseX, mouseY, partialTick);
        int centerX = this.width / 2;
        int topY = Math.max(58, this.height / 2 - 74);

        guiGraphics.drawCenteredString(this.font, this.title, centerX, 18, 0xFFFFFF);
        guiGraphics.drawCenteredString(this.font,
                Component.translatable("lizi_enchantments.configuration.hub.subtitle"),
                centerX, 34, 0xAAAAAA);

        // 在两大入口下方渲染实时摘要小字
        int totalEnchants = LiziEnchantmentsConfig.getAllEnchantmentDescriptors().size();
        int enabledEnchants = 0;
        for (LiziEnchantmentsConfig.EnchantmentConfigDescriptor desc : LiziEnchantmentsConfig.getAllEnchantmentDescriptors()) {
            if (desc.access().isEnabled()) {
                enabledEnchants++;
            }
        }
        guiGraphics.drawCenteredString(this.font,
                Component.translatable("lizi_enchantments.configuration.hub.mod_summary", enabledEnchants, totalEnchants),
                centerX, topY + 30, 0x80E0A0);

        int totalCompats = LiziCompatConfig.getCompatModules().size();
        int installedCompats = 0;
        for (LiziCompatConfig.CompatModuleDescriptor module : LiziCompatConfig.getCompatModules()) {
            if (ModList.get().isLoaded(module.modId())) {
                installedCompats++;
            }
        }
        guiGraphics.drawCenteredString(this.font,
                Component.translatable("lizi_enchantments.configuration.hub.compat_summary", installedCompats, totalCompats),
                centerX, topY + 76, 0x80C8FF);

        // 底部 /reload 热刷新提示
        guiGraphics.drawCenteredString(this.font,
                Component.translatable("lizi_enchantments.configuration.reload_hint"),
                centerX, this.height - 44, 0xFFCC66);
    }

    @Override
    public void onClose() {
        this.minecraft.setScreen(this.parent);
    }
}
