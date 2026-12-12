package com.lizi.enchantments.client.gui;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.lizi.enchantments.LiziEnchantments;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * 配置子页导航辅助工具：
 * 直接定位指定 ModConfigSpec 的某个顶级配置段，并无缝打开 NeoForge 原生 {@link ConfigurationScreen.ConfigurationSectionScreen}，
 * 自动享有原版列表编辑器、滑块范围校验、撤销/重置、.tooltip 本地化描述与关闭自动写盘保存。
 */
@OnlyIn(Dist.CLIENT)
public final class ConfigScreenHelper {
    private ConfigScreenHelper() {
    }

    @Nullable
    public static ModConfig findModConfig(ModConfigSpec targetSpec) {
        for (ModConfig.Type type : new ModConfig.Type[]{ModConfig.Type.COMMON, ModConfig.Type.CLIENT}) {
            for (ModConfig modConfig : ModConfigs.getConfigSet(type)) {
                if (LiziEnchantments.MOD_ID.equals(modConfig.getModId()) && modConfig.getSpec() == targetSpec) {
                    return modConfig;
                }
            }
        }
        return null;
    }

    /**
     * 打开指定 ModConfigSpec 中某个一级段（例如 "auto_smelt"、"general"、"mekanism"）的原生细化子配置页。
     */
    public static boolean openSectionScreen(
            Screen parent,
            ModConfigSpec spec,
            String sectionKey,
            Component sectionTitle
    ) {
        if (!spec.isLoaded()) {
            return false;
        }
        ModConfig modConfig = findModConfig(spec);
        if (modConfig == null) {
            return false;
        }

        Object rawValues = spec.getValues().getRaw(sectionKey);
        Object rawSpecs = spec.getSpec().getRaw(sectionKey);
        if (!(rawValues instanceof UnmodifiableConfig subsection) || !(rawSpecs instanceof UnmodifiableConfig subspec)) {
            return false;
        }

        ConfigurationScreen.ConfigurationSectionScreen.Context topContext =
                ConfigurationScreen.ConfigurationSectionScreen.Context.top(
                        LiziEnchantments.MOD_ID,
                        parent,
                        modConfig,
                        (ctx, key, element) -> element
                );
        Map<String, Object> subspecMap = new LinkedHashMap<>();
        for (UnmodifiableConfig.Entry entry : subspec.entrySet()) {
            subspecMap.put(entry.getKey(), entry.getRawValue());
        }
        ConfigurationScreen.ConfigurationSectionScreen sectionScreen =
                new ConfigurationScreen.ConfigurationSectionScreen(
                        topContext,
                        parent,
                        subspecMap,
                        sectionKey,
                        subsection.entrySet(),
                        sectionTitle
                );
        Minecraft.getInstance().setScreen(sectionScreen);
        return true;
    }
}
