package com.lizi.enchantments.item;

import com.lizi.enchantments.api.LiziEnchantmentApi;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/**
 * 《栗子的附魔手册》物品：
 * 右键打开自定义星辉魔导书界面，客户端打开逻辑通过回调注入以严格隔离独立服务端。
 */
public final class EnchantmentGuideItem extends Item {
    private static final int CORE_ENCHANTMENT_FALLBACK_COUNT = 27;

    private static Consumer<Player> clientOpenHandler = player -> {
    };
    private static IntSupplier registeredEnchantmentCountSupplier =
            () -> CORE_ENCHANTMENT_FALLBACK_COUNT + LiziEnchantmentApi.getRegisteredEntries().size();
    private static Supplier<Component> openKeyNameSupplier = () -> Component.literal("H");

    public EnchantmentGuideItem(Properties properties) {
        super(properties.stacksTo(1).rarity(Rarity.UNCOMMON));
    }

    public static void setClientOpenHandler(Consumer<Player> handler) {
        clientOpenHandler = handler != null ? handler : player -> {
        };
    }

    public static void setRegisteredEnchantmentCountSupplier(IntSupplier supplier) {
        registeredEnchantmentCountSupplier = supplier != null
                ? supplier
                : () -> CORE_ENCHANTMENT_FALLBACK_COUNT + LiziEnchantmentApi.getRegisteredEntries().size();
    }

    public static void setOpenKeyNameSupplier(Supplier<Component> supplier) {
        openKeyNameSupplier = supplier != null ? supplier : () -> Component.literal("H");
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide()) {
            level.playLocalSound(
                    player.getX(), player.getY(), player.getZ(),
                    SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS,
                    0.85F, 1.05F, false
            );
            clientOpenHandler.accept(player);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        int count = Math.max(1, registeredEnchantmentCountSupplier.getAsInt());
        Component keyName = openKeyNameSupplier.get();
        tooltip.add(Component.translatable("item.lizi_enchantments.enchantment_guide.tooltip.desc", count)
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("item.lizi_enchantments.enchantment_guide.tooltip.hint", keyName)
                .withStyle(ChatFormatting.AQUA));
    }
}
