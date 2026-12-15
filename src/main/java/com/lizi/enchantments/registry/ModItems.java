package com.lizi.enchantments.registry;

import com.lizi.enchantments.LiziEnchantments;
import com.lizi.enchantments.item.CapturedMobItem;
import com.lizi.enchantments.item.EnchantmentGuideItem;
import com.lizi.enchantments.item.InscriptionScrollItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 物品注册表（CapturedMobItem 通过抓捕交互获取；手册与秘传铭刻台加入创造模式标签页）。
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

    public static final DeferredItem<BlockItem> ARCANE_INSCRIPTION_TABLE = ITEMS.register(
            "arcane_inscription_table",
            () -> new BlockItem(ModBlocks.ARCANE_INSCRIPTION_TABLE.get(), new Item.Properties().rarity(Rarity.RARE))
    );

    public static final DeferredItem<InscriptionScrollItem> COMMON_SCROLL = ITEMS.register(
            "common_scroll",
            () -> new InscriptionScrollItem(new Item.Properties().rarity(Rarity.UNCOMMON), false)
    );

    public static final DeferredItem<InscriptionScrollItem> TREASURE_SCROLL = ITEMS.register(
            "treasure_scroll",
            () -> new InscriptionScrollItem(new Item.Properties().rarity(Rarity.RARE), true)
    );

    private ModItems() {
    }
}
