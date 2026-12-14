package com.lizi.enchantments.client.gui.grimoire;

import com.lizi.enchantments.LiziEnchantments;
import com.lizi.enchantments.api.client.LiziHandbookApi;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import org.lwjgl.glfw.GLFW;

/**
 * 魔导书悬停直达处理器：
 * 在背包、附魔台、铁砧等容器界面中悬停任何带有本模组附魔的装备或附魔书时，
 * Tooltip 底部提示按 [H] 一键打开《栗子的附魔手册》并精准跳转到对应词条。
 */
@OnlyIn(Dist.CLIENT)
public final class GrimoireTooltipHotkeyHandler {
    private GrimoireTooltipHotkeyHandler() {
    }

    public static void onItemTooltip(ItemTooltipEvent event) {
        CoreHandbookEntries.ensureRegistered();
        ResourceLocation id = findFirstSupportedEnchantmentId(event.getItemStack());
        if (id != null) {
            event.getToolTip().add(Component.translatable("lizi_enchantments.grimoire.tooltip.hotkey")
                    .withStyle(ChatFormatting.DARK_AQUA));
        }
    }

    public static void onScreenKeyPressedPre(ScreenEvent.KeyPressed.Pre event) {
        if (event.getKeyCode() != GLFW.GLFW_KEY_H) {
            return;
        }
        if (!(event.getScreen() instanceof AbstractContainerScreen<?> containerScreen)) {
            return;
        }
        Slot hovered = containerScreen.getSlotUnderMouse();
        if (hovered == null || !hovered.hasItem()) {
            return;
        }
        CoreHandbookEntries.ensureRegistered();
        ResourceLocation id = findFirstSupportedEnchantmentId(hovered.getItem());
        if (id == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(new EnchantmentGrimoireScreen(containerScreen, id));
        event.setCanceled(true);
    }

    private static ResourceLocation findFirstSupportedEnchantmentId(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        ResourceLocation fromRegular = extractFirstSupportedId(stack.get(DataComponents.ENCHANTMENTS));
        if (fromRegular != null) {
            return fromRegular;
        }
        return extractFirstSupportedId(stack.get(DataComponents.STORED_ENCHANTMENTS));
    }

    private static ResourceLocation extractFirstSupportedId(ItemEnchantments enchantments) {
        if (enchantments == null || enchantments.isEmpty()) {
            return null;
        }
        for (Object2IntMap.Entry<Holder<Enchantment>> entry : enchantments.entrySet()) {
            ResourceLocation id = entry.getKey().unwrapKey().map(ResourceKey::location).orElse(null);
            if (id != null && (LiziEnchantments.MOD_ID.equals(id.getNamespace())
                    || LiziHandbookApi.findEntryByEnchantment(id).isPresent())) {
                return id;
            }
        }
        return null;
    }
}
