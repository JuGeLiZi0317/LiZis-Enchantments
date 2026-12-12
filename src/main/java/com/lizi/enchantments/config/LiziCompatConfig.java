package com.lizi.enchantments.config;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import java.util.List;
import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.TranslatableEnum;

/**
 * 独立第三方模组联动配置文件（config/lizi_enchantments-compat.toml）。
 * 每个联动模组拥有独立一级配置段与描述元数据，新增联动只需追加配置段并注册一条 {@link CompatModuleDescriptor}，
 * 客户端联动配置页会自动生成安装状态标识、快捷总开关与细化子配置页入口。
 */
public final class LiziCompatConfig {
    public static final ModConfigSpec SPEC;

    // ==================== 通用机械 (Mekanism) 联动配置 ====================
    public static final ModConfigSpec.BooleanValue MEKANISM_ENABLED;
    public static final ModConfigSpec.BooleanValue MEKANISM_ALLOW_ENVIRONMENTAL_FALLOUT;

    // 钚球 (pellet_plutonium)
    public static final ModConfigSpec.DoubleValue MEKANISM_PLUTONIUM_CORE_DAMAGE;
    public static final ModConfigSpec.DoubleValue MEKANISM_PLUTONIUM_CHAIN_DAMAGE;
    public static final ModConfigSpec.IntValue MEKANISM_PLUTONIUM_MAX_CHAIN_TARGETS;
    public static final ModConfigSpec.DoubleValue MEKANISM_PLUTONIUM_CORE_RADIATION_SV;
    public static final ModConfigSpec.DoubleValue MEKANISM_PLUTONIUM_CHAIN_RADIATION_SV;
    public static final ModConfigSpec.DoubleValue MEKANISM_PLUTONIUM_CORE_RADIUS;

    // 钋球 (pellet_polonium)
    public static final ModConfigSpec.DoubleValue MEKANISM_POLONIUM_DIRECT_DAMAGE;
    public static final ModConfigSpec.DoubleValue MEKANISM_POLONIUM_DIRECT_RADIATION_SV;
    public static final ModConfigSpec.IntValue MEKANISM_POLONIUM_ZONE_DURATION_TICKS;
    public static final ModConfigSpec.DoubleValue MEKANISM_POLONIUM_ZONE_RADIUS;
    public static final ModConfigSpec.DoubleValue MEKANISM_POLONIUM_ZONE_TICK_DAMAGE;
    public static final ModConfigSpec.DoubleValue MEKANISM_POLONIUM_ZONE_TICK_RADIATION_SV;

    // 反物质球 (pellet_antimatter)
    public static final ModConfigSpec.DoubleValue MEKANISM_ANTIMATTER_YIELD_SCALE;
    public static final ModConfigSpec.IntValue MEKANISM_ANTIMATTER_COLLAPSE_TICKS;
    public static final ModConfigSpec.DoubleValue MEKANISM_ANTIMATTER_PULL_RADIUS;
    public static final ModConfigSpec.DoubleValue MEKANISM_ANTIMATTER_BLAST_RADIUS;
    public static final ModConfigSpec.DoubleValue MEKANISM_ANTIMATTER_ANNIHILATION_DAMAGE;
    public static final ModConfigSpec.DoubleValue MEKANISM_ANTIMATTER_SHEAR_DAMAGE;
    public static final ModConfigSpec.EnumValue<TerrainEraseTier> MEKANISM_ANTIMATTER_TERRAIN_ERASE_TIER;
    public static final ModConfigSpec.DoubleValue MEKANISM_ANTIMATTER_TERRAIN_ERASE_RADIUS;
    public static final ModConfigSpec.EnumValue<EntityErasureTier> MEKANISM_ANTIMATTER_ERASURE_TIER;
    public static final ModConfigSpec.IntValue MEKANISM_ANTIMATTER_ARMOR_ENERGY_DRAIN;
    public static final ModConfigSpec.BooleanValue MEKANISM_ANTIMATTER_VAPORIZE_DROPS;
    public static final ModConfigSpec.BooleanValue MEKANISM_ANTIMATTER_SHOOTER_SAFE_VIEWING;

    private static final List<CompatModuleDescriptor> COMPAT_MODULES;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        // ==================== Mekanism ====================
        builder.comment("Mekanism integration settings (通用机械联动配置：钚球 / 钋球 / 反物质球)").push("mekanism");
        MEKANISM_ENABLED = builder
                .comment("Master switch for Mekanism pellet integration.")
                .define("enabled", true);
        MEKANISM_ALLOW_ENVIRONMENTAL_FALLOUT = builder
                .comment("When true, Plutonium and Polonium pellets leave a small Mekanism environmental radiation source at the impact block. Default false keeps bases safe.")
                .define("allowEnvironmentalFallout", false);

