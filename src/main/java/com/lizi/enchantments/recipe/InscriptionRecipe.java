package com.lizi.enchantments.recipe;

import com.lizi.enchantments.registry.ModItems;
import com.lizi.enchantments.registry.ModRecipes;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.crafting.SizedIngredient;

/**
 * 秘传铭刻台数据驱动配方（{@code lizi_enchantments:inscription}）。
 * <p>
 * 既用于生存模式「铭刻」页签觉醒 I 级附魔，也用于「升阶」页签提供特性材料清单，
 * 并自动同步至客户端供《栗子的附魔典》渲染触媒配方卡片。
 */
public record InscriptionRecipe(
        ResourceLocation enchantmentId,
        boolean treasure,
        List<SizedIngredient> materials,
        int xpCost
) implements Recipe<InscriptionRecipeInput> {

    public InscriptionRecipe {
        materials = List.copyOf(materials);
        xpCost = Math.max(0, xpCost);
    }

    public ResourceKey<Enchantment> enchantmentKey() {
        return ResourceKey.create(Registries.ENCHANTMENT, this.enchantmentId);
    }

    /**
     * 获取该配方需要消耗的密卷物品（宝藏级需要珍宝密卷，否则为普通密卷）。
     */
    public Item getRequiredScrollItem() {
        return this.treasure ? ModItems.TREASURE_SCROLL.get() : ModItems.COMMON_SCROLL.get();
    }

    /**
     * 按附魔注册 ID 查询对应铭刻配方（供双端逻辑与附魔典展示共用）。
     */
    public static Optional<InscriptionRecipe> findForEnchantment(RecipeManager manager, ResourceLocation enchantmentId) {
        if (manager == null || enchantmentId == null) {
            return Optional.empty();
        }
        for (RecipeHolder<InscriptionRecipe> holder : manager.getAllRecipesFor(ModRecipes.INSCRIPTION_TYPE.get())) {
            if (holder.value().enchantmentId().equals(enchantmentId)) {
                return Optional.of(holder.value());
            }
        }
        return Optional.empty();
    }

    /**
     * 获取当前已加载的全部铭刻配方列表。
     */
    public static List<InscriptionRecipe> getAllRecipes(RecipeManager manager) {
        if (manager == null) {
            return List.of();
        }
        List<RecipeHolder<InscriptionRecipe>> holders = manager.getAllRecipesFor(ModRecipes.INSCRIPTION_TYPE.get());
        List<InscriptionRecipe> list = new ArrayList<>(holders.size());
        for (RecipeHolder<InscriptionRecipe> holder : holders) {
            list.add(holder.value());
        }
        return list;
    }

    @Override
    public boolean matches(InscriptionRecipeInput input, Level level) {
        if (!input.scroll().is(this.getRequiredScrollItem()) || input.scroll().getCount() < 1) {
            return false;
        }
        if (this.materials.isEmpty()) {
            return true;
        }
        if (this.materials.size() == 1) {
            SizedIngredient req = this.materials.get(0);
            return req.test(input.materialA()) || req.test(input.materialB());
        }
        SizedIngredient req0 = this.materials.get(0);
        SizedIngredient req1 = this.materials.get(1);
        return (req0.test(input.materialA()) && req1.test(input.materialB()))
                || (req0.test(input.materialB()) && req1.test(input.materialA()));
    }

    @Override
    public ItemStack assemble(InscriptionRecipeInput input, HolderLookup.Provider registries) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean canCraftInDimensions(int width, int height) {
        return true;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return new ItemStack(this.getRequiredScrollItem());
    }

    @Override
    public NonNullList<Ingredient> getIngredients() {
        NonNullList<Ingredient> list = NonNullList.create();
        list.add(Ingredient.of(this.getRequiredScrollItem()));
        for (SizedIngredient mat : this.materials) {
            list.add(mat.ingredient());
        }
        return list;
    }

    @Override
    public boolean isSpecial() {
        return true;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return ModRecipes.INSCRIPTION_SERIALIZER.get();
    }

    @Override
    public RecipeType<?> getType() {
        return ModRecipes.INSCRIPTION_TYPE.get();
    }

    public static final class Serializer implements RecipeSerializer<InscriptionRecipe> {
        public static final MapCodec<InscriptionRecipe> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                ResourceLocation.CODEC.fieldOf("enchantment").forGetter(InscriptionRecipe::enchantmentId),
                Codec.BOOL.optionalFieldOf("treasure", false).forGetter(InscriptionRecipe::treasure),
                SizedIngredient.FLAT_CODEC.listOf(0, 2).optionalFieldOf("materials", List.of()).forGetter(InscriptionRecipe::materials),
                ExtraCodecs.NON_NEGATIVE_INT.optionalFieldOf("xp_cost", 5).forGetter(InscriptionRecipe::xpCost)
        ).apply(instance, InscriptionRecipe::new));

        public static final StreamCodec<RegistryFriendlyByteBuf, InscriptionRecipe> STREAM_CODEC = StreamCodec.composite(
                ResourceLocation.STREAM_CODEC,
                InscriptionRecipe::enchantmentId,
                ByteBufCodecs.BOOL,
                InscriptionRecipe::treasure,
                SizedIngredient.STREAM_CODEC.apply(ByteBufCodecs.list(2)),
                InscriptionRecipe::materials,
                ByteBufCodecs.VAR_INT,
                InscriptionRecipe::xpCost,
                InscriptionRecipe::new
        );

        @Override
        public MapCodec<InscriptionRecipe> codec() {
            return CODEC;
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, InscriptionRecipe> streamCodec() {
            return STREAM_CODEC;
        }
    }
}
