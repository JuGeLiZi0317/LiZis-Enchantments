package com.lizi.enchantments.config;

import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * 栗子的附魔（LiZi's Enchantments）通用配置（lizi_enchantments-common.toml）。
 * 采用 COMMON 配置类型，确保在世界加载数据包前读取，支持修改后通过 /reload 刷新动态附魔标签。
 */
public final class LiziEnchantmentsConfig {
    public static final ModConfigSpec SPEC;

    // 通用 / 全局配置
    public static final ModConfigSpec.ConfigValue<List<? extends String>> GLOBAL_BOSS_LIKE_ENTITIES;

    // 秘传铭刻台生存模式配置
    public static final ModConfigSpec.IntValue INSCRIPTION_STRIP_NORMAL_XP_BASE;
    public static final ModConfigSpec.IntValue INSCRIPTION_STRIP_TREASURE_XP_BASE;
    public static final ModConfigSpec.DoubleValue INSCRIPTION_STRIP_DURABILITY_LOSS_RATIO;
    public static final ModConfigSpec.IntValue INSCRIPTION_ULTIMATE_INFUSION_XP_COST;
    public static final ModConfigSpec.IntValue INSCRIPTION_UPGRADE_LAPIS_PER_LEVEL;
    public static final ModConfigSpec.BooleanValue INSCRIPTION_ALLOW_VANILLA;
    public static final ModConfigSpec.BooleanValue INSCRIPTION_ENABLE_FALLBACK_OTHER_MODS;

    // 二十七个附魔的通用开关与获取途径段
    public static final EnchantmentAccessConfig AUTO_SMELT;
    public static final EnchantmentAccessConfig WEIGHTLESS;
    public static final EnchantmentAccessConfig HOMING;
    public static final EnchantmentAccessConfig BLADE_THROW;
    public static final EnchantmentAccessConfig RAPID_BREACH;
    public static final EnchantmentAccessConfig PAYLOAD_SHOT;
    public static final EnchantmentAccessConfig BEHEADING;
    public static final EnchantmentAccessConfig ARMOR_PIERCING;
    public static final EnchantmentAccessConfig EXECUTION;
    public static final EnchantmentAccessConfig LAVA_WALKER;
    public static final EnchantmentAccessConfig SWORD_ARRAY;
    public static final EnchantmentAccessConfig SWORD_IMMORTAL;
    public static final EnchantmentAccessConfig PICKAXE_THROW;
    public static final EnchantmentAccessConfig PARRY;
    public static final EnchantmentAccessConfig TRANSPOSITION;
    public static final EnchantmentAccessConfig SEISMIC_SLAM;
    public static final EnchantmentAccessConfig DISCORD;
    public static final EnchantmentAccessConfig HOME_RUN;
    public static final EnchantmentAccessConfig GRAPPLING;
    public static final EnchantmentAccessConfig RICOCHET;
    public static final EnchantmentAccessConfig GRAVITY_WELL;
    public static final EnchantmentAccessConfig SLIME_BOUNCE;
    public static final EnchantmentAccessConfig BURY_BONK;
    public static final EnchantmentAccessConfig EARTH_WAVE;
    public static final EnchantmentAccessConfig BOOGIE;
    public static final EnchantmentAccessConfig DISARM;
    public static final EnchantmentAccessConfig MEDUSA_GAZE;

    // 自动冶炼专属配置
    public static final ModConfigSpec.BooleanValue AUTO_SMELT_RAW_MATERIALS_ONLY;
    public static final ModConfigSpec.BooleanValue AUTO_SMELT_DROP_XP;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> AUTO_SMELT_BLACKLISTED_ITEMS;

    // 失重箭专属配置
    public static final ModConfigSpec.IntValue WEIGHTLESS_MAX_NO_GRAVITY_TICKS;

    // 寻踪箭专属配置
    public static final ModConfigSpec.DoubleValue HOMING_SEARCH_RANGE_BASE;
    public static final ModConfigSpec.DoubleValue HOMING_SEARCH_RANGE_PER_LEVEL;
    public static final ModConfigSpec.DoubleValue HOMING_TURN_RATE_BASE;
    public static final ModConfigSpec.DoubleValue HOMING_TURN_RATE_PER_LEVEL;
    public static final ModConfigSpec.DoubleValue HOMING_CONE_ANGLE_DEGREES;
    public static final ModConfigSpec.BooleanValue HOMING_HOSTILE_ONLY;

    // 飞剑 / 投掷之刃专属配置
    public static final ModConfigSpec.IntValue BLADE_THROW_MIN_CHARGE_TICKS;
    public static final ModConfigSpec.DoubleValue BLADE_THROW_BASE_VELOCITY;
    public static final ModConfigSpec.DoubleValue BLADE_THROW_VELOCITY_PER_LEVEL;
    public static final ModConfigSpec.DoubleValue BLADE_THROW_RETURN_SPEED_BASE;
    public static final ModConfigSpec.DoubleValue BLADE_THROW_RETURN_SPEED_PER_LEVEL;
    public static final ModConfigSpec.DoubleValue BLADE_THROW_DAMAGE_MULTIPLIER;

    // 破隙专属配置
    public static final ModConfigSpec.IntValue RAPID_BREACH_TICKS_REDUCED_PER_LEVEL;

    // 万象投射专属配置
    public static final ModConfigSpec.BooleanValue PAYLOAD_SHOT_ALLOW_BLOCK_LAUNCH;
    public static final ModConfigSpec.BooleanValue PAYLOAD_SHOT_ALLOW_MOB_LAUNCH;
    public static final ModConfigSpec.BooleanValue PAYLOAD_SHOT_ALLOW_PLACE_BLOCKS;
    public static final ModConfigSpec.BooleanValue PAYLOAD_SHOT_ALLOW_BLOCK_ENTITIES;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> PAYLOAD_SHOT_BLOCK_BLACKLIST;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> PAYLOAD_SHOT_ENTITY_BLACKLIST;
    public static final ModConfigSpec.BooleanValue PAYLOAD_SHOT_IGNITE_LAUNCHED_CREEPERS;
    public static final ModConfigSpec.IntValue PAYLOAD_SHOT_TNT_FUSE_TICKS;
    public static final ModConfigSpec.DoubleValue PAYLOAD_SHOT_BLOCK_DAMAGE_SCALE;
    public static final ModConfigSpec.BooleanValue PAYLOAD_SHOT_ALLOW_HOMING_PAYLOAD;
    public static final ModConfigSpec.BooleanValue PAYLOAD_SHOT_DROP_ON_ENTITY_HIT;
    public static final ModConfigSpec.DoubleValue PAYLOAD_SHOT_MAX_BLOCK_IMPACT_DAMAGE;
    public static final ModConfigSpec.DoubleValue PAYLOAD_SHOT_MULTISHOT_SECONDARY_DAMAGE_MULTIPLIER;
    public static final ModConfigSpec.BooleanValue PAYLOAD_SHOT_ALLOW_ITEM_LAUNCH;
    public static final ModConfigSpec.BooleanValue PAYLOAD_SHOT_DROP_LAUNCHED_GEAR;
    public static final ModConfigSpec.IntValue PAYLOAD_SHOT_GEAR_DURABILITY_COST;
    public static final ModConfigSpec.DoubleValue PAYLOAD_SHOT_ITEM_DAMAGE_SCALE;
    public static final ModConfigSpec.DoubleValue PAYLOAD_SHOT_MAX_ITEM_IMPACT_DAMAGE;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> PAYLOAD_SHOT_ITEM_BLACKLIST;
    public static final ModConfigSpec.BooleanValue PAYLOAD_SHOT_ALLOW_WORLD_INTERACTIONS;
    public static final ModConfigSpec.BooleanValue PAYLOAD_SHOT_ALLOW_DESTRUCTIVE_ENDGAME_EXPLOSIONS;
    public static final ModConfigSpec.BooleanValue PAYLOAD_SHOT_CONSUME_ENDGAME_RELICS;
    public static final ModConfigSpec.BooleanValue PAYLOAD_SHOT_ALLOW_SPAWN_EGG_LAUNCH;
    public static final ModConfigSpec.DoubleValue PAYLOAD_SHOT_VELOCITY_BONUS_PER_LEVEL;
    public static final ModConfigSpec.DoubleValue PAYLOAD_SHOT_DAMAGE_BONUS_PER_LEVEL;
    public static final ModConfigSpec.DoubleValue PAYLOAD_SHOT_MAX_DAMAGE_BONUS_PER_LEVEL;

    // 斩首专属配置
    public static final ModConfigSpec.DoubleValue BEHEADING_BASE_CHANCE;
    public static final ModConfigSpec.DoubleValue BEHEADING_CHANCE_PER_LEVEL;
    public static final ModConfigSpec.DoubleValue BEHEADING_LOOTING_BONUS_PER_LEVEL;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> BEHEADING_CUSTOM_HEAD_MAPPINGS;

    // 破甲专属配置
    public static final ModConfigSpec.DoubleValue ARMOR_PIERCING_RATIO_PER_LEVEL;
    public static final ModConfigSpec.DoubleValue ARMOR_PIERCING_MAX_RATIO;

    // 斩杀专属配置
    public static final ModConfigSpec.DoubleValue EXECUTION_THRESHOLD_PER_LEVEL;
    public static final ModConfigSpec.BooleanValue EXECUTION_ALLOW_BOSSES;
    public static final ModConfigSpec.DoubleValue EXECUTION_BOSS_THRESHOLD_MULTIPLIER;

    // 熔岩行者专属配置
    public static final ModConfigSpec.IntValue LAVA_WALKER_BASE_RADIUS;
    public static final ModConfigSpec.IntValue LAVA_WALKER_RADIUS_PER_LEVEL;
    public static final ModConfigSpec.IntValue LAVA_WALKER_MELT_DELAY_MIN_TICKS;
    public static final ModConfigSpec.IntValue LAVA_WALKER_MELT_DELAY_MAX_TICKS;

    // 剑阵（脱手部署）专属配置
    public static final ModConfigSpec.IntValue SWORD_ARRAY_MIN_CHARGE_TICKS;
    public static final ModConfigSpec.IntValue SWORD_ARRAY_BLADES_BASE;
    public static final ModConfigSpec.IntValue SWORD_ARRAY_BLADES_PER_LEVEL;
    public static final ModConfigSpec.IntValue SWORD_ARRAY_DURATION_BASE_TICKS;
    public static final ModConfigSpec.IntValue SWORD_ARRAY_DURATION_PER_LEVEL_TICKS;
    public static final ModConfigSpec.DoubleValue SWORD_ARRAY_SEARCH_RADIUS;
    public static final ModConfigSpec.DoubleValue SWORD_ARRAY_DAMAGE_MULTIPLIER;
    public static final ModConfigSpec.IntValue SWORD_ARRAY_ATTACK_COOLDOWN_TICKS;
    public static final ModConfigSpec.BooleanValue SWORD_ARRAY_HOSTILE_ONLY;
    public static final ModConfigSpec.IntValue SWORD_ARRAY_TRAIL_LENGTH;
    public static final ModConfigSpec.DoubleValue SWORD_ARRAY_TRAIL_BRIGHTNESS;

    // 剑仙诀（随身御剑）专属配置
    public static final ModConfigSpec.IntValue SWORD_IMMORTAL_MIN_CHARGE_TICKS;
    public static final ModConfigSpec.IntValue SWORD_IMMORTAL_BLADES_BASE;
    public static final ModConfigSpec.IntValue SWORD_IMMORTAL_BLADES_PER_LEVEL;
    public static final ModConfigSpec.IntValue SWORD_IMMORTAL_DURATION_BASE_TICKS;
    public static final ModConfigSpec.IntValue SWORD_IMMORTAL_DURATION_PER_LEVEL_TICKS;
    public static final ModConfigSpec.DoubleValue SWORD_IMMORTAL_SEARCH_RADIUS;
    public static final ModConfigSpec.DoubleValue SWORD_IMMORTAL_DAMAGE_MULTIPLIER;
    public static final ModConfigSpec.IntValue SWORD_IMMORTAL_MIN_LAUNCH_INTERVAL_TICKS;
    public static final ModConfigSpec.IntValue SWORD_IMMORTAL_MAX_LAUNCH_INTERVAL_TICKS;
    public static final ModConfigSpec.IntValue SWORD_IMMORTAL_ATTACK_COOLDOWN_TICKS;
    public static final ModConfigSpec.BooleanValue SWORD_IMMORTAL_HOSTILE_ONLY;
    public static final ModConfigSpec.BooleanValue SWORD_IMMORTAL_PREVENT_SWORD_BREAK;
    public static final ModConfigSpec.DoubleValue SWORD_IMMORTAL_BLADE_RENDER_SCALE;
    public static final ModConfigSpec.IntValue SWORD_IMMORTAL_MIN_HITS_PER_SORTIE;
    public static final ModConfigSpec.IntValue SWORD_IMMORTAL_MAX_HITS_PER_SORTIE;
    public static final ModConfigSpec.IntValue SWORD_IMMORTAL_MIN_SORTIE_REST_TICKS;
    public static final ModConfigSpec.IntValue SWORD_IMMORTAL_MAX_SORTIE_REST_TICKS;
    public static final ModConfigSpec.DoubleValue SWORD_IMMORTAL_FAN_ARC_DEGREES;
    public static final ModConfigSpec.DoubleValue SWORD_IMMORTAL_ORBIT_RADIUS;
    public static final ModConfigSpec.IntValue SWORD_IMMORTAL_TRAIL_LENGTH;
    public static final ModConfigSpec.DoubleValue SWORD_IMMORTAL_TRAIL_BRIGHTNESS;

