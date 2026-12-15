package com.lizi.enchantments.recipe;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeInput;

/**
 * 秘传铭刻台配方查询用的轻量 {@link RecipeInput}。
 */
public record InscriptionRecipeInput(ItemStack scroll, ItemStack materialA, ItemStack materialB) implements RecipeInput {
    public static final InscriptionRecipeInput EMPTY =
            new InscriptionRecipeInput(ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY);

    @Override
    public ItemStack getItem(int index) {
        return switch (index) {
            case 0 -> this.scroll;
            case 1 -> this.materialA;
            case 2 -> this.materialB;
            default -> ItemStack.EMPTY;
        };
    }

    @Override
    public int size() {
        return 3;
    }
}
