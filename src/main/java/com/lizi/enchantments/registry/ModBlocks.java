package com.lizi.enchantments.registry;

import com.lizi.enchantments.LiziEnchantments;
import com.lizi.enchantments.block.CrackedMagmaBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 方块注册表（CrackedMagmaBlock 为临时凝结方块，不注册物品也不加入创造栏）。
 */
public final class ModBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(LiziEnchantments.MOD_ID);

    public static final DeferredBlock<CrackedMagmaBlock> CRACKED_MAGMA = BLOCKS.register(
            "cracked_magma",
            () -> new CrackedMagmaBlock(
                    BlockBehaviour.Properties.ofFullCopy(Blocks.MAGMA_BLOCK)
                            .noLootTable()
                            .lightLevel(state -> 4 + state.getValue(CrackedMagmaBlock.AGE) * 3)
            )
    );

    private ModBlocks() {
    }
}