    // 镐击专属配置
    public static final ModConfigSpec.IntValue PICKAXE_THROW_MIN_CHARGE_TICKS;
    public static final ModConfigSpec.DoubleValue PICKAXE_THROW_BASE_VELOCITY;
    public static final ModConfigSpec.DoubleValue PICKAXE_THROW_VELOCITY_PER_LEVEL;
    public static final ModConfigSpec.DoubleValue PICKAXE_THROW_RETURN_SPEED_BASE;
    public static final ModConfigSpec.DoubleValue PICKAXE_THROW_RETURN_SPEED_PER_LEVEL;
    public static final ModConfigSpec.DoubleValue PICKAXE_THROW_DAMAGE_MULTIPLIER;
    public static final ModConfigSpec.IntValue PICKAXE_THROW_BASE_BLOCKS;
    public static final ModConfigSpec.IntValue PICKAXE_THROW_BLOCKS_PER_EFFICIENCY_LEVEL;
    public static final ModConfigSpec.IntValue PICKAXE_THROW_SPREAD_RADIUS;
    public static final ModConfigSpec.IntValue PICKAXE_THROW_MAX_DRILL_LENGTH;

    // 完美弹反专属配置
    public static final ModConfigSpec.IntValue PARRY_BASE_WINDOW_TICKS;
    public static final ModConfigSpec.IntValue PARRY_WINDOW_TICKS_PER_LEVEL;
    public static final ModConfigSpec.DoubleValue PARRY_MELEE_REFLECT_DAMAGE_RATIO;
    public static final ModConfigSpec.DoubleValue PARRY_MELEE_REFLECT_PER_LEVEL;
    public static final ModConfigSpec.DoubleValue PARRY_MELEE_KNOCKBACK_STRENGTH;
    public static final ModConfigSpec.IntValue PARRY_STUN_DURATION_TICKS;
    public static final ModConfigSpec.DoubleValue PARRY_PROJECTILE_REFLECT_SPEED_MULTIPLIER;
    public static final ModConfigSpec.IntValue PARRY_COOLDOWN_TICKS;

    // 移形换影专属配置
    public static final ModConfigSpec.DoubleValue TRANSPOSITION_BASE_MAX_RANGE;
    public static final ModConfigSpec.DoubleValue TRANSPOSITION_RANGE_PER_LEVEL;
    public static final ModConfigSpec.IntValue TRANSPOSITION_COOLDOWN_TICKS;
    public static final ModConfigSpec.BooleanValue TRANSPOSITION_ALLOW_PLAYERS;
    public static final ModConfigSpec.BooleanValue TRANSPOSITION_ALLOW_BOSSES;
    public static final ModConfigSpec.BooleanValue TRANSPOSITION_RESET_SHOOTER_FALL_DISTANCE;

    // 天降震荡专属配置
    public static final ModConfigSpec.DoubleValue SEISMIC_SLAM_MIN_FALL_DISTANCE;
    public static final ModConfigSpec.DoubleValue SEISMIC_SLAM_BASE_RADIUS;
    public static final ModConfigSpec.DoubleValue SEISMIC_SLAM_RADIUS_PER_LEVEL;
    public static final ModConfigSpec.DoubleValue SEISMIC_SLAM_DAMAGE_PER_FALL_BLOCK;
    public static final ModConfigSpec.DoubleValue SEISMIC_SLAM_DAMAGE_SCALE_PER_LEVEL;
    public static final ModConfigSpec.DoubleValue SEISMIC_SLAM_MAX_DAMAGE;
    public static final ModConfigSpec.DoubleValue SEISMIC_SLAM_MAX_DAMAGE_BONUS_PER_LEVEL;
    public static final ModConfigSpec.DoubleValue SEISMIC_SLAM_FALL_DAMAGE_REDUCTION_BASE;
    public static final ModConfigSpec.DoubleValue SEISMIC_SLAM_FALL_DAMAGE_REDUCTION_PER_LEVEL;
    public static final ModConfigSpec.BooleanValue SEISMIC_SLAM_HOSTILE_ONLY;
    public static final ModConfigSpec.IntValue SEISMIC_SLAM_COOLDOWN_TICKS;
    public static final ModConfigSpec.BooleanValue SEISMIC_SLAM_ENABLE_BLOCK_RIPPLE_EFFECT;

    // 离间计专属配置
    public static final ModConfigSpec.IntValue DISCORD_DURATION_BASE_TICKS;
    public static final ModConfigSpec.IntValue DISCORD_DURATION_PER_LEVEL_TICKS;
    public static final ModConfigSpec.DoubleValue DISCORD_SEARCH_RADIUS_BASE;
    public static final ModConfigSpec.DoubleValue DISCORD_SEARCH_RADIUS_PER_LEVEL;
    public static final ModConfigSpec.BooleanValue DISCORD_ALLOW_BOSSES;
    public static final ModConfigSpec.DoubleValue DISCORD_ARROW_DAMAGE_MULTIPLIER;

    // 怪物保龄球专属配置
    public static final ModConfigSpec.DoubleValue HOME_RUN_LAUNCH_SPEED_BASE;
    public static final ModConfigSpec.DoubleValue HOME_RUN_LAUNCH_SPEED_PER_LEVEL;
    public static final ModConfigSpec.DoubleValue HOME_RUN_IMPACT_DAMAGE_BASE;
    public static final ModConfigSpec.DoubleValue HOME_RUN_IMPACT_DAMAGE_PER_LEVEL;
    public static final ModConfigSpec.DoubleValue HOME_RUN_WALL_SLAM_DAMAGE_MULTIPLIER;
    public static final ModConfigSpec.IntValue HOME_RUN_MAX_CHAIN_DEPTH;
    public static final ModConfigSpec.BooleanValue HOME_RUN_REQUIRE_FULL_CHARGE;
    public static final ModConfigSpec.BooleanValue HOME_RUN_ALLOW_BOSSES;
    public static final ModConfigSpec.IntValue HOME_RUN_COOLDOWN_TICKS;

    // 立体机动钓竿专属配置
    public static final ModConfigSpec.DoubleValue GRAPPLING_CAST_SPEED_MULTIPLIER;
    public static final ModConfigSpec.DoubleValue GRAPPLING_PULL_SPEED_BASE;
    public static final ModConfigSpec.DoubleValue GRAPPLING_PULL_SPEED_PER_LEVEL;
    public static final ModConfigSpec.DoubleValue GRAPPLING_UPWARD_BOOST;
    public static final ModConfigSpec.BooleanValue GRAPPLING_PULL_PLAYER_TO_MOB;
    public static final ModConfigSpec.BooleanValue GRAPPLING_NEGATE_NEXT_FALL_DAMAGE;
    public static final ModConfigSpec.IntValue GRAPPLING_FALL_PROTECTION_TICKS;
    public static final ModConfigSpec.IntValue GRAPPLING_COOLDOWN_TICKS;

    // 跳弹专属配置
    public static final ModConfigSpec.IntValue RICOCHET_BOUNCES_BASE;
    public static final ModConfigSpec.IntValue RICOCHET_BOUNCES_PER_LEVEL;
    public static final ModConfigSpec.DoubleValue RICOCHET_DAMAGE_BONUS_PER_BOUNCE;
    public static final ModConfigSpec.DoubleValue RICOCHET_SPEED_RETENTION;
    public static final ModConfigSpec.DoubleValue RICOCHET_ASSIST_RANGE;
    public static final ModConfigSpec.DoubleValue RICOCHET_ASSIST_CONE_DEGREES;
    public static final ModConfigSpec.BooleanValue RICOCHET_HOSTILE_ONLY;

    // 奇点漩涡专属配置
    public static final ModConfigSpec.IntValue GRAVITY_WELL_DURATION_BASE_TICKS;
    public static final ModConfigSpec.IntValue GRAVITY_WELL_DURATION_PER_LEVEL_TICKS;
    public static final ModConfigSpec.DoubleValue GRAVITY_WELL_RADIUS_BASE;
    public static final ModConfigSpec.DoubleValue GRAVITY_WELL_RADIUS_PER_LEVEL;
    public static final ModConfigSpec.DoubleValue GRAVITY_WELL_PULL_STRENGTH;
    public static final ModConfigSpec.BooleanValue GRAVITY_WELL_HOSTILE_ONLY;
    public static final ModConfigSpec.BooleanValue GRAVITY_WELL_ALLOW_BOSSES;
    public static final ModConfigSpec.IntValue GRAVITY_WELL_MAX_ACTIVE_PER_PLAYER;

    // 弹簧靴专属配置（匠魂 2 同款客户端动量保持与跑图连跳）
    public static final ModConfigSpec.DoubleValue SLIME_BOUNCE_MIN_FALL_DISTANCE;
    public static final ModConfigSpec.DoubleValue SLIME_BOUNCE_RETENTION_BASE;
    public static final ModConfigSpec.DoubleValue SLIME_BOUNCE_RETENTION_PER_LEVEL;
    public static final ModConfigSpec.DoubleValue SLIME_BOUNCE_MAX_VELOCITY;
    public static final ModConfigSpec.DoubleValue SLIME_BOUNCE_HORIZONTAL_BOOST_BASE;
    public static final ModConfigSpec.DoubleValue SLIME_BOUNCE_HORIZONTAL_BOOST_PER_LEVEL;
    public static final ModConfigSpec.DoubleValue SLIME_BOUNCE_MAX_HORIZONTAL_SPEED;
    public static final ModConfigSpec.DoubleValue SLIME_BOUNCE_DIRECTIONAL_KICK;
    public static final ModConfigSpec.BooleanValue SLIME_BOUNCE_PRESERVE_AIR_MOMENTUM;

    // 打地鼠专属配置
    public static final ModConfigSpec.IntValue BURY_BONK_DURATION_BASE_TICKS;
    public static final ModConfigSpec.IntValue BURY_BONK_DURATION_PER_LEVEL_TICKS;
    public static final ModConfigSpec.IntValue BURY_BONK_COOLDOWN_TICKS;
    public static final ModConfigSpec.BooleanValue BURY_BONK_REQUIRE_FULL_CHARGE;
    public static final ModConfigSpec.BooleanValue BURY_BONK_ALLOW_BOSSES;
    public static final ModConfigSpec.BooleanValue BURY_BONK_PREVENT_SUFFOCATION;

    // 翻江倒海专属配置
    public static final ModConfigSpec.IntValue EARTH_WAVE_RANGE_BASE;
    public static final ModConfigSpec.IntValue EARTH_WAVE_RANGE_PER_LEVEL;
    public static final ModConfigSpec.DoubleValue EARTH_WAVE_WIDTH_RADIUS;
    public static final ModConfigSpec.DoubleValue EARTH_WAVE_DAMAGE_BASE;
    public static final ModConfigSpec.DoubleValue EARTH_WAVE_DAMAGE_PER_LEVEL;
    public static final ModConfigSpec.DoubleValue EARTH_WAVE_KNOCK_UP_VELOCITY;
    public static final ModConfigSpec.IntValue EARTH_WAVE_COOLDOWN_TICKS;
    public static final ModConfigSpec.IntValue EARTH_WAVE_DURABILITY_COST;
    public static final ModConfigSpec.BooleanValue EARTH_WAVE_HOSTILE_ONLY;

    // 强制蹦迪专属配置
    public static final ModConfigSpec.IntValue BOOGIE_DURATION_BASE_TICKS;
    public static final ModConfigSpec.IntValue BOOGIE_DURATION_PER_LEVEL_TICKS;
    public static final ModConfigSpec.DoubleValue BOOGIE_ARROW_DAMAGE_MULTIPLIER;
    public static final ModConfigSpec.BooleanValue BOOGIE_ALLOW_BOSSES;
    public static final ModConfigSpec.BooleanValue BOOGIE_ALLOW_PLAYERS;

    // 缴械专属配置
    public static final ModConfigSpec.DoubleValue DISARM_SWORD_CHANCE_BASE;
    public static final ModConfigSpec.DoubleValue DISARM_SWORD_CHANCE_PER_LEVEL;
    public static final ModConfigSpec.DoubleValue DISARM_ROD_CHANCE_BASE;
    public static final ModConfigSpec.DoubleValue DISARM_ROD_CHANCE_PER_LEVEL;
    public static final ModConfigSpec.BooleanValue DISARM_REQUIRE_FULL_CHARGE_FOR_SWORD;
    public static final ModConfigSpec.BooleanValue DISARM_DROP_DISARMED_ITEM;
    public static final ModConfigSpec.DoubleValue DISARM_DROPPED_DURABILITY_RATIO;
    public static final ModConfigSpec.BooleanValue DISARM_ALLOW_OFFHAND_FALLBACK;
    public static final ModConfigSpec.BooleanValue DISARM_ALLOW_BOSSES;
    public static final ModConfigSpec.BooleanValue DISARM_ALLOW_PLAYERS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> DISARM_ITEM_BLACKLIST;
    public static final ModConfigSpec.IntValue DISARM_MOB_PICKUP_LOCK_TICKS;

