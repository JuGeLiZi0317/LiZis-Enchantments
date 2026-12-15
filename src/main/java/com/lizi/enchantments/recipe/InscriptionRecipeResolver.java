package com.lizi.enchantments.recipe;

import com.lizi.enchantments.LiziEnchantments;
import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.registry.ModRecipes;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.crafting.SizedIngredient;

/**
 * 秘传铭刻配方统一解析器（双端共享，零客户端类引用）。
 * <p>
 * 供 {@code SurvivalInscriptionMenu}、{@code SurvivalInscriptionScreen}、服务端 C2S 处理器以及
 * 《栗子的附魔典》统一调用，确保客户端预览与服务端扣料 100% 一致。
 * <p>
 * 解析优先级：
 * <ol>
 *     <li><b>黑名单拦截</b>：属于 {@code #minecraft:curse} 或 {@code #lizi_enchantments:inscription_blacklist} 的附魔一律拒绝；</li>
 *     <li><b>显式 JSON 配方优先</b>：读取 {@code lizi_enchantments:inscription} 数据包配方；
 *         若目标为 {@code minecraft:} 附魔且 {@code allowVanillaInscription == false}，则隐藏并拒绝；</li>
 *     <li><b>第三方动态兜底</b>：无显式配方、命名空间既非 {@code minecraft} 也非 {@code lizi_*}、
 *         且 {@code enableFallbackForOtherMods == true} 时，按附魔类型自动推导触媒与密卷。</li>
 * </ol>
 */
public final class InscriptionRecipeResolver {

    /**
     * 禁止铭刻的附魔黑名单标签（默认包含 {@code #minecraft:curse}，可供整合包数据包扩展）。
     */
    public static final TagKey<Enchantment> INSCRIPTION_BLACKLIST = TagKey.create(
            Registries.ENCHANTMENT,
            ResourceLocation.fromNamespaceAndPath(LiziEnchantments.MOD_ID, "inscription_blacklist")
    );

    private static final int FALLBACK_XP_COMMON = 5;
    private static final int FALLBACK_XP_TREASURE = 8;

    private InscriptionRecipeResolver() {
    }

    /**
     * 判断附魔是否命中铭刻黑名单（包含所有原版与模组诅咒类附魔）。
     */
    public static boolean isBlacklisted(Holder<Enchantment> holder) {
        return holder == null || holder.is(EnchantmentTags.CURSE) || holder.is(INSCRIPTION_BLACKLIST);
    }

    /**
     * 解析指定附魔 ID 的有效铭刻配方（遵循黑名单、原版开关与第三方动态兜底）。
     */
    public static Optional<InscriptionRecipe> resolveForInscribe(Level level, ResourceLocation enchantmentId) {
        if (level == null || enchantmentId == null) {
            return Optional.empty();
        }
        Optional<Registry<Enchantment>> regOpt = level.registryAccess().registry(Registries.ENCHANTMENT);
        if (regOpt.isEmpty()) {
            return Optional.empty();
        }
        ResourceKey<Enchantment> key = ResourceKey.create(Registries.ENCHANTMENT, enchantmentId);
        Optional<Holder.Reference<Enchantment>> holderOpt = regOpt.get().getHolder(key);
        if (holderOpt.isEmpty()) {
            return Optional.empty();
        }
        return resolveForInscribe(level.getRecipeManager(), holderOpt.get());
    }

    /**
     * 解析指定附魔 {@link Holder} 的有效铭刻配方。
     */
    public static Optional<InscriptionRecipe> resolveForInscribe(
            RecipeManager recipeManager,
            Holder<Enchantment> holder
    ) {
        if (recipeManager == null || holder == null || isBlacklisted(holder)) {
            return Optional.empty();
        }
        ResourceLocation id = holder.unwrapKey().map(ResourceKey::location).orElse(null);
        if (id == null) {
            return Optional.empty();
        }
        InscriptionRecipe explicit = InscriptionRecipe.findForEnchantment(recipeManager, id).orElse(null);
        return resolveWithExplicit(id, holder, explicit).map(ResolvedEntry::recipe);
    }

