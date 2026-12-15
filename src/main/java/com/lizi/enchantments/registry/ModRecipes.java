package com.lizi.enchantments.registry;

import com.lizi.enchantments.LiziEnchantments;
import com.lizi.enchantments.recipe.InscriptionRecipe;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 自定义配方类型与序列化器注册表（秘传铭刻配方 {@code lizi_enchantments:inscription}）。
 */
public final class ModRecipes {
    public static final DeferredRegister<RecipeType<?>> RECIPE_TYPES =
            DeferredRegister.create(Registries.RECIPE_TYPE, LiziEnchantments.MOD_ID);

    public static final DeferredRegister<RecipeSerializer<?>> RECIPE_SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, LiziEnchantments.MOD_ID);

    public static final Supplier<RecipeType<InscriptionRecipe>> INSCRIPTION_TYPE =
            RECIPE_TYPES.register("inscription", () -> RecipeType.simple(
                    ResourceLocation.fromNamespaceAndPath(LiziEnchantments.MOD_ID, "inscription")
            ));

    public static final Supplier<RecipeSerializer<InscriptionRecipe>> INSCRIPTION_SERIALIZER =
            RECIPE_SERIALIZERS.register("inscription", InscriptionRecipe.Serializer::new);

    private ModRecipes() {
    }
}
