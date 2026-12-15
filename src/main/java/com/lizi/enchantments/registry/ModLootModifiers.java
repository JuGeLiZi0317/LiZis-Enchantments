package com.lizi.enchantments.registry;

import com.lizi.enchantments.LiziEnchantments;
import com.lizi.enchantments.loot.AutoSmeltLootModifier;
import com.lizi.enchantments.loot.FishingTreasureLootModifier;
import com.lizi.enchantments.loot.ScrollChestLootModifier;
import com.mojang.serialization.MapCodec;
import java.util.function.Supplier;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * 全局战利品修改器（GLM）序列化器注册表。
 */
public final class ModLootModifiers {
    public static final DeferredRegister<MapCodec<? extends IGlobalLootModifier>> LOOT_MODIFIER_SERIALIZERS =
            DeferredRegister.create(NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, LiziEnchantments.MOD_ID);

    public static final Supplier<MapCodec<AutoSmeltLootModifier>> AUTO_SMELT =
            LOOT_MODIFIER_SERIALIZERS.register("auto_smelt", () -> AutoSmeltLootModifier.CODEC);

    public static final Supplier<MapCodec<FishingTreasureLootModifier>> FISHING_TREASURE_ENCHANT =
            LOOT_MODIFIER_SERIALIZERS.register("fishing_treasure_enchant", () -> FishingTreasureLootModifier.CODEC);

    public static final Supplier<MapCodec<ScrollChestLootModifier>> SCROLL_CHEST_LOOT =
            LOOT_MODIFIER_SERIALIZERS.register("scroll_chest_loot", () -> ScrollChestLootModifier.CODEC);

    private ModLootModifiers() {
    }
}