    // 木头人专属配置
    public static final ModConfigSpec.DoubleValue MEDUSA_GAZE_RANGE_BASE;
    public static final ModConfigSpec.DoubleValue MEDUSA_GAZE_RANGE_PER_LEVEL;
    public static final ModConfigSpec.DoubleValue MEDUSA_GAZE_CONE_ANGLE_DEGREES;
    public static final ModConfigSpec.IntValue MEDUSA_GAZE_MAX_TARGETS_BASE;
    public static final ModConfigSpec.IntValue MEDUSA_GAZE_MAX_TARGETS_PER_LEVEL;
    public static final ModConfigSpec.BooleanValue MEDUSA_GAZE_HOSTILE_ONLY;
    public static final ModConfigSpec.BooleanValue MEDUSA_GAZE_ALLOW_BOSSES;
    public static final ModConfigSpec.BooleanValue MEDUSA_GAZE_UNFREEZE_ON_DAMAGE;
    public static final ModConfigSpec.IntValue MEDUSA_GAZE_HELMET_DURABILITY_INTERVAL_TICKS;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        // ==================== 通用全局设置 (general) ====================
        builder.comment("Global settings shared across all enchantments (通用/全局配置)").push("general");
        GLOBAL_BOSS_LIKE_ENTITIES = builder
                .comment("Entity type IDs treated as Boss-tier in addition to #c:bosses (protects Warden / Elder Guardian from allowBosses=false enchantments).")
                .defineListAllowEmpty(
                        "globalBossLikeEntities",
                        List.of("minecraft:warden", "minecraft:elder_guardian"),
                        () -> "",
                        LiziEnchantmentsConfig::isValidItemId
                );
        builder.pop();

        // ==================== 秘传铭刻台生存模式配置 (inscription_table) ====================
        builder.comment("Arcane Inscription Table survival mode balance settings (秘传铭刻台生存模式配置)").push("inscription_table");
        INSCRIPTION_STRIP_NORMAL_XP_BASE = builder
                .comment("Base XP level cost when stripping a normal enchantment (formula: base + level).")
                .defineInRange("stripNormalXpBase", 2, 0, 100);
        INSCRIPTION_STRIP_TREASURE_XP_BASE = builder
                .comment("Base XP level cost when stripping a treasure enchantment (formula: base + level).")
                .defineInRange("stripTreasureXpBase", 4, 0, 100);
        INSCRIPTION_STRIP_DURABILITY_LOSS_RATIO = builder
                .comment("Fraction of max durability lost per stripped enchantment (default 0.08 = 8%, minimum 1 point).")
                .defineInRange("stripDurabilityLossRatio", 0.08D, 0.0D, 0.5D);
        INSCRIPTION_ULTIMATE_INFUSION_XP_COST = builder
                .comment("XP level cost for Ultimate Infusion (maxes all enchantments and fully restores durability).")
                .defineInRange("ultimateInfusionXpCost", 15, 0, 100);
        INSCRIPTION_UPGRADE_LAPIS_PER_LEVEL = builder
                .comment("Base Lapis Lazuli count per target enchantment level during single-enchantment Upgrade (formula: base * nextLevel).")
                .defineInRange("upgradeLapisPerLevel", 4, 1, 32);
        INSCRIPTION_ALLOW_VANILLA = builder
                .comment("Allow inscribing vanilla minecraft:* enchantments on the Arcane Inscription Table.")
                .define("allowVanillaInscription", true);
        INSCRIPTION_ENABLE_FALLBACK_OTHER_MODS = builder
                .comment("Automatically generate fallback catalyst recipes for third-party mod enchantments without explicit inscription JSON recipes.")
                .define("enableFallbackForOtherMods", false);
        builder.pop();

        // ==================== 自动冶炼 (auto_smelt) ====================
        builder.comment("Auto Smelt enchantment settings (自动冶炼附魔配置)").push("auto_smelt");
        AUTO_SMELT = new EnchantmentAccessConfig(builder);
        AUTO_SMELT_RAW_MATERIALS_ONLY = builder
                .comment("When true, only items matching #c:raw_materials will be auto-smelted. When false, any drop with a smelting recipe is smelted.")
                .define("rawMaterialsOnly", false);
        AUTO_SMELT_DROP_XP = builder
                .comment("Whether auto-smelting drops smelting experience orbs at the mined block position.")
                .define("dropSmeltingXp", true);
        AUTO_SMELT_BLACKLISTED_ITEMS = builder
                .comment("Item IDs (e.g. \"minecraft:cobblestone\") that will never be auto-smelted.")
                .defineListAllowEmpty("blacklistedItems", List.of(), () -> "", LiziEnchantmentsConfig::isValidItemId);
        builder.pop();

        // ==================== 失重箭 (weightless) ====================
        builder.comment("Weightless enchantment settings (失重箭附魔配置 - 默认宝藏级)").push("weightless");
        WEIGHTLESS = new EnchantmentAccessConfig(builder, false);
        WEIGHTLESS_MAX_NO_GRAVITY_TICKS = builder
                .comment("Maximum flight ticks before gravity is restored on a weightless arrow, preventing infinite sky-bound arrows.")
                .defineInRange("maxNoGravityTicks", 120, 20, 600);
        builder.pop();

        // ==================== 寻踪箭 (homing) ====================
        builder.comment("Homing enchantment settings (寻踪箭附魔配置 - 默认宝藏级)").push("homing");
        HOMING = new EnchantmentAccessConfig(builder, false);
        HOMING_SEARCH_RANGE_BASE = builder
                .comment("Base target search radius in blocks at Homing I.")
                .defineInRange("searchRangeBase", 12.0D, 1.0D, 128.0D);
        HOMING_SEARCH_RANGE_PER_LEVEL = builder
                .comment("Additional search radius in blocks per Homing level above I.")
                .defineInRange("searchRangePerLevel", 4.0D, 0.0D, 64.0D);
        HOMING_TURN_RATE_BASE = builder
                .comment("Base velocity direction interpolation factor per tick at Homing I (smooth turning).")
                .defineInRange("turnRateBase", 0.10D, 0.01D, 1.0D);
        HOMING_TURN_RATE_PER_LEVEL = builder
                .comment("Additional turn rate per Homing level above I.")
                .defineInRange("turnRatePerLevel", 0.06D, 0.0D, 0.5D);
        HOMING_CONE_ANGLE_DEGREES = builder
                .comment("Forward vision cone half-angle / max angle in degrees for target acquisition.")
                .defineInRange("coneAngleDegrees", 60.0D, 5.0D, 180.0D);
        HOMING_HOSTILE_ONLY = builder
                .comment("When true, Homing arrows only track hostile mobs implementing Enemy.")
                .define("hostileOnly", true);
        builder.pop();

        // ==================== 飞剑 / 投掷之刃 (blade_throw) ====================
        builder.comment("Blade Throw enchantment settings (投掷之刃 / 飞剑附魔配置)").push("blade_throw");
        BLADE_THROW = new EnchantmentAccessConfig(builder);
        BLADE_THROW_MIN_CHARGE_TICKS = builder
                .comment("Minimum right-click charge ticks required to throw a sword, preventing accidental throws.")
                .defineInRange("minChargeTicks", 10, 1, 40);
        BLADE_THROW_BASE_VELOCITY = builder
                .comment("Base throw velocity at Blade Throw I.")
                .defineInRange("baseVelocity", 1.8D, 0.2D, 5.0D);
        BLADE_THROW_VELOCITY_PER_LEVEL = builder
                .comment("Additional throw velocity per Blade Throw level above I.")
                .defineInRange("velocityPerLevel", 0.35D, 0.0D, 2.0D);
        BLADE_THROW_RETURN_SPEED_BASE = builder
                .comment("Base return acceleration factor at Blade Throw I.")
                .defineInRange("returnSpeedBase", 0.12D, 0.02D, 2.0D);
        BLADE_THROW_RETURN_SPEED_PER_LEVEL = builder
                .comment("Additional return acceleration factor per Blade Throw level above I.")
                .defineInRange("returnSpeedPerLevel", 0.05D, 0.0D, 1.0D);
        BLADE_THROW_DAMAGE_MULTIPLIER = builder
                .comment("Damage multiplier applied when a thrown sword hits an entity.")
                .defineInRange("damageMultiplier", 1.0D, 0.1D, 10.0D);
        builder.pop();

        // ==================== 破隙 (rapid_breach) ====================
        builder.comment("Rapid Breach enchantment settings (破隙附魔配置 - 默认宝藏级)").push("rapid_breach");
        RAPID_BREACH = new EnchantmentAccessConfig(builder, false);
        RAPID_BREACH_TICKS_REDUCED_PER_LEVEL = builder
                .comment("Invulnerability ticks reduced per level (vanilla hurt immunity window is 10 ticks; 5 levels * 2 ticks = 100%).")
                .defineInRange("ticksReducedPerLevel", 2, 1, 10);
        builder.pop();

