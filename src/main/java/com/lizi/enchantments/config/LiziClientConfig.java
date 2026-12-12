package com.lizi.enchantments.config;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * 纯客户端视觉与听觉舒适度配置（config/lizi_enchantments-client.toml）。
 * 允许玩家根据自身习惯自由关闭反色打击帧（防光敏）、镜头震动/FOV 压迫、音效抽空等高级演出。
 */
public final class LiziClientConfig {
    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.BooleanValue ENABLE_IMPACT_INVERT_FRAME;
    public static final ModConfigSpec.BooleanValue ENABLE_CAMERA_SHAKE_AND_FOV;
    public static final ModConfigSpec.BooleanValue ENABLE_AUDIO_DUCKING;
    public static final ModConfigSpec.BooleanValue ENABLE_ENTITY_ERASE_VFX;
    public static final ModConfigSpec.BooleanValue ENABLE_VAPORIZED_SHELL_GLOW;
    public static final ModConfigSpec.DoubleValue VISUAL_DURATION_SCALE;
    public static final ModConfigSpec.DoubleValue FLASH_INTENSITY;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        builder.comment("Client visual and audio comfort settings (客户端视觉与听觉特效配置)").push("visual_effects");
        ENABLE_IMPACT_INVERT_FRAME = builder
                .comment("Enable the 1-2 frame true color-inversion impact flash during Antimatter annihilation (disable if photosensitive).")
                .define("enableImpactInvertFrame", true);
        ENABLE_CAMERA_SHAKE_AND_FOV = builder
                .comment("Enable short distance-attenuated camera shake and FOV tension snap during Antimatter annihilation.")
                .define("enableCameraShakeAndFov", true);
        ENABLE_AUDIO_DUCKING = builder
                .comment("Temporarily duck ambient audio channels for ~0.25s before Antimatter detonation to create a vacuum silence contrast.")
                .define("enableAudioDucking", true);
        ENABLE_ENTITY_ERASE_VFX = builder
                .comment("Render blue-white ionization dissolve bursts for entities erased by Antimatter annihilation.")
                .define("enableEntityEraseVfx", true);
        ENABLE_VAPORIZED_SHELL_GLOW = builder
                .comment("Render brief incandescent cyan-white rim lighting along the smooth spherical cavity edge when terrain vaporization is enabled.")
                .define("enableVaporizedShellGlow", true);
        VISUAL_DURATION_SCALE = builder
                .comment("Time stretch multiplier for Antimatter pure-energy burst and ionized aftermath visuals (set 2.0-3.0 for built-in slow-motion viewing without /tick rate).")
                .defineInRange("visualDurationScale", 1.0D, 0.5D, 4.0D);
        FLASH_INTENSITY = builder
                .comment("Brightness multiplier for the post-inversion cyan-white flash overlay (0.0 disables screen flash while keeping 3D geometry).")
                .defineInRange("flashIntensity", 1.0D, 0.0D, 1.5D);
        builder.pop();

        SPEC = builder.build();
    }

    private LiziClientConfig() {
    }

    public static boolean isLoaded() {
        return SPEC.isLoaded();
    }

    public static boolean isImpactInvertEnabled() {
        return !isLoaded() || ENABLE_IMPACT_INVERT_FRAME.get();
    }

    public static boolean isCameraShakeAndFovEnabled() {
        return !isLoaded() || ENABLE_CAMERA_SHAKE_AND_FOV.get();
    }

    public static boolean isAudioDuckingEnabled() {
        return !isLoaded() || ENABLE_AUDIO_DUCKING.get();
    }

    public static boolean isEntityEraseVfxEnabled() {
        return !isLoaded() || ENABLE_ENTITY_ERASE_VFX.get();
    }

    public static boolean isVaporizedShellGlowEnabled() {
        return !isLoaded() || ENABLE_VAPORIZED_SHELL_GLOW.get();
    }

    public static float getVisualDurationScale() {
        return isLoaded() ? VISUAL_DURATION_SCALE.get().floatValue() : 1.0F;
    }

    public static float getFlashIntensity() {
        return isLoaded() ? FLASH_INTENSITY.get().floatValue() : 1.0F;
    }

    public static void resetAllToDefaults() {
        if (!isLoaded()) {
            return;
        }
        LiziCompatConfig.resetConfigTree(SPEC.getValues());
        SPEC.save();
    }
}
