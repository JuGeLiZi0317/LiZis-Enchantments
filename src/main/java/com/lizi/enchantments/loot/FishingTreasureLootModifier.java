package com.lizi.enchantments.loot;

import com.lizi.enchantments.api.LiziEnchantmentApi;
import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.registry.ModEnchantments;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;

/**
 * 钓鱼宝藏轻量兜底 GLM（作用于 minecraft:gameplay/fishing/treasure）。
 * 仅当某个附魔关闭了 allowLootAndFishing、且显式开启 allowFishingOnly 与 enabled 时生效，
 * 在钓起附魔书时按合理概率替换为该附魔的附魔书，实现“仅钓鱼可获取、箱子战利品不出”的精细控制。
 */
public final class FishingTreasureLootModifier extends LootModifier {
    public static final MapCodec<FishingTreasureLootModifier> CODEC = RecordCodecBuilder.mapCodec(inst ->
            LootModifier.codecStart(inst).apply(inst, FishingTreasureLootModifier::new)
    );

    public FishingTreasureLootModifier(LootItemCondition[] conditionsIn) {
        super(conditionsIn);
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> generatedLoot, LootContext context) {
        List<ResourceKey<Enchantment>> fishingOnlyKeys = collectFishingOnlyEnchantments();
        if (fishingOnlyKeys.isEmpty() || generatedLoot.isEmpty()) {
            return generatedLoot;
        }

        Registry<Enchantment> enchantmentRegistry =
                context.getLevel().registryAccess().registryOrThrow(Registries.ENCHANTMENT);
        RandomSource random = context.getRandom();
        double replaceChance = Math.min(0.45D, 0.15D * fishingOnlyKeys.size());

        for (int i = 0; i < generatedLoot.size(); i++) {
            ItemStack stack = generatedLoot.get(i);
            if (!stack.is(Items.ENCHANTED_BOOK)) {
                continue;
            }
            if (random.nextDouble() >= replaceChance) {
                continue;
            }

            ResourceKey<Enchantment> pickedKey = fishingOnlyKeys.get(random.nextInt(fishingOnlyKeys.size()));
            Optional<Holder.Reference<Enchantment>> holderOpt = enchantmentRegistry.getHolder(pickedKey);
            if (holderOpt.isEmpty()) {
                continue;
            }

            Holder<Enchantment> holder = holderOpt.get();
            int maxLevel = Math.max(1, holder.value().getMaxLevel());
            int level = 1 + random.nextInt(maxLevel);
            generatedLoot.set(i, EnchantedBookItem.createForEnchantment(new EnchantmentInstance(holder, level)));
        }

        return generatedLoot;
    }