        // ==================== 万象投射 (payload_shot) ====================
        builder.comment("Payload Shot enchantment settings (万象投射附魔配置 - 默认宝藏级)").push("payload_shot");
        PAYLOAD_SHOT = new EnchantmentAccessConfig(builder, false);
        PAYLOAD_SHOT_ALLOW_BLOCK_LAUNCH = builder
                .comment("Allow launching BlockItems held in the offhand.")
                .define("allowBlockLaunch", true);
        PAYLOAD_SHOT_ALLOW_MOB_LAUNCH = builder
                .comment("Allow capturing mobs and launching Captured Mob items held in the offhand.")
                .define("allowMobLaunch", true);
        PAYLOAD_SHOT_ALLOW_PLACE_BLOCKS = builder
                .comment("Allow launched blocks to be placed in the world on impact.")
                .define("allowPlaceBlocks", true);
        PAYLOAD_SHOT_ALLOW_BLOCK_ENTITIES = builder
                .comment("Allow launching and placing blocks with BlockEntities (e.g. chests, spawners). Disabled by default for safety.")
                .define("allowBlockEntities", false);
        PAYLOAD_SHOT_BLOCK_BLACKLIST = builder
                .comment("Block IDs that cannot be launched by Payload Shot.")
                .defineListAllowEmpty(
                        "blockBlacklist",
                        List.of("minecraft:bedrock", "minecraft:barrier", "minecraft:command_block", "minecraft:end_portal_frame"),
                        () -> "",
                        LiziEnchantmentsConfig::isValidItemId
                );
        PAYLOAD_SHOT_ENTITY_BLACKLIST = builder
                .comment("Entity type IDs that cannot be captured or launched by Payload Shot (players, #c:bosses, and PartEntities are always forbidden).")
                .defineListAllowEmpty(
                        "entityBlacklist",
                        List.of("minecraft:warden", "minecraft:elder_guardian"),
                        () -> "",
                        LiziEnchantmentsConfig::isValidItemId
                );
        PAYLOAD_SHOT_IGNITE_LAUNCHED_CREEPERS = builder
                .comment("Automatically ignite Creepers when launched or upon their first collision.")
                .define("igniteLaunchedCreepers", true);
        PAYLOAD_SHOT_TNT_FUSE_TICKS = builder
                .comment("Fuse duration in ticks for launched TNT (0 = explode immediately on impact).")
                .defineInRange("tntFuseTicks", 30, 0, 80);
        PAYLOAD_SHOT_BLOCK_DAMAGE_SCALE = builder
                .comment("Global kinetic impact damage multiplier for launched blocks.")
                .defineInRange("blockDamageScale", 1.0D, 0.1D, 10.0D);
        PAYLOAD_SHOT_ALLOW_HOMING_PAYLOAD = builder
                .comment("When true and the weapon also has Homing, launched blocks, mobs, and primed TNT smoothly home toward targets.")
                .define("allowHomingPayload", true);
        PAYLOAD_SHOT_DROP_ON_ENTITY_HIT = builder
                .comment("When false (default), block projectiles shatter and are consumed on entity hit instead of dropping back as items.")
                .define("dropOnEntityHit", false);
        PAYLOAD_SHOT_MAX_BLOCK_IMPACT_DAMAGE = builder
                .comment("Maximum damage cap per launched block entity hit (prevents one-shotting bosses with high-hardness blocks/anvils).")
                .defineInRange("maxBlockImpactDamage", 20.0D, 4.0D, 200.0D);
        PAYLOAD_SHOT_MULTISHOT_SECONDARY_DAMAGE_MULTIPLIER = builder
                .comment("Damage multiplier for Multishot secondary phantom block/item projectiles.")
                .defineInRange("multishotSecondaryDamageMultiplier", 0.5D, 0.0D, 1.0D);
        PAYLOAD_SHOT_ALLOW_ITEM_LAUNCH = builder
                .comment("Allow launching regular non-block, non-captured-mob items held in the offhand.")
                .define("allowItemLaunch", true);
        PAYLOAD_SHOT_DROP_LAUNCHED_GEAR = builder
                .comment("When true, primary launched damageable weapons/tools lose durability on impact and drop as items instead of being destroyed.")
                .define("dropLaunchedGear", true);
        PAYLOAD_SHOT_GEAR_DURABILITY_COST = builder
                .comment("Base durability consumed when a launched weapon/tool impacts a target or block.")
                .defineInRange("gearDurabilityCost", 2, 0, 50);
        PAYLOAD_SHOT_ITEM_DAMAGE_SCALE = builder
                .comment("Global kinetic impact damage multiplier for launched regular items.")
                .defineInRange("itemDamageScale", 1.0D, 0.1D, 5.0D);
        PAYLOAD_SHOT_MAX_ITEM_IMPACT_DAMAGE = builder
                .comment("Maximum damage cap per launched regular item hit.")
                .defineInRange("maxItemImpactDamage", 30.0D, 4.0D, 200.0D);
        PAYLOAD_SHOT_ITEM_BLACKLIST = builder
                .comment("Item IDs that will never be hijacked or launched as Payload Shot ammo (shields, bows/crossbows, arrows, and fireworks are always skipped).")
                .defineListAllowEmpty(
                        "itemBlacklist",
                        List.of("minecraft:shield", "minecraft:totem_of_undying"),
                        () -> "",
                        LiziEnchantmentsConfig::isValidItemId
                );
        PAYLOAD_SHOT_ALLOW_WORLD_INTERACTIONS = builder
                .comment("Allow launched items to perform remote world interactions (buckets placing fluids/powder snow, bone meal, flint & steel, boats, minecarts, end crystals, spawn eggs).")
                .define("allowWorldInteractions", true);
        PAYLOAD_SHOT_ALLOW_DESTRUCTIVE_ENDGAME_EXPLOSIONS = builder
                .comment("When true, launched Nether Stars, End Crystals, and Wither Skulls can destroy terrain blocks. Default false keeps terrain safe.")
                .define("allowDestructiveEndgameExplosions", false);
        PAYLOAD_SHOT_CONSUME_ENDGAME_RELICS = builder
                .comment("When true (default), Nether Star and Heart of the Sea are consumed on impact; when false, they drop back safely. Dragon Egg and Heavy Core are always protected from destruction.")
                .define("consumeEndgameRelics", true);
        PAYLOAD_SHOT_ALLOW_SPAWN_EGG_LAUNCH = builder
                .comment("Allow launching Spawn Eggs from the offhand to spawn their mob at the impact point (respects entityBlacklist and world interaction permissions).")
                .define("allowSpawnEggLaunch", true);
        PAYLOAD_SHOT_VELOCITY_BONUS_PER_LEVEL = builder
                .comment("Additional launch velocity multiplier per Payload Shot level above I (e.g. 0.20 => 1.0x / 1.2x / 1.4x at levels I-III).")
                .defineInRange("velocityBonusPerLevel", 0.20D, 0.0D, 1.0D);
        PAYLOAD_SHOT_DAMAGE_BONUS_PER_LEVEL = builder
                .comment("Additional kinetic impact damage multiplier per Payload Shot level above I (e.g. 0.25 => 1.0x / 1.25x / 1.5x at levels I-III).")
                .defineInRange("damageBonusPerLevel", 0.25D, 0.0D, 2.0D);
        PAYLOAD_SHOT_MAX_DAMAGE_BONUS_PER_LEVEL = builder
                .comment("Additional damage cap scaling per Payload Shot level above I for both block and item impact caps (e.g. 0.25 => 20/25/30 block cap, 30/37.5/45 item cap; set 0.0 for a flat cap across all levels).")
                .defineInRange("maxDamageBonusPerLevel", 0.25D, 0.0D, 2.0D);
        builder.pop();

        // ==================== 斩首 (beheading) ====================
        builder.comment("Beheading enchantment settings (斩首附魔配置 - 默认仅村民交易宝藏级)").push("beheading");
        BEHEADING = new EnchantmentAccessConfig(builder, false, true, false);
        BEHEADING_BASE_CHANCE = builder
                .comment("Base chance (0.0 to 1.0) to drop a mob/player head when killing with Beheading.")
                .defineInRange("baseChance", 0.05D, 0.0D, 1.0D);
        BEHEADING_CHANCE_PER_LEVEL = builder
                .comment("Additional head drop chance per Beheading level.")
                .defineInRange("chancePerLevel", 0.05D, 0.0D, 1.0D);
        BEHEADING_LOOTING_BONUS_PER_LEVEL = builder
                .comment("Additional head drop chance per Looting level on the weapon.")
                .defineInRange("lootingBonusPerLevel", 0.025D, 0.0D, 1.0D);
        BEHEADING_CUSTOM_HEAD_MAPPINGS = builder
                .comment("Custom entity-to-head item mappings for modpacks. Format: \"namespace:entity_id=namespace:item_id\".")
                .defineListAllowEmpty("customHeadMappings", List.of(), () -> "", LiziEnchantmentsConfig::isValidHeadMapping);
        builder.pop();

        // ==================== 破甲 (armor_piercing) ====================
        builder.comment("Armor Piercing enchantment settings (破甲附魔配置)").push("armor_piercing");
        ARMOR_PIERCING = new EnchantmentAccessConfig(builder);
        ARMOR_PIERCING_RATIO_PER_LEVEL = builder
                .comment("Fraction of armor damage reduction ignored per Armor Piercing level.")
                .defineInRange("pierceRatioPerLevel", 0.15D, 0.01D, 1.0D);
        ARMOR_PIERCING_MAX_RATIO = builder
                .comment("Maximum fraction of armor damage reduction that can be ignored.")
                .defineInRange("maxPierceRatio", 0.85D, 0.0D, 1.0D);
        builder.pop();

        // ==================== 斩杀 (execution) ====================
        builder.comment("Execution enchantment settings (斩杀附魔配置 - 默认宝藏级)").push("execution");
        EXECUTION = new EnchantmentAccessConfig(builder, false);
        EXECUTION_THRESHOLD_PER_LEVEL = builder
                .comment("Remaining health ratio threshold per Execution level (e.g. 0.05 * 3 = 15% max HP).")
                .defineInRange("thresholdPerLevel", 0.05D, 0.01D, 0.5D);
        EXECUTION_ALLOW_BOSSES = builder
                .comment("Whether Execution can trigger on entities tagged in #c:bosses.")
                .define("allowBosses", false);
        EXECUTION_BOSS_THRESHOLD_MULTIPLIER = builder
                .comment("Threshold multiplier applied to bosses when allowBosses is true.")
                .defineInRange("bossThresholdMultiplier", 0.5D, 0.05D, 1.0D);
        builder.pop();

        // ==================== 熔岩行者 (lava_walker) ====================
        builder.comment("Lava Walker enchantment settings (熔岩行者附魔配置)").push("lava_walker");
        LAVA_WALKER = new EnchantmentAccessConfig(builder);
        LAVA_WALKER_BASE_RADIUS = builder
                .comment("Base freezing radius around the wearer's feet.")
                .defineInRange("baseRadius", 2, 1, 6);
        LAVA_WALKER_RADIUS_PER_LEVEL = builder
                .comment("Additional radius per Lava Walker level.")
                .defineInRange("radiusPerLevel", 1, 0, 4);
        LAVA_WALKER_MELT_DELAY_MIN_TICKS = builder
                .comment("Minimum delay in ticks before Cracked Magma advances its melting stage.")
                .defineInRange("meltDelayMinTicks", 30, 10, 600);
        LAVA_WALKER_MELT_DELAY_MAX_TICKS = builder
                .comment("Maximum delay in ticks before Cracked Magma advances its melting stage.")
                .defineInRange("meltDelayMaxTicks", 60, 10, 1200);
        builder.pop();

        // ==================== 剑阵 (sword_array) ====================
        builder.comment("Sword Array enchantment settings (剑阵 - 脱手部署剑阵配置 - 默认宝藏级)").push("sword_array");
        SWORD_ARRAY = new EnchantmentAccessConfig(builder, false);
        SWORD_ARRAY_MIN_CHARGE_TICKS = builder
                .comment("Minimum right-click charge ticks required to deploy the sword array.")
                .defineInRange("minChargeTicks", 10, 1, 40);
        SWORD_ARRAY_BLADES_BASE = builder
                .comment("Base number of phantom blades before adding per-level blades (default 1 + 2*level => 3/5/7).")
                .defineInRange("bladesBase", 1, 1, 10);
        SWORD_ARRAY_BLADES_PER_LEVEL = builder
                .comment("Additional phantom blades per Sword Array level.")
                .defineInRange("bladesPerLevel", 2, 1, 5);
        SWORD_ARRAY_DURATION_BASE_TICKS = builder
                .comment("Base active duration of the sword array in ticks (100 ticks = 5 seconds).")
                .defineInRange("durationBaseTicks", 100, 20, 1200);
        SWORD_ARRAY_DURATION_PER_LEVEL_TICKS = builder
                .comment("Additional active duration in ticks per Sword Array level (60 ticks = 3 seconds).")
                .defineInRange("durationPerLevelTicks", 60, 0, 600);
        SWORD_ARRAY_SEARCH_RADIUS = builder
                .comment("Target search radius around the sword array anchor in blocks.")
                .defineInRange("searchRadius", 12.0D, 4.0D, 32.0D);
        SWORD_ARRAY_DAMAGE_MULTIPLIER = builder
                .comment("Damage multiplier per phantom blade hit.")
                .defineInRange("damageMultiplier", 0.75D, 0.1D, 5.0D);
        SWORD_ARRAY_ATTACK_COOLDOWN_TICKS = builder
                .comment("Attack interval in ticks for each individual phantom blade.")
                .defineInRange("attackCooldownTicks", 12, 2, 60);
        SWORD_ARRAY_HOSTILE_ONLY = builder
                .comment("When true, phantom blades only attack hostile mobs implementing Enemy.")
                .define("hostileOnly", true);
        SWORD_ARRAY_TRAIL_LENGTH = builder
                .comment("Number of position history points rendered for each Sword Array blade trail (0 disables the trail).")
                .defineInRange("trailLength", 12, 0, 30);
        SWORD_ARRAY_TRAIL_BRIGHTNESS = builder
                .comment("Brightness/intensity multiplier for the Sword Array blade trail (0.0 disables, 1.0 default, up to 2.0 vivid glow).")
                .defineInRange("trailBrightness", 1.0D, 0.0D, 2.0D);
        builder.pop();

