package com.lizi.enchantments.loot;

import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.registry.ModEnchantments;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;

/**
 * 自动冶炼（lizi_enchantments:auto_smelt）全局战利品修改器。
 * 破坏方块时检查挖掘工具附魔，通过 RecipeType.SMELTING 将掉落物替换为熔炼成品（保留数量，天然兼容时运），
 * 并按配置决定是否在破坏点生成冶炼经验球。
 */
public final class AutoSmeltLootModifier extends LootModifier {
    public static final MapCodec<AutoSmeltLootModifier> CODEC = RecordCodecBuilder.mapCodec(inst ->
            LootModifier.codecStart(inst).apply(inst, AutoSmeltLootModifier::new)
    );

    public AutoSmeltLootModifier(LootItemCondition[] conditionsIn) {
        super(conditionsIn);
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> generatedLoot, LootContext context) {
        if (!LiziEnchantmentsConfig.AUTO_SMELT.isEnabled()) {
            return generatedLoot;
        }
        // 仅处理方块破坏战利品，避免影响生物击杀或其他非挖掘战利品表
        if (!context.hasParam(LootContextParams.BLOCK_STATE) || !context.hasParam(LootContextParams.TOOL)) {
            return generatedLoot;
        }

        ItemStack tool = context.getParam(LootContextParams.TOOL);
        if (ModEnchantments.getEnchantmentLevel(tool, ModEnchantments.AUTO_SMELT) <= 0) {
            return generatedLoot;
        }

        ServerLevel level = context.getLevel();
        boolean rawMaterialsOnly = LiziEnchantmentsConfig.AUTO_SMELT_RAW_MATERIALS_ONLY.get();
        boolean dropXp = LiziEnchantmentsConfig.AUTO_SMELT_DROP_XP.get();
        List<? extends String> blacklistConfig = LiziEnchantmentsConfig.AUTO_SMELT_BLACKLISTED_ITEMS.get();
        Set<String> blacklist = blacklistConfig.isEmpty() ? Set.of() : new HashSet<>(blacklistConfig);

        ObjectArrayList<ItemStack> modifiedLoot = new ObjectArrayList<>(generatedLoot.size());
        float totalXp = 0.0F;
        boolean anySmelted = false;

        for (ItemStack drop : generatedLoot) {
            if (drop.isEmpty()) {
                modifiedLoot.add(drop);
                continue;
            }

            if (!blacklist.isEmpty()) {
                ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(drop.getItem());
                if (blacklist.contains(itemId.toString())) {
                    modifiedLoot.add(drop);
                    continue;
                }
            }

            if (rawMaterialsOnly && !drop.is(Tags.Items.RAW_MATERIALS)) {
                modifiedLoot.add(drop);
                continue;
            }

            SingleRecipeInput recipeInput = new SingleRecipeInput(drop);
            Optional<RecipeHolder<SmeltingRecipe>> recipeHolder =
                    level.getRecipeManager().getRecipeFor(RecipeType.SMELTING, recipeInput, level);

            if (recipeHolder.isEmpty()) {
                modifiedLoot.add(drop);
                continue;
            }

            SmeltingRecipe recipe = recipeHolder.get().value();
            ItemStack smeltedTemplate = recipe.assemble(recipeInput, level.registryAccess());
            if (smeltedTemplate.isEmpty()) {
                modifiedLoot.add(drop);
                continue;
            }

            // 保留原始掉落数量（兼容时运等多倍掉落），并按最大堆叠数安全拆分为合法堆叠
            int totalCount = smeltedTemplate.getCount() * drop.getCount();
            int maxStack = Math.max(1, smeltedTemplate.getMaxStackSize());
            while (totalCount > 0) {
                int split = Math.min(totalCount, maxStack);
                ItemStack output = smeltedTemplate.copy();
                output.setCount(split);
                modifiedLoot.add(output);
                totalCount -= split;
            }

            if (dropXp) {
                totalXp += recipe.getExperience() * drop.getCount();
            }
            anySmelted = true;
        }

        if (anySmelted && dropXp && totalXp > 0.0F) {
            int xpAmount = Mth.floor(totalXp);
            float fraction = Mth.frac(totalXp);
            if (fraction > 0.0F && context.getRandom().nextFloat() < fraction) {
                xpAmount++;
            }
            if (xpAmount > 0) {
                Vec3 origin = resolveDropOrigin(context);
                if (origin != null) {
                    ExperienceOrb.award(level, origin, xpAmount);
                }
            }
        }

        return anySmelted ? modifiedLoot : generatedLoot;
    }

    private static Vec3 resolveDropOrigin(LootContext context) {
        if (context.hasParam(LootContextParams.ORIGIN)) {
            return context.getParam(LootContextParams.ORIGIN);
        }
        if (context.hasParam(LootContextParams.THIS_ENTITY)) {
            Entity entity = context.getParam(LootContextParams.THIS_ENTITY);
            return entity.position();
        }
        return null;
    }

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }
}