        builder.comment("Plutonium Pellet settings (钚球：切伦科夫临界闪光与中子链式裂变)").push("plutonium");
        MEKANISM_PLUTONIUM_CORE_DAMAGE = builder
                .comment("Base core flash damage dealt to enemies within coreRadius.")
                .defineInRange("coreDamage", 16.0D, 2.0D, 100.0D);
        MEKANISM_PLUTONIUM_CHAIN_DAMAGE = builder
                .comment("Base damage dealt by each neutron chain-fission arc.")
                .defineInRange("chainDamage", 10.0D, 1.0D, 80.0D);
        MEKANISM_PLUTONIUM_MAX_CHAIN_TARGETS = builder
                .comment("Maximum number of secondary targets hit by neutron chain-fission arcs.")
                .defineInRange("maxChainTargets", 3, 0, 10);
        MEKANISM_PLUTONIUM_CORE_RADIATION_SV = builder
                .comment("Direct Mekanism radiation dose (in Sv) applied to core-zone enemies.")
                .defineInRange("coreRadiationSv", 2.5D, 0.0D, 50.0D);
        MEKANISM_PLUTONIUM_CHAIN_RADIATION_SV = builder
                .comment("Direct Mekanism radiation dose (in Sv) applied to chain-arc targets.")
                .defineInRange("chainRadiationSv", 1.5D, 0.0D, 30.0D);
        MEKANISM_PLUTONIUM_CORE_RADIUS = builder
                .comment("Radius (in blocks) of the Cherenkov critical flash burst.")
                .defineInRange("coreRadius", 4.5D, 1.5D, 16.0D);
        builder.pop();

        builder.comment("Polonium Pellet settings (钋球：极速 α 衰变与高热辐射领域)").push("polonium");
        MEKANISM_POLONIUM_DIRECT_DAMAGE = builder
                .comment("Base acute alpha-radiation damage on direct impact.")
                .defineInRange("directDamage", 14.0D, 2.0D, 100.0D);
        MEKANISM_POLONIUM_DIRECT_RADIATION_SV = builder
                .comment("Direct Mekanism radiation dose (in Sv) injected on impact.")
                .defineInRange("directRadiationSv", 4.5D, 0.0D, 50.0D);
        MEKANISM_POLONIUM_ZONE_DURATION_TICKS = builder
                .comment("Duration (in ticks) of the Polonium-210 thermal decay radiation zone.")
                .defineInRange("zoneDurationTicks", 100, 20, 600);
        MEKANISM_POLONIUM_ZONE_RADIUS = builder
                .comment("Radius (in blocks) of the Polonium-210 thermal decay radiation zone.")
                .defineInRange("zoneRadius", 4.2D, 1.5D, 12.0D);
        MEKANISM_POLONIUM_ZONE_TICK_DAMAGE = builder
                .comment("Base thermal/radiation damage dealt every 0.5 seconds inside the decay zone.")
                .defineInRange("zoneTickDamage", 3.0D, 0.5D, 30.0D);
        MEKANISM_POLONIUM_ZONE_TICK_RADIATION_SV = builder
                .comment("Mekanism radiation dose (in Sv) added every 0.5 seconds inside the decay zone.")
                .defineInRange("zoneTickRadiationSv", 0.45D, 0.0D, 10.0D);
        builder.pop();