        // ==================== 剑仙诀 (sword_immortal) ====================
        builder.comment("Sword Immortal enchantment settings (剑仙诀 - 随身御剑配置 - 默认宝藏级)").push("sword_immortal");
        SWORD_IMMORTAL = new EnchantmentAccessConfig(builder, false);
        SWORD_IMMORTAL_MIN_CHARGE_TICKS = builder
                .comment("Minimum right-click charge ticks required to awaken the hovering sword halo.")
                .defineInRange("minChargeTicks", 10, 1, 40);
        SWORD_IMMORTAL_BLADES_BASE = builder
                .comment("Base number of hovering phantom swords before adding per-level blades (default 1 + 2*level => 3/5/7).")
                .defineInRange("bladesBase", 1, 1, 10);
        SWORD_IMMORTAL_BLADES_PER_LEVEL = builder
                .comment("Additional hovering phantom swords per Sword Immortal level.")
                .defineInRange("bladesPerLevel", 2, 1, 5);
        SWORD_IMMORTAL_DURATION_BASE_TICKS = builder
                .comment("Base active duration (and cooldown duration) in ticks (120 ticks = 6 seconds).")
                .defineInRange("durationBaseTicks", 120, 20, 1200);
        SWORD_IMMORTAL_DURATION_PER_LEVEL_TICKS = builder
                .comment("Additional duration (and cooldown) in ticks per Sword Immortal level.")
                .defineInRange("durationPerLevelTicks", 60, 0, 600);
        SWORD_IMMORTAL_SEARCH_RADIUS = builder
                .comment("Target search radius around the player in blocks.")
                .defineInRange("searchRadius", 12.0D, 4.0D, 32.0D);
        SWORD_IMMORTAL_DAMAGE_MULTIPLIER = builder
                .comment("Damage multiplier per phantom sword strike.")
                .defineInRange("damageMultiplier", 0.75D, 0.1D, 5.0D);
        SWORD_IMMORTAL_MIN_LAUNCH_INTERVAL_TICKS = builder
                .comment("Minimum cadence in ticks between successive phantom swords launching from the fan (aligned with Sword Array stagger).")
                .defineInRange("minLaunchIntervalTicks", 2, 1, 40);
        SWORD_IMMORTAL_MAX_LAUNCH_INTERVAL_TICKS = builder
                .comment("Maximum cadence in ticks between successive phantom swords launching from the fan (aligned with Sword Array stagger).")
                .defineInRange("maxLaunchIntervalTicks", 4, 1, 60);
        SWORD_IMMORTAL_ATTACK_COOLDOWN_TICKS = builder
                .comment("Cooldown in ticks before a striking phantom sword loops back for a follow-up strike on the same target (when maxHitsPerSortie > 1).")
                .defineInRange("attackCooldownTicks", 12, 2, 60);
        SWORD_IMMORTAL_HOSTILE_ONLY = builder
                .comment("When true, hovering phantom swords only attack hostile mobs implementing Enemy.")
                .define("hostileOnly", true);
        SWORD_IMMORTAL_PREVENT_SWORD_BREAK = builder
                .comment("When true, stops the sword halo early once the bound sword has 1 durability remaining to protect valuable gear.")
                .define("preventSwordBreak", false);
        SWORD_IMMORTAL_BLADE_RENDER_SCALE = builder
                .comment("Visual render scale of each hovering/flying Sword Immortal phantom blade.")
                .defineInRange("bladeRenderScale", 0.65D, 0.25D, 2.0D);
        SWORD_IMMORTAL_MIN_HITS_PER_SORTIE = builder
                .comment("Minimum number of hits a phantom blade attempts per sortie before returning to rest (default 1, matching Sword Array's crisp strike-and-return cadence).")
                .defineInRange("minHitsPerSortie", 1, 1, 20);
        SWORD_IMMORTAL_MAX_HITS_PER_SORTIE = builder
                .comment("Maximum number of hits a phantom blade attempts per sortie before returning to rest (default 1, matching Sword Array's crisp strike-and-return cadence).")
                .defineInRange("maxHitsPerSortie", 1, 1, 20);
        SWORD_IMMORTAL_MIN_SORTIE_REST_TICKS = builder
                .comment("Minimum rest duration in ticks after returning to the fan before a blade may launch again (together with return flight, matches Sword Array's 12-tick attack cadence).")
                .defineInRange("minSortieRestTicks", 4, 0, 200);
        SWORD_IMMORTAL_MAX_SORTIE_REST_TICKS = builder
                .comment("Maximum rest duration in ticks after returning to the fan before a blade may launch again (together with return flight, matches Sword Array's 12-tick attack cadence).")
                .defineInRange("maxSortieRestTicks", 8, 0, 400);
        SWORD_IMMORTAL_FAN_ARC_DEGREES = builder
                .comment("Total angular span in degrees of the vertical radial fan behind the player's head.")
                .defineInRange("fanArcDegrees", 180.0D, 60.0D, 240.0D);
        SWORD_IMMORTAL_ORBIT_RADIUS = builder
                .comment("Radial distance in blocks from the behind-head anchor to each fan slot.")
                .defineInRange("orbitRadius", 0.95D, 0.5D, 2.5D);
        SWORD_IMMORTAL_TRAIL_LENGTH = builder
                .comment("Number of position history points rendered for each Sword Immortal phantom trail (0 disables the trail).")
                .defineInRange("trailLength", 14, 0, 30);
        SWORD_IMMORTAL_TRAIL_BRIGHTNESS = builder
                .comment("Brightness/intensity multiplier for the Sword Immortal phantom trail (0.0 disables, 1.0 default, up to 2.0 vivid glow).")
                .defineInRange("trailBrightness", 1.1D, 0.0D, 2.0D);
        builder.pop();

        // ==================== 镐击 (pickaxe_throw) ====================
        builder.comment("Pickaxe Throw enchantment settings (镐击附魔配置)").push("pickaxe_throw");
        PICKAXE_THROW = new EnchantmentAccessConfig(builder);
        PICKAXE_THROW_MIN_CHARGE_TICKS = builder
                .comment("Minimum right-click charge ticks required to throw a pickaxe.")
                .defineInRange("minChargeTicks", 10, 1, 40);
        PICKAXE_THROW_BASE_VELOCITY = builder
                .comment("Base throw velocity at Pickaxe Throw I.")
                .defineInRange("baseVelocity", 1.6D, 0.2D, 5.0D);
        PICKAXE_THROW_VELOCITY_PER_LEVEL = builder
                .comment("Additional throw velocity per Pickaxe Throw level above I.")
                .defineInRange("velocityPerLevel", 0.3D, 0.0D, 2.0D);
        PICKAXE_THROW_RETURN_SPEED_BASE = builder
                .comment("Base return acceleration factor at Pickaxe Throw I.")
                .defineInRange("returnSpeedBase", 0.12D, 0.02D, 2.0D);
        PICKAXE_THROW_RETURN_SPEED_PER_LEVEL = builder
                .comment("Additional return acceleration factor per Pickaxe Throw level above I.")
                .defineInRange("returnSpeedPerLevel", 0.05D, 0.0D, 1.0D);
        PICKAXE_THROW_DAMAGE_MULTIPLIER = builder
                .comment("Damage multiplier applied when a thrown pickaxe hits an entity.")
                .defineInRange("damageMultiplier", 1.0D, 0.1D, 10.0D);
        PICKAXE_THROW_BASE_BLOCKS = builder
                .comment("Base number of blocks broken on impact with Efficiency 0.")
                .defineInRange("baseBlocks", 1, 1, 16);
        PICKAXE_THROW_BLOCKS_PER_EFFICIENCY_LEVEL = builder
                .comment("Additional blocks broken per Efficiency enchantment level on the pickaxe.")
                .defineInRange("blocksPerEfficiencyLevel", 2, 1, 10);
        PICKAXE_THROW_SPREAD_RADIUS = builder
                .comment("Maximum Chebyshev spread radius around the impact block (1 = 3x3x3 region).")
                .defineInRange("spreadRadius", 1, 0, 3);
        PICKAXE_THROW_MAX_DRILL_LENGTH = builder
                .comment("Maximum forward drilling depth in blocks when mining budget remains after spread.")
                .defineInRange("maxDrillLength", 12, 1, 32);
        builder.pop();

        // ==================== 完美弹反 (parry) ====================
        builder.comment("Parry enchantment settings (完美弹反附魔配置)").push("parry");
        PARRY = new EnchantmentAccessConfig(builder);
        PARRY_BASE_WINDOW_TICKS = builder
                .comment("Base perfect parry window in ticks after vanilla 5-tick shield startup.")
                .defineInRange("baseWindowTicks", 6, 2, 40);
        PARRY_WINDOW_TICKS_PER_LEVEL = builder
                .comment("Additional perfect parry window in ticks per Parry level above I.")
                .defineInRange("windowTicksPerLevel", 2, 0, 20);
        PARRY_MELEE_REFLECT_DAMAGE_RATIO = builder
                .comment("Base melee damage reflection ratio on a perfect parry.")
                .defineInRange("meleeReflectDamageRatio", 0.5D, 0.0D, 5.0D);
        PARRY_MELEE_REFLECT_PER_LEVEL = builder
                .comment("Additional melee damage reflection ratio per Parry level above I.")
                .defineInRange("meleeReflectPerLevel", 0.25D, 0.0D, 2.0D);
        PARRY_MELEE_KNOCKBACK_STRENGTH = builder
                .comment("Knockback strength applied to melee attackers on a perfect parry.")
                .defineInRange("meleeKnockbackStrength", 1.5D, 0.0D, 5.0D);
        PARRY_STUN_DURATION_TICKS = builder
                .comment("Duration in ticks of Slowness IV + Weakness II stun applied to melee attackers on a perfect parry.")
                .defineInRange("stunDurationTicks", 30, 0, 200);
        PARRY_PROJECTILE_REFLECT_SPEED_MULTIPLIER = builder
                .comment("Speed multiplier applied to reflected projectiles on a perfect parry.")
                .defineInRange("projectileReflectSpeedMultiplier", 1.6D, 0.5D, 4.0D);
        PARRY_COOLDOWN_TICKS = builder
                .comment("Cooldown in ticks after a successful parry to prevent rapid shield-tap spam.")
                .defineInRange("parryCooldownTicks", 10, 0, 100);
        builder.pop();

        // ==================== 移形换影 (transposition) ====================
        builder.comment("Transposition enchantment settings (移形换影附魔配置)").push("transposition");
        TRANSPOSITION = new EnchantmentAccessConfig(builder);
        TRANSPOSITION_BASE_MAX_RANGE = builder
                .comment("Base maximum swap range in blocks at Transposition I.")
                .defineInRange("baseMaxRange", 24.0D, 4.0D, 128.0D);
        TRANSPOSITION_RANGE_PER_LEVEL = builder
                .comment("Additional maximum swap range in blocks per Transposition level above I.")
                .defineInRange("rangePerLevel", 16.0D, 0.0D, 64.0D);
        TRANSPOSITION_COOLDOWN_TICKS = builder
                .comment("Swap cooldown in ticks per shooter (also prevents Multishot double-swapping in the same tick).")
                .defineInRange("cooldownTicks", 20, 5, 400);
        TRANSPOSITION_ALLOW_PLAYERS = builder
                .comment("Whether Transposition can swap positions with other players.")
                .define("allowPlayers", true);
        TRANSPOSITION_ALLOW_BOSSES = builder
                .comment("Whether Transposition can swap positions with boss entities tagged in #c:bosses.")
                .define("allowBosses", false);
        TRANSPOSITION_RESET_SHOOTER_FALL_DISTANCE = builder
                .comment("Reset shooter's fallDistance on swap to prevent mid-air fall death (target fallDistance is never reset).")
                .define("resetShooterFallDistance", true);
        builder.pop();

        // ==================== 天降震荡 (seismic_slam) ====================
        builder.comment("Seismic Slam enchantment settings (天降震荡附魔配置)").push("seismic_slam");
        SEISMIC_SLAM = new EnchantmentAccessConfig(builder);
        SEISMIC_SLAM_MIN_FALL_DISTANCE = builder
                .comment("Minimum fall distance in blocks required to trigger Seismic Slam while sneaking.")
                .defineInRange("minFallDistance", 4.0D, 2.0D, 20.0D);
        SEISMIC_SLAM_BASE_RADIUS = builder
                .comment("Base shockwave radius in blocks at Seismic Slam I.")
                .defineInRange("baseRadius", 3.5D, 1.5D, 12.0D);
        SEISMIC_SLAM_RADIUS_PER_LEVEL = builder
                .comment("Additional shockwave radius in blocks per Seismic Slam level above I.")
                .defineInRange("radiusPerLevel", 1.0D, 0.0D, 6.0D);
        SEISMIC_SLAM_DAMAGE_PER_FALL_BLOCK = builder
                .comment("Base shockwave damage per block fallen beyond minFallDistance.")
                .defineInRange("damagePerFallBlock", 1.2D, 0.1D, 10.0D);
        SEISMIC_SLAM_DAMAGE_SCALE_PER_LEVEL = builder
                .comment("Additional shockwave damage scaling per Seismic Slam level above I.")
                .defineInRange("damageScalePerLevel", 0.25D, 0.0D, 2.0D);
        SEISMIC_SLAM_MAX_DAMAGE = builder
                .comment("Base maximum cap on shockwave damage at Seismic Slam I to prevent one-shotting bosses from build height.")
                .defineInRange("maxDamage", 30.0D, 5.0D, 500.0D);
        SEISMIC_SLAM_MAX_DAMAGE_BONUS_PER_LEVEL = builder
                .comment("Additional shockwave damage cap scaling per Seismic Slam level above I (e.g. 0.25 => 30/37.5/45 at levels I-III; set 0.0 for a flat cap across all levels).")
                .defineInRange("maxDamageBonusPerLevel", 0.25D, 0.0D, 2.0D);
        SEISMIC_SLAM_FALL_DAMAGE_REDUCTION_BASE = builder
                .comment("Base fraction of self fall damage negated when Seismic Slam triggers.")
                .defineInRange("fallDamageReductionBase", 0.4D, 0.0D, 1.0D);
        SEISMIC_SLAM_FALL_DAMAGE_REDUCTION_PER_LEVEL = builder
                .comment("Additional fall damage reduction per Seismic Slam level above I (total clamped at 0.85).")
                .defineInRange("fallDamageReductionPerLevel", 0.15D, 0.0D, 0.5D);
        SEISMIC_SLAM_HOSTILE_ONLY = builder
                .comment("When true, Seismic Slam shockwave only damages hostile mobs implementing Enemy.")
                .define("hostileOnly", true);
        SEISMIC_SLAM_COOLDOWN_TICKS = builder
                .comment("Cooldown in ticks between Seismic Slam triggers per entity.")
                .defineInRange("cooldownTicks", 20, 0, 200);
        SEISMIC_SLAM_ENABLE_BLOCK_RIPPLE_EFFECT = builder
                .comment("Enable client-side concentric ground block ripple visual animation on Seismic Slam impact.")
                .define("enableBlockRippleEffect", true);
        builder.pop();

