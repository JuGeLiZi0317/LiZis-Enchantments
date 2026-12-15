package com.lizi.enchantments.client.gui.grimoire;

import com.lizi.enchantments.LiziEnchantments;
import com.lizi.enchantments.api.LiziEnchantmentApi;
import com.lizi.enchantments.api.client.LiziHandbookApi;
import com.mojang.blaze3d.platform.InputConstants;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import org.lwjgl.glfw.GLFW;

/**
 * 魔导书全局快捷键与悬停直达处理器（仅客户端）：
 * <ul>
 *     <li>注册可自定义按键 {@link #OPEN_GRIMOIRE_KEY}（默认 {@code H}）：游戏世界内无需手持或背包拥有手册，随时按键直接打开《栗子的附魔典》；</li>
 *     <li>在背包、附魔台、铁砧等容器界面中悬停任何本系列附魔装备或附魔书时，按同一快捷键精准跳转到对应词条；</li>
 *     <li>动态聚合本体与全部已加载附属注册的附魔数量，供物品 Tooltip 实时展示。</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
public final class GrimoireTooltipHotkeyHandler {
    public static final KeyMapping OPEN_GRIMOIRE_KEY = new KeyMapping(
            "key.lizi_enchantments.open_grimoire",
            KeyConflictContext.UNIVERSAL,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_H,
            "key.categories.lizi_enchantments"
    );

    private GrimoireTooltipHotkeyHandler() {
    }

    public static void registerKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(OPEN_GRIMOIRE_KEY);
    }

    /**
     * 游戏世界内随时按快捷键打开《栗子的附魔典》（不要求手持或背包内存在手册物品）。
     */
    public static void onClientTickPost(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null) {
            // 界面开启期间清掉残留按键计数，避免关闭界面后误弹
            while (OPEN_GRIMOIRE_KEY.consumeClick()) {
                // drain
            }
            return;
        }
        boolean triggered = false;
        while (OPEN_GRIMOIRE_KEY.consumeClick()) {
            triggered = true;
        }
        if (triggered) {
            CoreHandbookEntries.ensureRegistered();
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1.05F, 0.75F));
            LiziHandbookApi.openHandbook(null);
        }
    }

    public static boolean isOpenKeyPressed(int keyCode, int scanCode) {
        if (OPEN_GRIMOIRE_KEY.isUnbound()) {
            return false;
        }
        return OPEN_GRIMOIRE_KEY.isActiveAndMatches(InputConstants.getKey(keyCode, scanCode));
    }

    public static Component getOpenKeyDisplayName() {
        return OPEN_GRIMOIRE_KEY.getTranslatedKeyMessage();
    }

    /**
     * 动态统计本系列已注册的全部附魔数量（合并本体手册词条、所有附属手册词条与动态标签 API 注册项并去重）。
     */
    public static int getRegisteredSeriesEnchantmentCount() {
        CoreHandbookEntries.ensureRegistered();
        Set<ResourceLocation> uniqueIds = new HashSet<>();
        for (LiziHandbookApi.HandbookEntry entry : LiziHandbookApi.getAllEntries()) {
            if (entry.enchantmentKey() != null) {
                uniqueIds.add(entry.enchantmentKey().location());
            } else {
                uniqueIds.add(entry.id());
            }
        }
        for (LiziEnchantmentApi.EnchantmentTagEntry tagEntry : LiziEnchantmentApi.getRegisteredEntries()) {
            uniqueIds.add(tagEntry.key().location());
        }
        return uniqueIds.size();
    }

    public static void onItemTooltip(ItemTooltipEvent event) {
        if (OPEN_GRIMOIRE_KEY.isUnbound()) {
            return;
        }
        CoreHandbookEntries.ensureRegistered();
        ResourceLocation id = findFirstSupportedEnchantmentId(event.getItemStack());
        if (id != null) {
            event.getToolTip().add(Component.translatable("lizi_enchantments.grimoire.tooltip.hotkey",
                            getOpenKeyDisplayName())
                    .withStyle(ChatFormatting.DARK_AQUA));
        }
    }

    public static void onScreenKeyPressedPre(ScreenEvent.KeyPressed.Pre event) {
        if (!isOpenKeyPressed(event.getKeyCode(), event.getScanCode())) {
            return;
        }
        if (!(event.getScreen() instanceof AbstractContainerScreen<?> containerScreen)) {
            return;
        }
        // 在铁砧重命名框、创造物品栏搜索框等文本输入框打字时放行按键，不抢占输入
        if (containerScreen.getFocused() instanceof EditBox editBox && editBox.canConsumeInput()) {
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