        builder.comment("Antimatter Pellet settings (反物质球：当量规模、分级抹除、破坏半径与 E=mc² 质能湮灭)").push("antimatter");
        MEKANISM_ANTIMATTER_YIELD_SCALE = builder
                .comment("Overall antimatter yield multiplier scaling blast/pull radius, damage, and 3D visual scale.")
                .defineInRange("yieldScale", 1.0D, 0.5D, 3.0D);
        MEKANISM_ANTIMATTER_COLLAPSE_TICKS = builder
                .comment("Singularity collapse duration (in ticks) before E=mc^2 annihilation detonates.")
                .defineInRange("collapseTicks", 24, 5, 100);
        MEKANISM_ANTIMATTER_PULL_RADIUS = builder
                .comment("Base gravitational singularity pull radius (in blocks) during collapse phase.")
                .defineInRange("pullRadius", 7.5D, 2.0D, 24.0D);
        MEKANISM_ANTIMATTER_BLAST_RADIUS = builder
                .comment("Base gamma-ray annihilation entity blast radius (in blocks).")
                .defineInRange("blastRadius", 8.5D, 2.0D, 32.0D);
        MEKANISM_ANTIMATTER_ANNIHILATION_DAMAGE = builder
                .comment("Base peak E=mc^2 annihilation burst damage (multiplied by yieldScale; independent of regular item damage cap).")
                .defineInRange("annihilationDamage", 80.0D, 10.0D, 500.0D);
        MEKANISM_ANTIMATTER_SHEAR_DAMAGE = builder
                .comment("Quantum shear damage dealt every 4 ticks during singularity collapse.")
                .defineInRange("shearDamage", 3.5D, 0.0D, 30.0D);
        MEKANISM_ANTIMATTER_TERRAIN_ERASE_TIER = builder
                .comment("Spherical terrain vaporization tier: NONE (safe), STANDARD (smooth sphere skipping bedrock & block entities), DEEP_VAPORIZE (also clears fluids & block entities), ABSOLUTE (also erases bedrock above world floor).")
                .defineEnum("terrainEraseTier", TerrainEraseTier.NONE);
        MEKANISM_ANTIMATTER_TERRAIN_ERASE_RADIUS = builder
                .comment("Base radius (in blocks) of the smooth spherical vaporized cavity when terrainEraseTier != NONE (large radii > 9 expand smoothly in concentric shells to preserve 20 TPS).")
                .defineInRange("terrainEraseRadius", 6.0D, 2.0D, 24.0D);
        MEKANISM_ANTIMATTER_ERASURE_TIER = builder
                .comment("Entity erasure penetration tier: STANDARD (armor pierce + FE shield drain), MECHANISM_BREAKER (strips Resistance/Absorption & bypasses damage-cap/immunity gimmicks via setHealth), ABSOLUTE_ERASURE (GENERIC_KILL + forces removal of hard-locked non-player gimmick mobs).")
                .defineEnum("erasureTier", EntityErasureTier.STANDARD);
        MEKANISM_ANTIMATTER_ARMOR_ENERGY_DRAIN = builder
                .comment("Maximum FE energy drained per armored piece via NeoForge EnergyStorage capability (overloads MekaSuit & tech shields before damaging).")
                .defineInRange("armorEnergyDrainPerHit", 25_000_000, 0, 1_000_000_000);
        MEKANISM_ANTIMATTER_VAPORIZE_DROPS = builder
                .comment("When true, converts drops of annihilated mobs and nearby item entities into pure XP orbs and light motes (100% mass-to-energy).")
                .define("vaporizeDrops", false);
        MEKANISM_ANTIMATTER_SHOOTER_SAFE_VIEWING = builder
                .comment("When true, the shooter is always immune to self-damage, blindness, and knockback so they can safely observe the annihilation spectacle.")
                .define("shooterSafeViewing", true);
        builder.pop();

        builder.pop();

        SPEC = builder.build();

        COMPAT_MODULES = List.of(
                new CompatModuleDescriptor(
                        "mekanism",
                        "mekanism",
                        "lizi_enchantments.configuration.compat.mekanism.name",
                        "lizi_enchantments.configuration.compat.mekanism.desc",
                        MEKANISM_ENABLED
                )
        );
    }

    private LiziCompatConfig() {
    }

    public static boolean isLoaded() {
        return SPEC.isLoaded();
    }

    public static boolean isMekanismCompatEnabled() {
        return !isLoaded() || MEKANISM_ENABLED.get();
    }

    public static List<CompatModuleDescriptor> getCompatModules() {
        return COMPAT_MODULES;
    }

    /**
     * 批量启用或禁用全部已注册模组联动开关并立即保存。
     */
    public static void setAllModulesEnabled(boolean enabled) {
        if (!isLoaded()) {
            return;
        }
        for (CompatModuleDescriptor module : COMPAT_MODULES) {
            module.enabledValue().set(enabled);
        }
        SPEC.save();
    }

    /**
     * 将全部联动配置重置为默认值并保存。
     */
    public static void resetAllToDefaults() {
        if (!isLoaded()) {
            return;
        }
        resetConfigTree(SPEC.getValues());
        SPEC.save();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static void resetConfigTree(UnmodifiableConfig config) {
        for (UnmodifiableConfig.Entry entry : config.entrySet()) {
            Object raw = entry.getRawValue();
            if (raw instanceof ModConfigSpec.ConfigValue value) {
                value.set(value.getDefault());
            } else if (raw instanceof UnmodifiableConfig sub) {
                resetConfigTree(sub);
            }
        }
    }

    /**
     * 联动模组配置描述元数据（用于自动生成客户端联动设置页条目与状态徽标）。
     */
    public record CompatModuleDescriptor(
            String modId,
            String sectionKey,
            String displayNameKey,
            String descriptionKey,
            ModConfigSpec.BooleanValue enabledValue
    ) {
        public boolean isEnabled() {
            return !isLoaded() || this.enabledValue.get();
        }
    }

    /**
     * 反物质球形地形气化等级。
     */
    public enum TerrainEraseTier implements TranslatableEnum {
        NONE,
        STANDARD,
        DEEP_VAPORIZE,
        ABSOLUTE;

        @Override
        public Component getTranslatedName() {
            return Component.translatable("lizi_enchantments.configuration.enum.terrain_erase_tier." + this.name().toLowerCase(Locale.ROOT));
        }
    }

    /**
     * 反物质实体抹除穿透等级。
     */
    public enum EntityErasureTier implements TranslatableEnum {
        STANDARD,
        MECHANISM_BREAKER,
        ABSOLUTE_ERASURE;

        @Override
        public Component getTranslatedName() {
            return Component.translatable("lizi_enchantments.configuration.enum.erasure_tier." + this.name().toLowerCase(Locale.ROOT));
        }
    }
}