        // ==================== 离间计 (discord) ====================
        builder.comment("Discord enchantment settings (离间计附魔配置)").push("discord");
        DISCORD = new EnchantmentAccessConfig(builder);
        DISCORD_DURATION_BASE_TICKS = builder
                .comment("Base duration in ticks that the hit mob attacks nearby rivals (120 ticks = 6 seconds).")
                .defineInRange("durationBaseTicks", 120, 20, 1200);
        DISCORD_DURATION_PER_LEVEL_TICKS = builder
                .comment("Additional duration in ticks per Discord level above I (60 ticks = 3 seconds).")
                .defineInRange("durationPerLevelTicks", 60, 0, 600);
        DISCORD_SEARCH_RADIUS_BASE = builder
                .comment("Base radius in blocks to search for a rival mob to fight.")
                .defineInRange("searchRadiusBase", 10.0D, 4.0D, 32.0D);
        DISCORD_SEARCH_RADIUS_PER_LEVEL = builder
                .comment("Additional rival search radius in blocks per Discord level above I.")
                .defineInRange("searchRadiusPerLevel", 4.0D, 0.0D, 16.0D);
        DISCORD_ALLOW_BOSSES = builder
                .comment("Whether Discord can affect boss entities tagged in #c:bosses.")
                .define("allowBosses", false);
        DISCORD_ARROW_DAMAGE_MULTIPLIER = builder
                .comment("Damage multiplier for Discord arrows so targets survive long enough to brawl.")
                .defineInRange("arrowDamageMultiplier", 0.25D, 0.0D, 1.0D);
        builder.pop();

        // ==================== 怪物保龄球 (home_run) ====================
        builder.comment("Home Run enchantment settings (怪物保龄球附魔配置)").push("home_run");
        HOME_RUN = new EnchantmentAccessConfig(builder);
        HOME_RUN_LAUNCH_SPEED_BASE = builder
                .comment("Base horizontal launch speed at Home Run I.")
                .defineInRange("launchSpeedBase", 1.5D, 0.5D, 5.0D);
        HOME_RUN_LAUNCH_SPEED_PER_LEVEL = builder
                .comment("Additional horizontal launch speed per Home Run level above I.")
                .defineInRange("launchSpeedPerLevel", 0.45D, 0.0D, 2.0D);
        HOME_RUN_IMPACT_DAMAGE_BASE = builder
                .comment("Base kinetic impact damage dealt when a launched mob bowls into another mob.")
                .defineInRange("impactDamageBase", 4.0D, 0.0D, 50.0D);
        HOME_RUN_IMPACT_DAMAGE_PER_LEVEL = builder
                .comment("Additional bowling impact damage per Home Run level above I.")
                .defineInRange("impactDamagePerLevel", 2.5D, 0.0D, 20.0D);
        HOME_RUN_WALL_SLAM_DAMAGE_MULTIPLIER = builder
                .comment("Extra damage multiplier when a bowling mob slams into a wall at high speed.")
                .defineInRange("wallSlamDamageMultiplier", 1.25D, 0.0D, 5.0D);
        HOME_RUN_MAX_CHAIN_DEPTH = builder
                .comment("Maximum chain depth of bowling knockback propagation to prevent infinite loops.")
                .defineInRange("maxChainDepth", 2, 0, 5);
        HOME_RUN_REQUIRE_FULL_CHARGE = builder
                .comment("When true, requires a near-full melee swing (attackStrength >= 0.9) to trigger Home Run.")
                .define("requireFullCharge", true);
        HOME_RUN_ALLOW_BOSSES = builder
                .comment("Whether Home Run can launch boss entities tagged in #c:bosses.")
                .define("allowBosses", false);
        HOME_RUN_COOLDOWN_TICKS = builder
                .comment("Cooldown in ticks per attacker between Home Run launches.")
                .defineInRange("cooldownTicks", 15, 0, 200);
        builder.pop();

        // ==================== 立体机动钓竿 (grappling) ====================
        builder.comment("Grappling enchantment settings (立体机动钓竿附魔配置)").push("grappling");
        GRAPPLING = new EnchantmentAccessConfig(builder);
        GRAPPLING_CAST_SPEED_MULTIPLIER = builder
                .comment("Initial velocity multiplier when casting a grappling fishing hook.")
                .defineInRange("castSpeedMultiplier", 1.5D, 1.0D, 4.0D);
        GRAPPLING_PULL_SPEED_BASE = builder
                .comment("Base launch speed when reeling in an anchored grappling hook at Grappling I.")
                .defineInRange("pullSpeedBase", 1.4D, 0.5D, 4.0D);
        GRAPPLING_PULL_SPEED_PER_LEVEL = builder
                .comment("Additional launch speed per Grappling level above I.")
                .defineInRange("pullSpeedPerLevel", 0.35D, 0.0D, 1.5D);
        GRAPPLING_UPWARD_BOOST = builder
                .comment("Extra upward Y velocity boost on grapple pull to avoid ground drag.")
                .defineInRange("upwardBoost", 0.35D, 0.0D, 1.5D);
        GRAPPLING_PULL_PLAYER_TO_MOB = builder
                .comment("When true, reeling in a hooked living mob launches the player toward the mob instead of pulling the mob.")
                .define("pullPlayerToMob", true);
        GRAPPLING_NEGATE_NEXT_FALL_DAMAGE = builder
                .comment("Grant temporary fall damage immunity for the landing after a grappling launch.")
                .define("negateNextFallDamage", true);
        GRAPPLING_FALL_PROTECTION_TICKS = builder
                .comment("Duration in ticks of the temporary fall damage immunity window after grappling.")
                .defineInRange("fallProtectionTicks", 60, 0, 200);
        GRAPPLING_COOLDOWN_TICKS = builder
                .comment("Item cooldown in ticks applied to the fishing rod after a grappling launch.")
                .defineInRange("cooldownTicks", 12, 0, 200);
        builder.pop();

        // ==================== 跳弹 (ricochet) ====================
        builder.comment("Ricochet enchantment settings (跳弹附魔配置)").push("ricochet");
        RICOCHET = new EnchantmentAccessConfig(builder);
        RICOCHET_BOUNCES_BASE = builder
                .comment("Base number of block bounces before adding per-level bounces (default 1 + 1*level => 2/3/4/5).")
                .defineInRange("bouncesBase", 1, 1, 10);
        RICOCHET_BOUNCES_PER_LEVEL = builder
                .comment("Additional bounces per Ricochet level.")
                .defineInRange("bouncesPerLevel", 1, 0, 5);
        RICOCHET_DAMAGE_BONUS_PER_BOUNCE = builder
                .comment("Cumulative damage multiplier increase per bounce (e.g. 0.15 = +15% per bounce).")
                .defineInRange("damageBonusPerBounce", 0.15D, 0.0D, 2.0D);
        RICOCHET_SPEED_RETENTION = builder
                .comment("Velocity retention factor after each bounce.")
                .defineInRange("speedRetention", 0.90D, 0.5D, 1.2D);
        RICOCHET_ASSIST_RANGE = builder
                .comment("Auto-assist target search radius in blocks after a bounce (0 disables assist for pure reflection).")
                .defineInRange("assistRange", 10.0D, 0.0D, 32.0D);
        RICOCHET_ASSIST_CONE_DEGREES = builder
                .comment("Cone half-angle in degrees around the reflected vector for bounce-assist targeting.")
                .defineInRange("assistConeDegrees", 45.0D, 5.0D, 90.0D);
        RICOCHET_HOSTILE_ONLY = builder
                .comment("When true, bounce-assist only curves toward hostile mobs implementing Enemy.")
                .define("hostileOnly", true);
        builder.pop();

        // ==================== 奇点漩涡 (gravity_well) ====================
        builder.comment("Gravity Well enchantment settings (奇点漩涡附魔配置)").push("gravity_well");
        GRAVITY_WELL = new EnchantmentAccessConfig(builder);
        GRAVITY_WELL_DURATION_BASE_TICKS = builder
                .comment("Base duration in ticks of a Gravity Well at level I (40 ticks = 2 seconds).")
                .defineInRange("durationBaseTicks", 40, 10, 400);
        GRAVITY_WELL_DURATION_PER_LEVEL_TICKS = builder
                .comment("Additional duration in ticks per Gravity Well level above I (level III default = 4 seconds).")
                .defineInRange("durationPerLevelTicks", 20, 0, 200);
        GRAVITY_WELL_RADIUS_BASE = builder
                .comment("Base pull radius in blocks at Gravity Well I.")
                .defineInRange("radiusBase", 5.0D, 2.0D, 16.0D);
        GRAVITY_WELL_RADIUS_PER_LEVEL = builder
                .comment("Additional pull radius in blocks per Gravity Well level above I.")
                .defineInRange("radiusPerLevel", 1.5D, 0.0D, 8.0D);
        GRAVITY_WELL_PULL_STRENGTH = builder
                .comment("Centripetal pull acceleration added per tick.")
                .defineInRange("pullStrength", 0.18D, 0.02D, 1.0D);
        GRAVITY_WELL_HOSTILE_ONLY = builder
                .comment("When true, Gravity Well only pulls hostile mobs implementing Enemy.")
                .define("hostileOnly", true);
        GRAVITY_WELL_ALLOW_BOSSES = builder
                .comment("Whether Gravity Well can pull boss entities tagged in #c:bosses.")
                .define("allowBosses", false);
        GRAVITY_WELL_MAX_ACTIVE_PER_PLAYER = builder
                .comment("Maximum active Gravity Wells per player simultaneously (oldest is removed when exceeded).")
                .defineInRange("maxActivePerPlayer", 2, 1, 10);
        builder.pop();

        // ==================== 弹簧靴 (slime_bounce) ====================
        builder.comment("Slime Bounce enchantment settings (弹簧靴附魔配置)").push("slime_bounce");
        SLIME_BOUNCE = new EnchantmentAccessConfig(builder);
        SLIME_BOUNCE_MIN_FALL_DISTANCE = builder
                .comment("Minimum fall distance in blocks required to trigger a bounce when not sneaking.")
                .defineInRange("minFallDistance", 2.5D, 1.0D, 10.0D);
        SLIME_BOUNCE_RETENTION_BASE = builder
                .comment("Base vertical bounce velocity retention factor at Slime Bounce I.")
                .defineInRange("bounceRetentionBase", 0.72D, 0.3D, 1.0D);
        SLIME_BOUNCE_RETENTION_PER_LEVEL = builder
                .comment("Additional bounce retention factor per Slime Bounce level above I (total clamped at 0.95).")
                .defineInRange("bounceRetentionPerLevel", 0.08D, 0.0D, 0.3D);
        SLIME_BOUNCE_MAX_VELOCITY = builder
                .comment("Maximum upward bounce velocity per landing.")
                .defineInRange("maxBounceVelocity", 1.6D, 0.6D, 3.5D);
        SLIME_BOUNCE_HORIZONTAL_BOOST_BASE = builder
                .comment("Base horizontal momentum multiplier on bounce at Slime Bounce I.")
                .defineInRange("horizontalBoostBase", 1.15D, 1.0D, 2.0D);
        SLIME_BOUNCE_HORIZONTAL_BOOST_PER_LEVEL = builder
                .comment("Additional horizontal momentum multiplier per Slime Bounce level above I.")
                .defineInRange("horizontalBoostPerLevel", 0.08D, 0.0D, 0.5D);
        SLIME_BOUNCE_MAX_HORIZONTAL_SPEED = builder
                .comment("Maximum horizontal speed cap during Slime Bounce gliding to prevent chunk-loading lag.")
                .defineInRange("maxHorizontalSpeed", 1.8D, 0.5D, 4.0D);
        SLIME_BOUNCE_DIRECTIONAL_KICK = builder
                .comment("Extra directional push added on bounce when moving or sprinting.")
                .defineInRange("directionalKick", 0.15D, 0.0D, 0.8D);
        SLIME_BOUNCE_PRESERVE_AIR_MOMENTUM = builder
                .comment("When true, counteracts vanilla air drag while airborne after a bounce (Tinkers' Construct 2 style gliding).")
                .define("preserveAirMomentum", true);
        builder.pop();

        // ==================== 打地鼠 (bury_bonk) ====================
        builder.comment("Bury Bonk enchantment settings (打地鼠附魔配置)").push("bury_bonk");
        BURY_BONK = new EnchantmentAccessConfig(builder);
        BURY_BONK_DURATION_BASE_TICKS = builder
                .comment("Base bury immobilization duration in ticks at Bury Bonk I (50 ticks = 2.5 seconds).")
                .defineInRange("durationBaseTicks", 50, 10, 400);
        BURY_BONK_DURATION_PER_LEVEL_TICKS = builder
                .comment("Additional bury duration in ticks per Bury Bonk level above I.")
                .defineInRange("durationPerLevelTicks", 25, 0, 200);
        BURY_BONK_COOLDOWN_TICKS = builder
                .comment("Per-target anti-chain-stun cooldown in ticks after emerging from the ground.")
                .defineInRange("cooldownTicks", 30, 0, 400);
        BURY_BONK_REQUIRE_FULL_CHARGE = builder
                .comment("When true, requires a near-full shovel swing (attackStrength >= 0.9) to bury mobs.")
                .define("requireFullCharge", true);
        BURY_BONK_ALLOW_BOSSES = builder
                .comment("Whether Bury Bonk can immobilize boss entities tagged in #c:bosses.")
                .define("allowBosses", false);
        BURY_BONK_PREVENT_SUFFOCATION = builder
                .comment("When true, buried mobs are immune to IN_WALL suffocation damage while immobilized.")
                .define("preventSuffocation", true);
        builder.pop();