    /**
     * 升阶页签专用配方解析：复用统一解析器获取特性材料；若无有效配方则返回 {@link Optional#empty()}，
     * 由调用方自动回退为“仅需密卷 + 青金石”的通用升阶逻辑。
     */
    public static Optional<InscriptionRecipe> resolveForUpgrade(Level level, Holder<Enchantment> holder) {
        if (level == null || holder == null) {
            return Optional.empty();
        }
        return resolveForInscribe(level.getRecipeManager(), holder);
    }

    /**
     * 枚举当前世界中全部可在「铭刻」页签展示和执行的附魔配方（O(N) 预索引，避免重复扫描 RecipeManager）。
     */
    public static List<ResolvedEntry> resolveAllAvailable(Level level) {
        if (level == null) {
            return List.of();
        }
        Optional<Registry<Enchantment>> regOpt = level.registryAccess().registry(Registries.ENCHANTMENT);
        if (regOpt.isEmpty()) {
            return List.of();
        }
        Map<ResourceLocation, InscriptionRecipe> explicitMap = buildExplicitRecipeMap(level.getRecipeManager());
        List<ResolvedEntry> result = new ArrayList<>();
        regOpt.get().holders().forEach(holder -> {
            if (isBlacklisted(holder)) {
                return;
            }
            ResourceLocation id = holder.key().location();
            InscriptionRecipe explicit = explicitMap.get(id);
            resolveWithExplicit(id, holder, explicit).ifPresent(result::add);
        });
        return result;
    }

    private static Map<ResourceLocation, InscriptionRecipe> buildExplicitRecipeMap(RecipeManager manager) {
        List<RecipeHolder<InscriptionRecipe>> holders = manager.getAllRecipesFor(ModRecipes.INSCRIPTION_TYPE.get());
        Map<ResourceLocation, InscriptionRecipe> map = new HashMap<>(holders.size() * 2);
        for (RecipeHolder<InscriptionRecipe> rh : holders) {
            map.putIfAbsent(rh.value().enchantmentId(), rh.value());
        }
        return map;
    }

    private static Optional<ResolvedEntry> resolveWithExplicit(
            ResourceLocation id,
            Holder<Enchantment> holder,
            InscriptionRecipe explicit
    ) {
        String namespace = id.getNamespace();
        boolean isVanilla = "minecraft".equals(namespace);

        if (explicit != null) {
            if (isVanilla && !LiziEnchantmentsConfig.isVanillaInscriptionAllowed()) {
                return Optional.empty();
            }
            return Optional.of(new ResolvedEntry(explicit, holder, false));
        }

        // 第三方动态兜底：仅当无显式配方、非 minecraft / lizi_* 命名空间且配置显式开启时生效
        if (isVanilla || namespace.startsWith("lizi_") || !LiziEnchantmentsConfig.isFallbackForOtherModsEnabled()) {
            return Optional.empty();
        }
        InscriptionRecipe fallback = buildThirdPartyFallbackRecipe(id, holder);
        return Optional.of(new ResolvedEntry(fallback, holder, true));
    }

    /**
     * 为无显式配方的第三方模组附魔生成确定性兜底配方。
     * <p>
     * 通过 NeoForge 1.21.1 非废弃的 {@link ItemStack#supportsEnchantment(Holder)} 探测适用装备大类，
     * 避免调用已废弃的 {@code Enchantment#getSupportedItems()}。
     */
    private static InscriptionRecipe buildThirdPartyFallbackRecipe(ResourceLocation id, Holder<Enchantment> holder) {
        boolean treasure = holder.is(EnchantmentTags.TREASURE) || !holder.is(EnchantmentTags.IN_ENCHANTING_TABLE);
        int xpCost = treasure ? FALLBACK_XP_TREASURE : FALLBACK_XP_COMMON;
        FallbackCategory category = classifyEnchantmentCategory(holder);

        List<SizedIngredient> materials = switch (category) {
            case WEAPON -> treasure
                    ? List.of(SizedIngredient.of(Items.BLAZE_POWDER, 2), SizedIngredient.of(Items.DIAMOND, 1))
                    : List.of(SizedIngredient.of(Items.BLAZE_POWDER, 2), SizedIngredient.of(Items.IRON_INGOT, 4));
            case RANGED -> treasure
                    ? List.of(SizedIngredient.of(Items.FEATHER, 4), SizedIngredient.of(Items.ENDER_PEARL, 2))
                    : List.of(SizedIngredient.of(Items.FEATHER, 4), SizedIngredient.of(Items.COPPER_INGOT, 4));
            case ARMOR -> treasure
                    ? List.of(SizedIngredient.of(Items.AMETHYST_SHARD, 4), SizedIngredient.of(Items.PHANTOM_MEMBRANE, 2))
                    : List.of(SizedIngredient.of(Items.AMETHYST_SHARD, 4), SizedIngredient.of(Items.IRON_INGOT, 4));
            case TOOL -> treasure
                    ? List.of(SizedIngredient.of(Items.REDSTONE, 4), SizedIngredient.of(Items.DIAMOND, 1))
                    : List.of(SizedIngredient.of(Items.REDSTONE, 4), SizedIngredient.of(Items.GOLD_INGOT, 2));
            case GENERAL -> treasure
                    ? List.of(SizedIngredient.of(Items.AMETHYST_SHARD, 4), SizedIngredient.of(Items.DIAMOND, 1))
                    : List.of(SizedIngredient.of(Items.AMETHYST_SHARD, 4), SizedIngredient.of(Items.EMERALD, 2));
        };

        return new InscriptionRecipe(id, treasure, materials, xpCost);
    }

