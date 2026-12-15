package com.lizi.enchantments.event;

import com.lizi.enchantments.registry.ModItems;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.BasicItemListing;
import net.neoforged.neoforge.event.village.VillagerTradesEvent;

/**
 * 牧师村民密卷交易注入处理器：
 * <ul>
 *     <li>Lv.2（学徒）牧师：8 绿宝石 -> 1 普通密卷（最多 8 次）；</li>
 *     <li>Lv.5（大师）牧师：32 绿宝石 + 1 普通密卷 -> 1 珍宝密卷（最多 3 次）。</li>
 * </ul>
 */
public final class InscriptionTradeHandler {
    private InscriptionTradeHandler() {
    }

    public static void onVillagerTrades(VillagerTradesEvent event) {
        if (event.getType() != VillagerProfession.CLERIC) {
            return;
        }
        var level2Trades = event.getTrades().get(2);
        if (level2Trades != null) {
            level2Trades.add(new BasicItemListing(
                    8,
                    new ItemStack(ModItems.COMMON_SCROLL.get(), 1),
                    8,
                    10,
                    0.05F
            ));
        }
        var level5Trades = event.getTrades().get(5);
        if (level5Trades != null) {
            level5Trades.add(new BasicItemListing(
                    new ItemStack(Items.EMERALD, 32),
                    new ItemStack(ModItems.COMMON_SCROLL.get(), 1),
                    new ItemStack(ModItems.TREASURE_SCROLL.get(), 1),
                    3,
                    30,
                    0.20F
            ));
        }
    }
}
