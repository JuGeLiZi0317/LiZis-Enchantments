package com.lizi.enchantments.client.gui.grimoire;

import com.lizi.enchantments.LiziEnchantments;
import com.lizi.enchantments.api.client.LiziHandbookApi;
import com.lizi.enchantments.api.client.LiziHandbookApi.DetailSection;
import com.lizi.enchantments.api.client.LiziHandbookApi.EntryStatus;
import com.lizi.enchantments.api.client.LiziHandbookApi.HandbookCategory;
import com.lizi.enchantments.api.client.LiziHandbookApi.HandbookEntry;
import com.lizi.enchantments.client.gui.ConfigScreenHelper;
import com.lizi.enchantments.compat.MekanismCompat;
import com.lizi.enchantments.config.LiziCompatConfig;
import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.config.LiziEnchantmentsConfig.EnchantmentAccessConfig;
import com.lizi.enchantments.config.LiziEnchantmentsConfig.EnchantmentConfigDescriptor;
import com.lizi.enchantments.registry.ModItems;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * 本体全部 27 个附魔的手册词条注册中心与动态等级推演工具。
 * <p>
 * 将本体词条统一注册进 {@link LiziHandbookApi} 的 {@link LiziHandbookApi#MODULE_CORE} 专题，
 * 使本体与附属模组共享完全一致的渲染管线、双层筛选、滚动详情与 {@code [H]} 悬停直达机制。
 */
@OnlyIn(Dist.CLIENT)
public final class CoreHandbookEntries {
    private static final AtomicBoolean REGISTERED = new AtomicBoolean(false);

    private CoreHandbookEntries() {
    }

    /**
     * 幂等注册本体全部 27 个附魔词条（建议在 {@code FMLClientSetupEvent} 中调用）。
     */
    public static void ensureRegistered() {
        if (!REGISTERED.compareAndSet(false, true)) {
            return;
        }
        List<EnchantmentConfigDescriptor> descriptors = LiziEnchantmentsConfig.getAllEnchantmentDescriptors();
        for (int i = 0; i < descriptors.size(); i++) {
            EnchantmentConfigDescriptor desc = descriptors.get(i);
            String key = desc.sectionKey();
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(LiziEnchantments.MOD_ID, key);
            ResourceKey<Enchantment> enchKey = ResourceKey.create(Registries.ENCHANTMENT, id);
            HandbookCategory category = mapCoreCategory(key);

            HandbookEntry.Builder builder = HandbookEntry.builder(id, LiziHandbookApi.MODULE_CORE, category)
                    .enchantment(enchKey)
                    .title(Component.translatable(desc.nameLangKey()))
                    .description(Component.translatable(desc.nameLangKey() + ".desc"))
                    .showcaseIcons(coreShowcaseIcons(key))
                    .mechanicBadges(coreMechanicBadges(key))
                    .dynamicStats(lv -> buildDynamicStats(key, lv))
                    .status(() -> readAccessStatus(desc.access()))
                    .configOpener(parent -> ConfigScreenHelper.openSectionScreen(
                            parent,
                            LiziEnchantmentsConfig.SPEC,
                            key,
                            Component.translatable(desc.nameLangKey())
                    ))
                    .themeColor(coreThemeColor(key, category))
                    .sortOrder(i);

            if ("payload_shot".equals(key)) {
                builder.sections(buildPayloadShotSections());
            }

            LiziHandbookApi.registerEntry(builder.build());
        }
    }

    private static EntryStatus readAccessStatus(EnchantmentAccessConfig access) {
        return new EntryStatus(
                access.isEnabled(),
                access.canUseEnchantingTable(),
                access.canUseVillagerTrade(),
                access.canUseLootAndFishing() || access.isFishingOnlyFallback()
        );
    }

    private static HandbookCategory mapCoreCategory(String key) {
        return switch (key) {
            case "auto_smelt", "pickaxe_throw", "bury_bonk" -> HandbookCategory.TOOLS;
            case "weightless", "homing", "rapid_breach", "ricochet", "payload_shot" -> HandbookCategory.RANGED;
            case "blade_throw", "sword_array", "sword_immortal", "beheading",
                    "armor_piercing", "execution", "home_run" -> HandbookCategory.MELEE;
            case "lava_walker", "seismic_slam", "slime_bounce", "parry" -> HandbookCategory.ARMOR;
            case "medusa_gaze", "gravity_well", "discord", "boogie", "disarm" -> HandbookCategory.CONTROL;
            case "transposition", "grappling", "earth_wave" -> HandbookCategory.SPECIAL;
            default -> HandbookCategory.SPECIAL;
        };
    }

    private static int coreThemeColor(String key, HandbookCategory category) {
        return switch (key) {
            case "auto_smelt", "lava_walker" -> 0xFF9F43;
            case "sword_immortal", "sword_array", "blade_throw" -> 0x70F3FF;
            case "payload_shot" -> 0xB388FF;
            case "seismic_slam", "earth_wave", "parry" -> 0xFFD97D;
            case "slime_bounce" -> 0x80ED99;
            default -> category.getAccentColorRgb();
        };
    }

    private static List<ItemStack> coreShowcaseIcons(String key) {
        return switch (key) {
            case "auto_smelt" -> List.of(
                    new ItemStack(Items.NETHERITE_PICKAXE),
                    new ItemStack(Items.NETHERITE_SHOVEL),
                    new ItemStack(Items.NETHERITE_AXE)
            );
            case "pickaxe_throw" -> List.of(new ItemStack(Items.NETHERITE_PICKAXE), new ItemStack(Items.DIAMOND_PICKAXE));
            case "bury_bonk" -> List.of(new ItemStack(Items.NETHERITE_SHOVEL), new ItemStack(Items.DIAMOND_SHOVEL));
            case "earth_wave" -> List.of(new ItemStack(Items.NETHERITE_HOE), new ItemStack(Items.DIAMOND_HOE));
            case "parry" -> List.of(new ItemStack(Items.SHIELD));
            case "grappling" -> List.of(new ItemStack(Items.FISHING_ROD));
            case "medusa_gaze" -> List.of(new ItemStack(Items.NETHERITE_HELMET), new ItemStack(Items.DIAMOND_HELMET));
            case "lava_walker", "seismic_slam", "slime_bounce" ->
                    List.of(new ItemStack(Items.NETHERITE_BOOTS), new ItemStack(Items.DIAMOND_BOOTS));
            case "blade_throw", "sword_array", "sword_immortal" ->
                    List.of(new ItemStack(Items.NETHERITE_SWORD), new ItemStack(Items.DIAMOND_SWORD));
            case "beheading", "home_run" ->
                    List.of(new ItemStack(Items.NETHERITE_SWORD), new ItemStack(Items.NETHERITE_AXE));
            case "disarm" -> List.of(new ItemStack(Items.NETHERITE_SWORD), new ItemStack(Items.FISHING_ROD));
            case "armor_piercing", "execution" ->
                    List.of(new ItemStack(Items.NETHERITE_SWORD), new ItemStack(Items.BOW), new ItemStack(Items.CROSSBOW));
            case "payload_shot" -> List.of(
                    new ItemStack(Items.BOW),
                    new ItemStack(Items.CROSSBOW),
                    new ItemStack(Items.ANVIL),
                    new ItemStack(Items.NETHER_STAR)
            );
            default -> List.of(new ItemStack(Items.BOW), new ItemStack(Items.CROSSBOW));
        };
    }

    private static List<Component> coreMechanicBadges(String key) {
        return switch (key) {
            case "auto_smelt" -> badges("passive", "fortune_compat");
            case "pickaxe_throw" -> badges("charge", "ranged_mine");
            case "bury_bonk" -> badges("full_charge", "crowd_control");
            case "weightless" -> badges("passive", "ballistics");
            case "homing" -> badges("auto_aim", "synergy");
            case "rapid_breach" -> badges("iframe_pierce", "anti_dot_safe");
            case "ricochet" -> badges("physics", "combo");
            case "payload_shot" -> badges("offhand_ammo", "mob_capture");
            case "blade_throw" -> badges("charge", "active_skill");
            case "sword_array" -> badges("charge", "recallable");
            case "sword_immortal" -> badges("charge", "active_skill");
            case "beheading" -> badges("on_kill", "looting_compat");
            case "armor_piercing" -> badges("armor_pierce", "melee_ranged");
            case "execution" -> badges("execute", "boss_guarded");
            case "home_run" -> badges("full_charge", "physics");
            case "lava_walker" -> badges("passive", "mobility");
            case "seismic_slam" -> badges("sneak_land", "aoe_ripple");
            case "slime_bounce" -> badges("mobility", "physics");
            case "parry" -> badges("timed_block", "counter");
            case "medusa_gaze" -> badges("sneak_gaze", "crowd_control");
            case "gravity_well" -> badges("crowd_control", "combo");
            case "discord", "boogie" -> badges("crowd_control", "disrupt");
            case "disarm" -> badges("full_charge", "disrupt");
            case "transposition" -> badges("teleport", "anti_suffocate");
            case "grappling" -> badges("active_skill", "mobility");
            case "earth_wave" -> badges("active_skill", "aoe_ripple");
            default -> List.of();
        };
    }

    private static List<Component> badges(String... keys) {
        List<Component> list = new ArrayList<>(keys.length);
        for (String k : keys) {
            list.add(Component.translatable("lizi_enchantments.grimoire.mech." + k));
        }
        return list;
    }

    /**
     * 将原「★弹药」专题页完整收编为万象投射（payload_shot）的 5 张可滚动拓展说明卡片。
     */
    private static List<DetailSection> buildPayloadShotSections() {
        List<DetailSection> sections = new ArrayList<>(5);

        // 1. 生物抓捕与刷怪蛋
        sections.add(new DetailSection(
                Component.translatable("lizi_enchantments.grimoire.atlas.card.mobs.title"),
                List.of(new ItemStack(ModItems.CAPTURED_MOB.get()), new ItemStack(Items.CREEPER_SPAWN_EGG)),
                Component.translatable("lizi_enchantments.grimoire.atlas.card.mobs.desc"),
                0x6CE5B1
        ));

        // 2. 物理方块与 TNT
        sections.add(new DetailSection(
                Component.translatable("lizi_enchantments.grimoire.atlas.card.blocks.title"),
                List.of(new ItemStack(Items.ANVIL), new ItemStack(Items.TNT), new ItemStack(Items.SPONGE), new ItemStack(Items.DRAGON_EGG)),
                Component.translatable("lizi_enchantments.grimoire.atlas.card.blocks.desc"),
                0xF4C562
        ));

        // 3. 终局奇物发射
        sections.add(new DetailSection(
                Component.translatable("lizi_enchantments.grimoire.atlas.card.endgame.title"),
                List.of(new ItemStack(Items.NETHER_STAR), new ItemStack(Items.HEART_OF_THE_SEA), new ItemStack(Items.HEAVY_CORE), new ItemStack(Items.END_CRYSTAL)),
                Component.translatable("lizi_enchantments.grimoire.atlas.card.endgame.desc"),
                0xC77DFF
        ));

        // 4. 原版交互物、金属锭粒、粘液球与带附魔武器
        sections.add(new DetailSection(
                Component.translatable("lizi_enchantments.grimoire.atlas.card.interact.title"),
                List.of(new ItemStack(Items.WATER_BUCKET), new ItemStack(Items.BONE_MEAL), new ItemStack(Items.SLIME_BALL), new ItemStack(Items.WIND_CHARGE)),
                Component.translatable("lizi_enchantments.grimoire.atlas.card.interact.desc"),
                0x70F3FF
        ));

        // 5. 通用机械（Mekanism）可选联动
        boolean mekLoaded = MekanismCompat.isMekanismLoaded();
        boolean mekActive = mekLoaded && LiziCompatConfig.isMekanismCompatEnabled();
        List<ItemStack> mekIcons = resolveMekanismPelletIcons();
        sections.add(new DetailSection(
                Component.translatable(mekLoaded
                        ? "lizi_enchantments.grimoire.atlas.card.mek.title_active"
                        : "lizi_enchantments.grimoire.atlas.card.mek.title_optional"),
                mekIcons,
                Component.translatable("lizi_enchantments.grimoire.atlas.card.mek.desc"),
                mekActive ? 0x72EFDD : 0x8B9BB4
        ));

        return sections;
    }

    private static List<ItemStack> resolveMekanismPelletIcons() {
        List<ItemStack> icons = new ArrayList<>(3);
        String[] ids = {"pellet_plutonium", "pellet_polonium", "pellet_antimatter"};
        for (String path : ids) {
            ResourceLocation rl = ResourceLocation.fromNamespaceAndPath("mekanism", path);
            BuiltInRegistries.ITEM.getOptional(rl).ifPresent(item -> icons.add(new ItemStack(item)));
        }
        if (icons.isEmpty()) {
            icons.add(new ItemStack(Items.AMETHYST_SHARD));
            icons.add(new ItemStack(Items.ECHO_SHARD));
        }
        return icons;
    }

    /**
     * 动态配置推演：实时读取当前生效配置，为本体附魔与指定等级生成 1~3 条精准参数摘要。
     */
    public static List<Component> buildDynamicStats(String sectionKey, int level) {
        List<Component> lines = new ArrayList<>();
        if (!LiziEnchantmentsConfig.isLoaded()) {
            return lines;
        }
        int lv = Math.max(1, level);
        switch (sectionKey) {
            case "auto_smelt" -> {
                lines.add(stat("lizi_enchantments.grimoire.stat.raw_only",
                        boolText(LiziEnchantmentsConfig.AUTO_SMELT_RAW_MATERIALS_ONLY.get())));
                lines.add(stat("lizi_enchantments.grimoire.stat.drop_xp",
                        boolText(LiziEnchantmentsConfig.AUTO_SMELT_DROP_XP.get())));
            }
            case "weightless" -> lines.add(stat("lizi_enchantments.grimoire.stat.duration_sec",
                    fmtSec(LiziEnchantmentsConfig.WEIGHTLESS_MAX_NO_GRAVITY_TICKS.get())));
            case "homing" -> {
                double range = LiziEnchantmentsConfig.HOMING_SEARCH_RANGE_BASE.get()
                        + (lv - 1) * LiziEnchantmentsConfig.HOMING_SEARCH_RANGE_PER_LEVEL.get();
                double turnRate = Mth.clamp(
                        LiziEnchantmentsConfig.HOMING_TURN_RATE_BASE.get()
                                + (lv - 1) * LiziEnchantmentsConfig.HOMING_TURN_RATE_PER_LEVEL.get(),
                        0.01D,
                        1.0D
                );
                lines.add(stat("lizi_enchantments.grimoire.stat.range_blocks", fmt1(range)));
                lines.add(stat("lizi_enchantments.grimoire.stat.turn_rate", fmtPct(turnRate)));
            }
            case "blade_throw" -> {
                double vel = LiziEnchantmentsConfig.BLADE_THROW_BASE_VELOCITY.get()
                        + (lv - 1) * LiziEnchantmentsConfig.BLADE_THROW_VELOCITY_PER_LEVEL.get();
                double ret = LiziEnchantmentsConfig.BLADE_THROW_RETURN_SPEED_BASE.get()
                        + (lv - 1) * LiziEnchantmentsConfig.BLADE_THROW_RETURN_SPEED_PER_LEVEL.get();
                lines.add(stat("lizi_enchantments.grimoire.stat.velocity", fmt2(vel)));
                lines.add(stat("lizi_enchantments.grimoire.stat.return_speed", fmt2(ret)));
            }
            case "rapid_breach" -> {
                int reduced = lv * LiziEnchantmentsConfig.RAPID_BREACH_TICKS_REDUCED_PER_LEVEL.get();
                lines.add(stat("lizi_enchantments.grimoire.stat.iframe_reduced",
                        reduced + " ticks (" + Math.min(100, reduced * 10) + "%)"));
            }
            case "payload_shot" -> {
                double velMult = 1.0D + (lv - 1) * LiziEnchantmentsConfig.PAYLOAD_SHOT_VELOCITY_BONUS_PER_LEVEL.get();
                double dmgMult = 1.0D + (lv - 1) * LiziEnchantmentsConfig.PAYLOAD_SHOT_DAMAGE_BONUS_PER_LEVEL.get();
                double capMult = 1.0D + (lv - 1) * LiziEnchantmentsConfig.PAYLOAD_SHOT_MAX_DAMAGE_BONUS_PER_LEVEL.get();
                double blockCap = LiziEnchantmentsConfig.PAYLOAD_SHOT_MAX_BLOCK_IMPACT_DAMAGE.get() * capMult;
                double itemCap = LiziEnchantmentsConfig.PAYLOAD_SHOT_MAX_ITEM_IMPACT_DAMAGE.get() * capMult;
                lines.add(stat("lizi_enchantments.grimoire.stat.speed_mult", fmtPct(velMult)));
                lines.add(stat("lizi_enchantments.grimoire.stat.damage_mult", fmtPct(dmgMult)));
                lines.add(stat("lizi_enchantments.grimoire.stat.payload_caps", fmt0(blockCap) + "/" + fmt0(itemCap)));
            }
            case "beheading" -> {
                double chance = Math.min(1.0D, LiziEnchantmentsConfig.BEHEADING_BASE_CHANCE.get()
                        + lv * LiziEnchantmentsConfig.BEHEADING_CHANCE_PER_LEVEL.get());
                lines.add(stat("lizi_enchantments.grimoire.stat.trigger_chance", fmtPct(chance)));
                lines.add(stat("lizi_enchantments.grimoire.stat.looting_bonus",
                        "+" + fmtPct(LiziEnchantmentsConfig.BEHEADING_LOOTING_BONUS_PER_LEVEL.get()) + "/Lv"));
            }
            case "armor_piercing" -> {
                double ratio = Math.min(LiziEnchantmentsConfig.ARMOR_PIERCING_MAX_RATIO.get(),
                        lv * LiziEnchantmentsConfig.ARMOR_PIERCING_RATIO_PER_LEVEL.get());
                lines.add(stat("lizi_enchantments.grimoire.stat.armor_ignore", fmtPct(ratio)));
            }
            case "execution" -> {
                double th = lv * LiziEnchantmentsConfig.EXECUTION_THRESHOLD_PER_LEVEL.get();
                lines.add(stat("lizi_enchantments.grimoire.stat.execute_hp", fmtPct(th)));
                lines.add(stat("lizi_enchantments.grimoire.stat.allow_bosses",
                        boolText(LiziEnchantmentsConfig.EXECUTION_ALLOW_BOSSES.get())));
            }
            case "lava_walker" -> {
                int r = LiziEnchantmentsConfig.LAVA_WALKER_BASE_RADIUS.get()
                        + lv * LiziEnchantmentsConfig.LAVA_WALKER_RADIUS_PER_LEVEL.get();
                lines.add(stat("lizi_enchantments.grimoire.stat.range_blocks", String.valueOf(r)));
            }
            case "sword_array" -> {
                int blades = LiziEnchantmentsConfig.SWORD_ARRAY_BLADES_BASE.get()
                        + lv * LiziEnchantmentsConfig.SWORD_ARRAY_BLADES_PER_LEVEL.get();
                int dur = LiziEnchantmentsConfig.SWORD_ARRAY_DURATION_BASE_TICKS.get()
                        + lv * LiziEnchantmentsConfig.SWORD_ARRAY_DURATION_PER_LEVEL_TICKS.get();
                lines.add(stat("lizi_enchantments.grimoire.stat.blade_count", String.valueOf(blades)));
                lines.add(stat("lizi_enchantments.grimoire.stat.duration_sec", fmtSec(dur)));
            }
            case "sword_immortal" -> {
                int blades = LiziEnchantmentsConfig.SWORD_IMMORTAL_BLADES_BASE.get()
                        + lv * LiziEnchantmentsConfig.SWORD_IMMORTAL_BLADES_PER_LEVEL.get();
                int dur = LiziEnchantmentsConfig.SWORD_IMMORTAL_DURATION_BASE_TICKS.get()
                        + lv * LiziEnchantmentsConfig.SWORD_IMMORTAL_DURATION_PER_LEVEL_TICKS.get();
                lines.add(stat("lizi_enchantments.grimoire.stat.blade_count", String.valueOf(blades)));
                lines.add(stat("lizi_enchantments.grimoire.stat.duration_sec", fmtSec(dur)));
            }
            case "pickaxe_throw" -> {
                double vel = LiziEnchantmentsConfig.PICKAXE_THROW_BASE_VELOCITY.get()
                        + (lv - 1) * LiziEnchantmentsConfig.PICKAXE_THROW_VELOCITY_PER_LEVEL.get();
                double ret = LiziEnchantmentsConfig.PICKAXE_THROW_RETURN_SPEED_BASE.get()
                        + (lv - 1) * LiziEnchantmentsConfig.PICKAXE_THROW_RETURN_SPEED_PER_LEVEL.get();
                lines.add(stat("lizi_enchantments.grimoire.stat.velocity", fmt2(vel)));
                lines.add(stat("lizi_enchantments.grimoire.stat.return_speed", fmt2(ret)));
            }
            case "parry" -> {
                int win = LiziEnchantmentsConfig.PARRY_BASE_WINDOW_TICKS.get()
                        + (lv - 1) * LiziEnchantmentsConfig.PARRY_WINDOW_TICKS_PER_LEVEL.get();
                double ref = LiziEnchantmentsConfig.PARRY_MELEE_REFLECT_DAMAGE_RATIO.get()
                        + (lv - 1) * LiziEnchantmentsConfig.PARRY_MELEE_REFLECT_PER_LEVEL.get();
                lines.add(stat("lizi_enchantments.grimoire.stat.parry_window", fmtSec(win)));
                lines.add(stat("lizi_enchantments.grimoire.stat.reflect_ratio", fmtPct(ref)));
            }
            case "transposition" -> {
                double range = LiziEnchantmentsConfig.TRANSPOSITION_BASE_MAX_RANGE.get()
                        + (lv - 1) * LiziEnchantmentsConfig.TRANSPOSITION_RANGE_PER_LEVEL.get();
                lines.add(stat("lizi_enchantments.grimoire.stat.range_blocks", fmt0(range)));
                lines.add(stat("lizi_enchantments.grimoire.stat.cooldown_sec",
                        fmtSec(LiziEnchantmentsConfig.TRANSPOSITION_COOLDOWN_TICKS.get())));
            }
            case "seismic_slam" -> {
                double r = LiziEnchantmentsConfig.SEISMIC_SLAM_BASE_RADIUS.get()
                        + (lv - 1) * LiziEnchantmentsConfig.SEISMIC_SLAM_RADIUS_PER_LEVEL.get();
                double fallRed = Math.min(0.85D, LiziEnchantmentsConfig.SEISMIC_SLAM_FALL_DAMAGE_REDUCTION_BASE.get()
                        + (lv - 1) * LiziEnchantmentsConfig.SEISMIC_SLAM_FALL_DAMAGE_REDUCTION_PER_LEVEL.get());
                double maxDmg = LiziEnchantmentsConfig.SEISMIC_SLAM_MAX_DAMAGE.get()
                        * (1.0D + (lv - 1) * LiziEnchantmentsConfig.SEISMIC_SLAM_MAX_DAMAGE_BONUS_PER_LEVEL.get());
                lines.add(stat("lizi_enchantments.grimoire.stat.range_blocks", fmt1(r)));
                lines.add(stat("lizi_enchantments.grimoire.stat.fall_reduce", fmtPct(fallRed)));
                lines.add(stat("lizi_enchantments.grimoire.stat.max_dmg", fmt1(maxDmg)));
            }
            case "discord" -> {
                int dur = LiziEnchantmentsConfig.DISCORD_DURATION_BASE_TICKS.get()
                        + (lv - 1) * LiziEnchantmentsConfig.DISCORD_DURATION_PER_LEVEL_TICKS.get();
                double r = LiziEnchantmentsConfig.DISCORD_SEARCH_RADIUS_BASE.get()
                        + (lv - 1) * LiziEnchantmentsConfig.DISCORD_SEARCH_RADIUS_PER_LEVEL.get();
                lines.add(stat("lizi_enchantments.grimoire.stat.duration_sec", fmtSec(dur)));
                lines.add(stat("lizi_enchantments.grimoire.stat.range_blocks", fmt0(r)));
            }
            case "home_run" -> {
                double spd = LiziEnchantmentsConfig.HOME_RUN_LAUNCH_SPEED_BASE.get()
                        + (lv - 1) * LiziEnchantmentsConfig.HOME_RUN_LAUNCH_SPEED_PER_LEVEL.get();
                double dmg = LiziEnchantmentsConfig.HOME_RUN_IMPACT_DAMAGE_BASE.get()
                        + (lv - 1) * LiziEnchantmentsConfig.HOME_RUN_IMPACT_DAMAGE_PER_LEVEL.get();
                lines.add(stat("lizi_enchantments.grimoire.stat.velocity", fmt2(spd)));
                lines.add(stat("lizi_enchantments.grimoire.stat.impact_dmg", fmt1(dmg)));
            }
            case "grappling" -> {
                double pull = LiziEnchantmentsConfig.GRAPPLING_PULL_SPEED_BASE.get()
                        + (lv - 1) * LiziEnchantmentsConfig.GRAPPLING_PULL_SPEED_PER_LEVEL.get();
                lines.add(stat("lizi_enchantments.grimoire.stat.velocity", fmt2(pull)));
                lines.add(stat("lizi_enchantments.grimoire.stat.cooldown_sec",
                        fmtSec(LiziEnchantmentsConfig.GRAPPLING_COOLDOWN_TICKS.get())));
            }
            case "ricochet" -> {
                int bounces = LiziEnchantmentsConfig.RICOCHET_BOUNCES_BASE.get()
                        + lv * LiziEnchantmentsConfig.RICOCHET_BOUNCES_PER_LEVEL.get();
                lines.add(stat("lizi_enchantments.grimoire.stat.bounces", String.valueOf(bounces)));
                lines.add(stat("lizi_enchantments.grimoire.stat.bounce_bonus",
                        "+" + fmtPct(LiziEnchantmentsConfig.RICOCHET_DAMAGE_BONUS_PER_BOUNCE.get())));
            }
            case "gravity_well" -> {
                int dur = LiziEnchantmentsConfig.GRAVITY_WELL_DURATION_BASE_TICKS.get()
                        + (lv - 1) * LiziEnchantmentsConfig.GRAVITY_WELL_DURATION_PER_LEVEL_TICKS.get();
                double r = LiziEnchantmentsConfig.GRAVITY_WELL_RADIUS_BASE.get()
                        + (lv - 1) * LiziEnchantmentsConfig.GRAVITY_WELL_RADIUS_PER_LEVEL.get();
                lines.add(stat("lizi_enchantments.grimoire.stat.duration_sec", fmtSec(dur)));
                lines.add(stat("lizi_enchantments.grimoire.stat.range_blocks", fmt1(r)));
            }
            case "slime_bounce" -> {
                double ret = Math.min(0.95D, LiziEnchantmentsConfig.SLIME_BOUNCE_RETENTION_BASE.get()
                        + (lv - 1) * LiziEnchantmentsConfig.SLIME_BOUNCE_RETENTION_PER_LEVEL.get());
                double boost = LiziEnchantmentsConfig.SLIME_BOUNCE_HORIZONTAL_BOOST_BASE.get()
                        + (lv - 1) * LiziEnchantmentsConfig.SLIME_BOUNCE_HORIZONTAL_BOOST_PER_LEVEL.get();
                lines.add(stat("lizi_enchantments.grimoire.stat.bounce_retain", fmtPct(ret)));
                lines.add(stat("lizi_enchantments.grimoire.stat.horiz_boost", fmt2(boost) + "x"));
            }
            case "bury_bonk" -> {
                int dur = LiziEnchantmentsConfig.BURY_BONK_DURATION_BASE_TICKS.get()
                        + (lv - 1) * LiziEnchantmentsConfig.BURY_BONK_DURATION_PER_LEVEL_TICKS.get();
                lines.add(stat("lizi_enchantments.grimoire.stat.duration_sec", fmtSec(dur)));
                lines.add(stat("lizi_enchantments.grimoire.stat.cooldown_sec",
                        fmtSec(LiziEnchantmentsConfig.BURY_BONK_COOLDOWN_TICKS.get())));
            }
            case "earth_wave" -> {
                int len = LiziEnchantmentsConfig.EARTH_WAVE_RANGE_BASE.get()
                        + (lv - 1) * LiziEnchantmentsConfig.EARTH_WAVE_RANGE_PER_LEVEL.get();
                double dmg = LiziEnchantmentsConfig.EARTH_WAVE_DAMAGE_BASE.get()
                        + (lv - 1) * LiziEnchantmentsConfig.EARTH_WAVE_DAMAGE_PER_LEVEL.get();
                lines.add(stat("lizi_enchantments.grimoire.stat.range_blocks", String.valueOf(len)));
                lines.add(stat("lizi_enchantments.grimoire.stat.impact_dmg", fmt1(dmg)));
            }
            case "boogie" -> {
                int dur = LiziEnchantmentsConfig.BOOGIE_DURATION_BASE_TICKS.get()
                        + (lv - 1) * LiziEnchantmentsConfig.BOOGIE_DURATION_PER_LEVEL_TICKS.get();
                lines.add(stat("lizi_enchantments.grimoire.stat.duration_sec", fmtSec(dur)));
                lines.add(stat("lizi_enchantments.grimoire.stat.allow_bosses",
                        boolText(LiziEnchantmentsConfig.BOOGIE_ALLOW_BOSSES.get())));
            }
            case "disarm" -> {
                double swordP = Math.min(1.0D, LiziEnchantmentsConfig.DISARM_SWORD_CHANCE_BASE.get()
                        + (lv - 1) * LiziEnchantmentsConfig.DISARM_SWORD_CHANCE_PER_LEVEL.get());
                double rodP = Math.min(1.0D, LiziEnchantmentsConfig.DISARM_ROD_CHANCE_BASE.get()
                        + (lv - 1) * LiziEnchantmentsConfig.DISARM_ROD_CHANCE_PER_LEVEL.get());
                lines.add(stat("lizi_enchantments.grimoire.stat.sword_chance", fmtPct(swordP)));
                lines.add(stat("lizi_enchantments.grimoire.stat.rod_chance", fmtPct(rodP)));
            }
            case "medusa_gaze" -> {
                double range = LiziEnchantmentsConfig.MEDUSA_GAZE_RANGE_BASE.get()
                        + (lv - 1) * LiziEnchantmentsConfig.MEDUSA_GAZE_RANGE_PER_LEVEL.get();
                int maxT = LiziEnchantmentsConfig.MEDUSA_GAZE_MAX_TARGETS_BASE.get()
                        + (lv - 1) * LiziEnchantmentsConfig.MEDUSA_GAZE_MAX_TARGETS_PER_LEVEL.get();
                lines.add(stat("lizi_enchantments.grimoire.stat.range_blocks", fmt0(range)));
                lines.add(stat("lizi_enchantments.grimoire.stat.max_targets", String.valueOf(maxT)));
            }
            default -> {
            }
        }
        return lines;
    }

    private static Component stat(String key, Object value) {
        return Component.translatable(key, value);
    }

    private static Component boolText(boolean v) {
        return Component.translatable(v ? "lizi_enchantments.grimoire.bool.yes" : "lizi_enchantments.grimoire.bool.no");
    }

    private static String fmtSec(int ticks) {
        return String.format(Locale.ROOT, "%.1fs", ticks / 20.0F);
    }

    private static String fmt0(double v) {
        return String.format(Locale.ROOT, "%.0f", v);
    }

    private static String fmt1(double v) {
        return String.format(Locale.ROOT, "%.1f", v);
    }

    private static String fmt2(double v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }

    private static String fmtPct(double v) {
        return String.format(Locale.ROOT, "%.0f%%", v * 100.0D);
    }
}