        // ==================== 翻江倒海 (earth_wave) ====================
        builder.comment("Earth Wave enchantment settings (翻江倒海附魔配置)").push("earth_wave");
        EARTH_WAVE = new EnchantmentAccessConfig(builder);
        EARTH_WAVE_RANGE_BASE = builder
                .comment("Base forward wave travel distance in blocks at Earth Wave I.")
                .defineInRange("rangeBase", 6, 3, 20);
        EARTH_WAVE_RANGE_PER_LEVEL = builder
                .comment("Additional forward wave travel distance per Earth Wave level above I.")
                .defineInRange("rangePerLevel", 3, 0, 10);
        EARTH_WAVE_WIDTH_RADIUS = builder
                .comment("Half-width radius of the earth wave in blocks (1.2 ~= 3 blocks wide).")
                .defineInRange("widthRadius", 1.2D, 0.5D, 4.0D);
        EARTH_WAVE_DAMAGE_BASE = builder
                .comment("Base wave damage at Earth Wave I.")
                .defineInRange("damageBase", 4.0D, 0.0D, 50.0D);
        EARTH_WAVE_DAMAGE_PER_LEVEL = builder
                .comment("Additional wave damage per Earth Wave level above I.")
                .defineInRange("damagePerLevel", 2.0D, 0.0D, 20.0D);
        EARTH_WAVE_KNOCK_UP_VELOCITY = builder
                .comment("Upward launch velocity applied to mobs caught in the wave.")
                .defineInRange("knockUpVelocity", 0.68D, 0.2D, 2.0D);
        EARTH_WAVE_COOLDOWN_TICKS = builder
                .comment("Item cooldown in ticks applied to the hoe after casting Earth Wave.")
                .defineInRange("cooldownTicks", 35, 5, 400);
        EARTH_WAVE_DURABILITY_COST = builder
                .comment("Hoe durability consumed per Earth Wave cast.")
                .defineInRange("durabilityCost", 2, 0, 20);
        EARTH_WAVE_HOSTILE_ONLY = builder
                .comment("When true, Earth Wave only damages and launches hostile mobs implementing Enemy.")
                .define("hostileOnly", true);
        builder.pop();

        // ==================== 强制蹦迪 (boogie) ====================
        builder.comment("Boogie enchantment settings (强制蹦迪附魔配置)").push("boogie");
        BOOGIE = new EnchantmentAccessConfig(builder);
        BOOGIE_DURATION_BASE_TICKS = builder
                .comment("Base boogie dance duration in ticks at Boogie I (60 ticks = 3 seconds).")
                .defineInRange("durationBaseTicks", 60, 20, 600);
        BOOGIE_DURATION_PER_LEVEL_TICKS = builder
                .comment("Additional boogie duration in ticks per Boogie level above I (level III default = 7 seconds).")
                .defineInRange("durationPerLevelTicks", 40, 0, 400);
        BOOGIE_ARROW_DAMAGE_MULTIPLIER = builder
                .comment("Damage multiplier for Boogie arrows so targets stay alive to dance.")
                .defineInRange("arrowDamageMultiplier", 0.2D, 0.0D, 1.0D);
        BOOGIE_ALLOW_BOSSES = builder
                .comment("Whether Boogie can force boss entities tagged in #c:bosses to dance.")
                .define("allowBosses", false);
        BOOGIE_ALLOW_PLAYERS = builder
                .comment("Whether Boogie can force other players to dance (disabled by default).")
                .define("allowPlayers", false);
        builder.pop();

        // ==================== 缴械 (disarm) ====================
        builder.comment("Disarm enchantment settings (缴械附魔配置 - 默认宝藏级)").push("disarm");
        DISARM = new EnchantmentAccessConfig(builder, false);
        DISARM_SWORD_CHANCE_BASE = builder
                .comment("Base chance to disarm a target on melee sword hit at Disarm I.")
                .defineInRange("swordChanceBase", 0.15D, 0.0D, 1.0D);
        DISARM_SWORD_CHANCE_PER_LEVEL = builder
                .comment("Additional sword disarm chance per Disarm level above I.")
                .defineInRange("swordChancePerLevel", 0.10D, 0.0D, 1.0D);
        DISARM_ROD_CHANCE_BASE = builder
                .comment("Base chance to disarm a hooked target when reeling in a fishing rod at Disarm I.")
                .defineInRange("rodChanceBase", 0.35D, 0.0D, 1.0D);
        DISARM_ROD_CHANCE_PER_LEVEL = builder
                .comment("Additional fishing rod disarm chance per Disarm level above I.")
                .defineInRange("rodChancePerLevel", 0.15D, 0.0D, 1.0D);
        DISARM_REQUIRE_FULL_CHARGE_FOR_SWORD = builder
                .comment("When true, sword melee disarm requires a near-full charge swing (attackStrength >= 0.9).")
                .define("requireFullChargeForSword", true);
        DISARM_DROP_DISARMED_ITEM = builder
                .comment("When true, disarmed mob weapons pop onto the ground as items; when false, they shatter into particles.")
                .define("dropDisarmedItem", true);
        DISARM_DROPPED_DURABILITY_RATIO = builder
                .comment("Max remaining durability ratio kept on dropped damageable mob weapons (1.0 preserves original durability).")
                .defineInRange("droppedDurabilityRatio", 0.2D, 0.05D, 1.0D);
        DISARM_ALLOW_OFFHAND_FALLBACK = builder
                .comment("When true and target mainhand is empty, attempts to disarm their offhand item.")
                .define("allowOffhandFallback", false);
        DISARM_ALLOW_BOSSES = builder
                .comment("Whether Disarm can affect boss entities tagged in #c:bosses.")
                .define("allowBosses", false);
        DISARM_ALLOW_PLAYERS = builder
                .comment("Whether Disarm can affect players (when enabled, player items are always dropped intact with pickup delay).")
                .define("allowPlayers", false);
        DISARM_ITEM_BLACKLIST = builder
                .comment("Item IDs (e.g. \"minecraft:totem_of_undying\") that can never be disarmed.")
                .defineListAllowEmpty("itemBlacklist", List.of(), () -> "", LiziEnchantmentsConfig::isValidItemId);
        DISARM_MOB_PICKUP_LOCK_TICKS = builder
                .comment("Duration in ticks that a disarmed mob is prevented from picking weapons back up.")
                .defineInRange("mobPickupLockTicks", 100, 20, 600);
        builder.pop();

        // ==================== 木头人 (medusa_gaze) ====================
        builder.comment("Medusa Gaze enchantment settings (木头人附魔配置 - 默认宝藏级)").push("medusa_gaze");
        MEDUSA_GAZE = new EnchantmentAccessConfig(builder, false);
        MEDUSA_GAZE_RANGE_BASE = builder
                .comment("Base gaze petrification range in blocks at Medusa Gaze I.")
                .defineInRange("rangeBase", 10.0D, 3.0D, 32.0D);
        MEDUSA_GAZE_RANGE_PER_LEVEL = builder
                .comment("Additional gaze range in blocks per Medusa Gaze level above I.")
                .defineInRange("rangePerLevel", 4.0D, 0.0D, 16.0D);
        MEDUSA_GAZE_CONE_ANGLE_DEGREES = builder
                .comment("Half-angle in degrees around the player's look vector for direct gaze lock.")
                .defineInRange("coneAngleDegrees", 22.0D, 5.0D, 60.0D);
        MEDUSA_GAZE_MAX_TARGETS_BASE = builder
                .comment("Base max number of mobs petrified simultaneously at Medusa Gaze I.")
                .defineInRange("maxTargetsBase", 1, 1, 10);
        MEDUSA_GAZE_MAX_TARGETS_PER_LEVEL = builder
                .comment("Additional simultaneous petrified targets per Medusa Gaze level above I.")
                .defineInRange("maxTargetsPerLevel", 1, 0, 5);
        MEDUSA_GAZE_HOSTILE_ONLY = builder
                .comment("When true, Medusa Gaze only petrifies hostile mobs implementing Enemy.")
                .define("hostileOnly", true);
        MEDUSA_GAZE_ALLOW_BOSSES = builder
                .comment("Whether Medusa Gaze can petrify boss entities tagged in #c:bosses.")
                .define("allowBosses", false);
        MEDUSA_GAZE_UNFREEZE_ON_DAMAGE = builder
                .comment("When true, damaging a petrified mob immediately breaks its petrification.")
                .define("unfreezeOnDamage", false);
        MEDUSA_GAZE_HELMET_DURABILITY_INTERVAL_TICKS = builder
                .comment("Ticks of active petrification per 1 helmet durability point consumed (0 disables durability cost).")
                .defineInRange("helmetDurabilityIntervalTicks", 40, 0, 600);
        builder.pop();

