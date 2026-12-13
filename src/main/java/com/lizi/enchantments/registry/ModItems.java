package com.lizi.enchantments.registry;

import com.lizi.enchantments.LiziEnchantments;
import com.lizi.enchantments.item.CapturedMobItem;
import com.lizi.enchantments.item.EnchantmentGuideItem;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 物品注册表（不加入创造模式标签页，通过抓捕交互获取）。
 */
public final class ModItems {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(LiziEnchantments.MOD_ID);

    public static final DeferredItem<CapturedMobItem> CAPTURED_MOB = ITEMS.register(
            "captured_mob",
            () -> new CapturedMobItem(new Item.Properties().stacksTo(1))
    );

    public static final DeferredItem<EnchantmentGuideItem> ENCHANTMENT_GUIDE = ITEMS.register(
            "enchantment_guide",
            () -> new EnchantmentGuideItem(new Item.Properties())
    );

    private ModItems() {
    }
}
