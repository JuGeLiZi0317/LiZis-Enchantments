package com.lizi.enchantments.item;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * 秘传铭刻台专用密卷触媒（普通密卷 / 珍宝密卷）。
 * 珍宝密卷自带附魔微光（{@code isFoil = true}），用于觉醒宝藏级魔咒与执行终极灌注。
 */
public class InscriptionScrollItem extends Item {
    private final boolean treasure;

    public InscriptionScrollItem(Properties properties, boolean treasure) {
        super(properties);
        this.treasure = treasure;
    }

    public boolean isTreasure() {
        return this.treasure;
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return this.treasure || super.isFoil(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(this.treasure
                        ? "item.lizi_enchantments.treasure_scroll.tooltip"
                        : "item.lizi_enchantments.common_scroll.tooltip")
                .withStyle(this.treasure ? ChatFormatting.GOLD : ChatFormatting.AQUA));
        super.appendHoverText(stack, context, tooltip, flag);
    }
}