    private static FallbackCategory classifyEnchantmentCategory(Holder<Enchantment> holder) {
        boolean weapon = supportsAny(holder, ProbeStacks.WEAPONS);
        boolean ranged = supportsAny(holder, ProbeStacks.RANGED);
        boolean armor = supportsAny(holder, ProbeStacks.ARMOR);
        boolean tool = supportsAny(holder, ProbeStacks.TOOLS);

        int matchedCount = (weapon ? 1 : 0) + (ranged ? 1 : 0) + (armor ? 1 : 0) + (tool ? 1 : 0);
        // 覆盖三大类及以上的通用魔咒（如耐久/经验修补类）或完全未命中代表物时，归入通用类
        if (matchedCount >= 3 || matchedCount == 0) {
            return FallbackCategory.GENERAL;
        }
        if (weapon) {
            return FallbackCategory.WEAPON;
        }
        if (ranged) {
            return FallbackCategory.RANGED;
        }
        if (armor) {
            return FallbackCategory.ARMOR;
        }
        return FallbackCategory.TOOL;
    }

    private static boolean supportsAny(Holder<Enchantment> holder, ItemStack[] probes) {
        for (ItemStack probe : probes) {
            if (probe.supportsEnchantment(holder)) {
                return true;
            }
        }
        return false;
    }

    private enum FallbackCategory {
        WEAPON,
        RANGED,
        ARMOR,
        TOOL,
        GENERAL
    }

    /**
     * 延迟初始化的代表物品探测堆（仅在首次触发第三方兜底时实例化，避免注册阶段过早引用物品）。
     */
    private static final class ProbeStacks {
        static final ItemStack[] WEAPONS = {
                new ItemStack(Items.DIAMOND_SWORD),
                new ItemStack(Items.DIAMOND_AXE),
                new ItemStack(Items.MACE)
        };
        static final ItemStack[] RANGED = {
                new ItemStack(Items.BOW),
                new ItemStack(Items.CROSSBOW),
                new ItemStack(Items.TRIDENT)
        };
        static final ItemStack[] ARMOR = {
                new ItemStack(Items.DIAMOND_HELMET),
                new ItemStack(Items.DIAMOND_CHESTPLATE),
                new ItemStack(Items.DIAMOND_LEGGINGS),
                new ItemStack(Items.DIAMOND_BOOTS),
                new ItemStack(Items.SHIELD)
        };
        static final ItemStack[] TOOLS = {
                new ItemStack(Items.DIAMOND_PICKAXE),
                new ItemStack(Items.DIAMOND_SHOVEL),
                new ItemStack(Items.DIAMOND_HOE),
                new ItemStack(Items.FISHING_ROD),
                new ItemStack(Items.SHEARS)
        };
    }

    /**
     * 单条已解析的铭刻条目（附带是否为第三方动态兜底标记）。
     */
    public record ResolvedEntry(
            InscriptionRecipe recipe,
            Holder<Enchantment> holder,
            boolean fallback
    ) {
    }
}
