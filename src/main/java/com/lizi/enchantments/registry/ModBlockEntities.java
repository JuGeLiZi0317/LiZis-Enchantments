package com.lizi.enchantments.registry;

import com.lizi.enchantments.LiziEnchantments;
import com.lizi.enchantments.block.entity.ArcaneInscriptionBlockEntity;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 方块实体类型注册表。
 */
public final class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY_TYPES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, LiziEnchantments.MOD_ID);

    @SuppressWarnings("ConstantConditions")
    public static final Supplier<BlockEntityType<ArcaneInscriptionBlockEntity>> ARCANE_INSCRIPTION_TABLE =
            BLOCK_ENTITY_TYPES.register(
                    "arcane_inscription_table",
                    () -> BlockEntityType.Builder.of(
                            ArcaneInscriptionBlockEntity::new,
                            ModBlocks.ARCANE_INSCRIPTION_TABLE.get()
                    ).build(null)
            );

    private ModBlockEntities() {
    }
}