    private static List<ResourceKey<Enchantment>> collectFishingOnlyEnchantments() {
        List<ResourceKey<Enchantment>> keys = new ArrayList<>(10);
        if (LiziEnchantmentsConfig.AUTO_SMELT.isFishingOnlyFallback()) {
            keys.add(ModEnchantments.AUTO_SMELT);
        }
        if (LiziEnchantmentsConfig.WEIGHTLESS.isFishingOnlyFallback()) {
            keys.add(ModEnchantments.WEIGHTLESS);
        }
        if (LiziEnchantmentsConfig.HOMING.isFishingOnlyFallback()) {
            keys.add(ModEnchantments.HOMING);
        }
        if (LiziEnchantmentsConfig.BLADE_THROW.isFishingOnlyFallback()) {
            keys.add(ModEnchantments.BLADE_THROW);
        }
        if (LiziEnchantmentsConfig.RAPID_BREACH.isFishingOnlyFallback()) {
            keys.add(ModEnchantments.RAPID_BREACH);
        }
        if (LiziEnchantmentsConfig.PAYLOAD_SHOT.isFishingOnlyFallback()) {
            keys.add(ModEnchantments.PAYLOAD_SHOT);
        }
        if (LiziEnchantmentsConfig.BEHEADING.isFishingOnlyFallback()) {
            keys.add(ModEnchantments.BEHEADING);
        }
        if (LiziEnchantmentsConfig.ARMOR_PIERCING.isFishingOnlyFallback()) {
            keys.add(ModEnchantments.ARMOR_PIERCING);
        }
        if (LiziEnchantmentsConfig.EXECUTION.isFishingOnlyFallback()) {
            keys.add(ModEnchantments.EXECUTION);
        }
        if (LiziEnchantmentsConfig.LAVA_WALKER.isFishingOnlyFallback()) {
            keys.add(ModEnchantments.LAVA_WALKER);
        }
        if (LiziEnchantmentsConfig.SWORD_ARRAY.isFishingOnlyFallback()) {
            keys.add(ModEnchantments.SWORD_ARRAY);
        }
        if (LiziEnchantmentsConfig.SWORD_IMMORTAL.isFishingOnlyFallback()) {
            keys.add(ModEnchantments.SWORD_IMMORTAL);
        }
        if (LiziEnchantmentsConfig.PICKAXE_THROW.isFishingOnlyFallback()) {
            keys.add(ModEnchantments.PICKAXE_THROW);
        }
        if (LiziEnchantmentsConfig.PARRY.isFishingOnlyFallback()) {
            keys.add(ModEnchantments.PARRY);
        }
        if (LiziEnchantmentsConfig.TRANSPOSITION.isFishingOnlyFallback()) {
            keys.add(ModEnchantments.TRANSPOSITION);
        }
        if (LiziEnchantmentsConfig.SEISMIC_SLAM.isFishingOnlyFallback()) {
            keys.add(ModEnchantments.SEISMIC_SLAM);
        }
        if (LiziEnchantmentsConfig.DISCORD.isFishingOnlyFallback()) {
            keys.add(ModEnchantments.DISCORD);
        }
        if (LiziEnchantmentsConfig.HOME_RUN.isFishingOnlyFallback()) {
            keys.add(ModEnchantments.HOME_RUN);
        }
        if (LiziEnchantmentsConfig.GRAPPLING.isFishingOnlyFallback()) {
            keys.add(ModEnchantments.GRAPPLING);
        }
        if (LiziEnchantmentsConfig.RICOCHET.isFishingOnlyFallback()) {
            keys.add(ModEnchantments.RICOCHET);
        }
        if (LiziEnchantmentsConfig.GRAVITY_WELL.isFishingOnlyFallback()) {
            keys.add(ModEnchantments.GRAVITY_WELL);
        }
        if (LiziEnchantmentsConfig.SLIME_BOUNCE.isFishingOnlyFallback()) {
            keys.add(ModEnchantments.SLIME_BOUNCE);
        }
        if (LiziEnchantmentsConfig.BURY_BONK.isFishingOnlyFallback()) {
            keys.add(ModEnchantments.BURY_BONK);
        }
        if (LiziEnchantmentsConfig.EARTH_WAVE.isFishingOnlyFallback()) {
            keys.add(ModEnchantments.EARTH_WAVE);
        }
        if (LiziEnchantmentsConfig.BOOGIE.isFishingOnlyFallback()) {
            keys.add(ModEnchantments.BOOGIE);
        }
        if (LiziEnchantmentsConfig.DISARM.isFishingOnlyFallback()) {
            keys.add(ModEnchantments.DISARM);
        }
        if (LiziEnchantmentsConfig.MEDUSA_GAZE.isFishingOnlyFallback()) {
            keys.add(ModEnchantments.MEDUSA_GAZE);
        }
        for (LiziEnchantmentApi.EnchantmentTagEntry external : LiziEnchantmentApi.getRegisteredEntries()) {
            if (external.isFishingOnlyFallback() && !keys.contains(external.key())) {
                keys.add(external.key());
            }
        }
        return keys;
    }

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }
}