        SPEC = builder.build();
    }

    private LiziEnchantmentsConfig() {
    }

    private static boolean isValidItemId(Object obj) {
        return obj instanceof String str && ResourceLocation.tryParse(str) != null;
    }

    private static boolean isValidHeadMapping(Object obj) {
        if (!(obj instanceof String str)) {
            return false;
        }
        int sep = str.indexOf('=');
        if (sep <= 0 || sep >= str.length() - 1 || str.indexOf('=', sep + 1) != -1) {
            return false;
        }
        String entityPart = str.substring(0, sep).trim();
        String itemPart = str.substring(sep + 1).trim();
        return ResourceLocation.tryParse(entityPart) != null && ResourceLocation.tryParse(itemPart) != null;
    }

    public static boolean isLoaded() {
        return SPEC.isLoaded();
    }

    public static int getStripNormalXpBase() {
        return isLoaded() ? INSCRIPTION_STRIP_NORMAL_XP_BASE.get() : 2;
    }

    public static int getStripTreasureXpBase() {
        return isLoaded() ? INSCRIPTION_STRIP_TREASURE_XP_BASE.get() : 4;
    }

    public static double getStripDurabilityLossRatio() {
        return isLoaded() ? INSCRIPTION_STRIP_DURABILITY_LOSS_RATIO.get() : 0.08D;
    }

    public static int getUltimateInfusionXpCost() {
        return isLoaded() ? INSCRIPTION_ULTIMATE_INFUSION_XP_COST.get() : 15;
    }

    public static int getUpgradeLapisPerLevel() {
        return isLoaded() ? INSCRIPTION_UPGRADE_LAPIS_PER_LEVEL.get() : 4;
    }

    public static boolean isVanillaInscriptionAllowed() {
        return !isLoaded() || INSCRIPTION_ALLOW_VANILLA.get();
    }

    public static boolean isFallbackForOtherModsEnabled() {
        return isLoaded() && INSCRIPTION_ENABLE_FALLBACK_OTHER_MODS.get();
    }

    // ==================== 附魔配置分类元数据与批量快捷操作 ====================

    public enum EnchantmentCategory {
        ALL("lizi_enchantments.configuration.category.all"),
        TOOLS("lizi_enchantments.configuration.category.tools"),
        RANGED("lizi_enchantments.configuration.category.ranged"),
        MELEE("lizi_enchantments.configuration.category.melee"),
        ARMOR("lizi_enchantments.configuration.category.armor"),
        SPECIAL("lizi_enchantments.configuration.category.special");

        private final String translationKey;

        EnchantmentCategory(String translationKey) {
            this.translationKey = translationKey;
        }

        public String getTranslationKey() {
            return this.translationKey;
        }
    }

    public enum AcquisitionPreset {
        RECOMMENDED_TREASURE,
        ALL_ENCHANTING_TABLE,
        EXPLORATION_ONLY
    }

    public record EnchantmentConfigDescriptor(
            String sectionKey,
            String nameLangKey,
            EnchantmentCategory category,
            EnchantmentAccessConfig access
    ) {
    }

    private static final List<EnchantmentConfigDescriptor> ALL_ENCHANTMENT_DESCRIPTORS = List.of(
            // 工具与采集
            new EnchantmentConfigDescriptor("auto_smelt", "enchantment.lizi_enchantments.auto_smelt", EnchantmentCategory.TOOLS, AUTO_SMELT),
            new EnchantmentConfigDescriptor("pickaxe_throw", "enchantment.lizi_enchantments.pickaxe_throw", EnchantmentCategory.TOOLS, PICKAXE_THROW),
            new EnchantmentConfigDescriptor("bury_bonk", "enchantment.lizi_enchantments.bury_bonk", EnchantmentCategory.TOOLS, BURY_BONK),
            // 远程与箭矢弹道
            new EnchantmentConfigDescriptor("weightless", "enchantment.lizi_enchantments.weightless", EnchantmentCategory.RANGED, WEIGHTLESS),
            new EnchantmentConfigDescriptor("homing", "enchantment.lizi_enchantments.homing", EnchantmentCategory.RANGED, HOMING),
            new EnchantmentConfigDescriptor("rapid_breach", "enchantment.lizi_enchantments.rapid_breach", EnchantmentCategory.RANGED, RAPID_BREACH),
            new EnchantmentConfigDescriptor("ricochet", "enchantment.lizi_enchantments.ricochet", EnchantmentCategory.RANGED, RICOCHET),
            new EnchantmentConfigDescriptor("gravity_well", "enchantment.lizi_enchantments.gravity_well", EnchantmentCategory.RANGED, GRAVITY_WELL),
            new EnchantmentConfigDescriptor("transposition", "enchantment.lizi_enchantments.transposition", EnchantmentCategory.RANGED, TRANSPOSITION),
            new EnchantmentConfigDescriptor("payload_shot", "enchantment.lizi_enchantments.payload_shot", EnchantmentCategory.RANGED, PAYLOAD_SHOT),
            new EnchantmentConfigDescriptor("discord", "enchantment.lizi_enchantments.discord", EnchantmentCategory.RANGED, DISCORD),
            new EnchantmentConfigDescriptor("boogie", "enchantment.lizi_enchantments.boogie", EnchantmentCategory.RANGED, BOOGIE),
            // 近战与飞剑武学
            new EnchantmentConfigDescriptor("blade_throw", "enchantment.lizi_enchantments.blade_throw", EnchantmentCategory.MELEE, BLADE_THROW),
            new EnchantmentConfigDescriptor("sword_array", "enchantment.lizi_enchantments.sword_array", EnchantmentCategory.MELEE, SWORD_ARRAY),
            new EnchantmentConfigDescriptor("sword_immortal", "enchantment.lizi_enchantments.sword_immortal", EnchantmentCategory.MELEE, SWORD_IMMORTAL),
            new EnchantmentConfigDescriptor("beheading", "enchantment.lizi_enchantments.beheading", EnchantmentCategory.MELEE, BEHEADING),
            new EnchantmentConfigDescriptor("armor_piercing", "enchantment.lizi_enchantments.armor_piercing", EnchantmentCategory.MELEE, ARMOR_PIERCING),
            new EnchantmentConfigDescriptor("execution", "enchantment.lizi_enchantments.execution", EnchantmentCategory.MELEE, EXECUTION),
            new EnchantmentConfigDescriptor("home_run", "enchantment.lizi_enchantments.home_run", EnchantmentCategory.MELEE, HOME_RUN),
            // 防具与身法
            new EnchantmentConfigDescriptor("medusa_gaze", "enchantment.lizi_enchantments.medusa_gaze", EnchantmentCategory.ARMOR, MEDUSA_GAZE),
            new EnchantmentConfigDescriptor("lava_walker", "enchantment.lizi_enchantments.lava_walker", EnchantmentCategory.ARMOR, LAVA_WALKER),
            new EnchantmentConfigDescriptor("seismic_slam", "enchantment.lizi_enchantments.seismic_slam", EnchantmentCategory.ARMOR, SEISMIC_SLAM),
            new EnchantmentConfigDescriptor("slime_bounce", "enchantment.lizi_enchantments.slime_bounce", EnchantmentCategory.ARMOR, SLIME_BOUNCE),
            new EnchantmentConfigDescriptor("parry", "enchantment.lizi_enchantments.parry", EnchantmentCategory.ARMOR, PARRY),
            new EnchantmentConfigDescriptor("grappling", "enchantment.lizi_enchantments.grappling", EnchantmentCategory.ARMOR, GRAPPLING),
            // 特殊工具与控场
            new EnchantmentConfigDescriptor("earth_wave", "enchantment.lizi_enchantments.earth_wave", EnchantmentCategory.SPECIAL, EARTH_WAVE),
            new EnchantmentConfigDescriptor("disarm", "enchantment.lizi_enchantments.disarm", EnchantmentCategory.SPECIAL, DISARM)
    );

    private static final List<ModConfigSpec.BooleanValue> ALL_ALLOW_BOSSES_FLAGS = List.of(
            EXECUTION_ALLOW_BOSSES,
            TRANSPOSITION_ALLOW_BOSSES,
            DISCORD_ALLOW_BOSSES,
            HOME_RUN_ALLOW_BOSSES,
            GRAVITY_WELL_ALLOW_BOSSES,
            BURY_BONK_ALLOW_BOSSES,
            BOOGIE_ALLOW_BOSSES,
            DISARM_ALLOW_BOSSES,
            MEDUSA_GAZE_ALLOW_BOSSES
    );

    public static List<EnchantmentConfigDescriptor> getAllEnchantmentDescriptors() {
        return ALL_ENCHANTMENT_DESCRIPTORS;
    }

    public static void setAllEnchantmentsEnabled(boolean enabled) {
        if (!isLoaded()) {
            return;
        }
        for (EnchantmentConfigDescriptor desc : ALL_ENCHANTMENT_DESCRIPTORS) {
            desc.access().enabled.set(enabled);
        }
        SPEC.save();
    }

    public static void applyAcquisitionPreset(AcquisitionPreset preset) {
        if (!isLoaded()) {
            return;
        }
        for (EnchantmentConfigDescriptor desc : ALL_ENCHANTMENT_DESCRIPTORS) {
            EnchantmentAccessConfig access = desc.access();
            switch (preset) {
                case RECOMMENDED_TREASURE -> access.restoreDefaultAcquisition();
                case ALL_ENCHANTING_TABLE -> {
                    access.allowEnchantingTable.set(true);
                    access.allowVillagerTrade.set(true);
                    access.allowLootAndFishing.set(true);
                    access.allowFishingOnly.set(false);
                }
                case EXPLORATION_ONLY -> {
                    access.allowEnchantingTable.set(false);
                    access.allowVillagerTrade.set(true);
                    access.allowLootAndFishing.set(true);
                    access.allowFishingOnly.set(false);
                }
            }
        }
        SPEC.save();
    }

    public static boolean isAnyAllowBossesEnabled() {
        if (!isLoaded()) {
            return false;
        }
        for (ModConfigSpec.BooleanValue flag : ALL_ALLOW_BOSSES_FLAGS) {
            if (flag.get()) {
                return true;
            }
        }
        return false;
    }

    public static void setAllAllowBosses(boolean allow) {
        if (!isLoaded()) {
            return;
        }
        for (ModConfigSpec.BooleanValue flag : ALL_ALLOW_BOSSES_FLAGS) {
            flag.set(allow);
        }
        SPEC.save();
    }

    /**
     * 检查当前是否处于“全局防地形破坏/安全交互模式”。
     */
    public static boolean isTerrainSafeModeActive() {
        if (!isLoaded()) {
            return false;
        }
        boolean coreSafe = !PAYLOAD_SHOT_ALLOW_PLACE_BLOCKS.get()
                && !PAYLOAD_SHOT_ALLOW_WORLD_INTERACTIONS.get()
                && !PAYLOAD_SHOT_ALLOW_DESTRUCTIVE_ENDGAME_EXPLOSIONS.get();
        boolean compatSafe = !LiziCompatConfig.isLoaded()
                || (LiziCompatConfig.MEKANISM_ANTIMATTER_TERRAIN_ERASE_TIER.get() == LiziCompatConfig.TerrainEraseTier.NONE
                && !LiziCompatConfig.MEKANISM_ALLOW_ENVIRONMENTAL_FALLOUT.get());
        return coreSafe && compatSafe;
    }

    /**
     * 一键切换“全局防地形破坏模式”：关闭或恢复方块放置、远程世界交互与终局地形爆炸。
     */
    public static void setTerrainSafeMode(boolean safeMode) {
        if (!isLoaded()) {
            return;
        }
        if (safeMode) {
            PAYLOAD_SHOT_ALLOW_PLACE_BLOCKS.set(false);
            PAYLOAD_SHOT_ALLOW_WORLD_INTERACTIONS.set(false);
            PAYLOAD_SHOT_ALLOW_DESTRUCTIVE_ENDGAME_EXPLOSIONS.set(false);
            if (LiziCompatConfig.isLoaded()) {
                LiziCompatConfig.MEKANISM_ANTIMATTER_TERRAIN_ERASE_TIER.set(LiziCompatConfig.TerrainEraseTier.NONE);
                LiziCompatConfig.MEKANISM_ALLOW_ENVIRONMENTAL_FALLOUT.set(false);
                LiziCompatConfig.SPEC.save();
            }
        } else {
            PAYLOAD_SHOT_ALLOW_PLACE_BLOCKS.set(true);
            PAYLOAD_SHOT_ALLOW_WORLD_INTERACTIONS.set(true);
            PAYLOAD_SHOT_ALLOW_DESTRUCTIVE_ENDGAME_EXPLOSIONS.set(false);
        }
        SPEC.save();
    }

    public static void resetAllToDefaults() {
        if (!isLoaded()) {
            return;
        }
        LiziCompatConfig.resetConfigTree(SPEC.getValues());
        SPEC.save();
    }

    /**
     * 每个附魔独立的启用与获取途径配置段。
     */
    public static final class EnchantmentAccessConfig {
        public final ModConfigSpec.BooleanValue enabled;
        public final ModConfigSpec.BooleanValue allowEnchantingTable;
        public final ModConfigSpec.BooleanValue allowVillagerTrade;
        public final ModConfigSpec.BooleanValue allowLootAndFishing;
        public final ModConfigSpec.BooleanValue allowFishingOnly;
        private final boolean defaultAllowEnchantingTable;
        private final boolean defaultAllowVillagerTrade;
        private final boolean defaultAllowLootAndFishing;

        public EnchantmentAccessConfig(ModConfigSpec.Builder builder) {
            this(builder, true, true, true);
        }

        public EnchantmentAccessConfig(ModConfigSpec.Builder builder, boolean defaultAllowEnchantingTable) {
            this(builder, defaultAllowEnchantingTable, true, true);
        }

        public EnchantmentAccessConfig(
                ModConfigSpec.Builder builder,
                boolean defaultAllowEnchantingTable,
                boolean defaultAllowVillagerTrade,
                boolean defaultAllowLootAndFishing
        ) {
            this.defaultAllowEnchantingTable = defaultAllowEnchantingTable;
            this.defaultAllowVillagerTrade = defaultAllowVillagerTrade;
            this.defaultAllowLootAndFishing = defaultAllowLootAndFishing;
            this.enabled = builder
                    .comment("Master switch for this enchantment. When false, it is excluded from all sources and runtime effects are disabled.")
                    .define("enabled", true);
            this.allowEnchantingTable = builder
                    .comment("Allow obtaining this enchantment from the Enchanting Table (#minecraft:in_enchanting_table). When false, it is also tagged in #minecraft:treasure for double villager trade pricing.")
                    .define("allowEnchantingTable", defaultAllowEnchantingTable);
            this.allowVillagerTrade = builder
                    .comment("Allow obtaining this enchantment from Villager trades (#minecraft:tradeable).")
                    .define("allowVillagerTrade", defaultAllowVillagerTrade);
            this.allowLootAndFishing = builder
                    .comment("Allow obtaining this enchantment from chest loot and fishing treasure (#minecraft:on_random_loot).")
                    .define("allowLootAndFishing", defaultAllowLootAndFishing);
            this.allowFishingOnly = builder
                    .comment("Optional fishing-only fallback: when allowLootAndFishing is false and this is true, still allows rolling this enchantment from fishing treasure.")
                    .define("allowFishingOnly", false);
        }

        public boolean isEnabled() {
            return !isLoaded() || this.enabled.get();
        }

        public boolean canUseEnchantingTable() {
            return isEnabled() && (isLoaded() ? this.allowEnchantingTable.get() : this.defaultAllowEnchantingTable);
        }

        /**
         * 凡是已启用且不可在附魔台直接获取的附魔，均归入原版 #minecraft:treasure（自动触发村民双倍定价）。
         */
        public boolean isTreasureEnchantment() {
            return isEnabled() && !canUseEnchantingTable();
        }

        public void restoreDefaultAcquisition() {
            this.allowEnchantingTable.set(this.defaultAllowEnchantingTable);
            this.allowVillagerTrade.set(this.defaultAllowVillagerTrade);
            this.allowLootAndFishing.set(this.defaultAllowLootAndFishing);
            this.allowFishingOnly.set(false);
        }

        public boolean canUseVillagerTrade() {
            return isEnabled() && (isLoaded() ? this.allowVillagerTrade.get() : this.defaultAllowVillagerTrade);
        }

        public boolean canUseLootAndFishing() {
            return isEnabled() && (isLoaded() ? this.allowLootAndFishing.get() : this.defaultAllowLootAndFishing);
        }

        public boolean isFishingOnlyFallback() {
            return isEnabled() && isLoaded() && !this.allowLootAndFishing.get() && this.allowFishingOnly.get();
        }
    }
}
