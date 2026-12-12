package com.lizi.enchantments.registry;

import com.lizi.enchantments.LiziEnchantments;
import com.lizi.enchantments.entity.GravityWellEntity;
import com.lizi.enchantments.entity.ImmortalPhantomBladeEntity;
import com.lizi.enchantments.entity.ImmortalSwordControllerEntity;
import com.lizi.enchantments.entity.PhantomBladeEntity;
import com.lizi.enchantments.entity.SwordArrayControllerEntity;
import com.lizi.enchantments.entity.ThrownBlockEntity;
import com.lizi.enchantments.entity.ThrownItemPayloadEntity;
import com.lizi.enchantments.entity.ThrownPickaxeEntity;
import com.lizi.enchantments.entity.ThrownSwordEntity;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 实体类型注册表。
 */
public final class ModEntities {
    public static final DeferredRegister<EntityType<?>> ENTITY_TYPES =
            DeferredRegister.create(Registries.ENTITY_TYPE, LiziEnchantments.MOD_ID);

    public static final Supplier<EntityType<ThrownSwordEntity>> THROWN_SWORD =
            ENTITY_TYPES.register("thrown_sword", () ->
                    EntityType.Builder.<ThrownSwordEntity>of(ThrownSwordEntity::new, MobCategory.MISC)
                            .sized(0.5F, 0.5F)
                            .eyeHeight(0.13F)
                            .clientTrackingRange(8)
                            .updateInterval(1)
                            .build("thrown_sword")
            );

    public static final Supplier<EntityType<ThrownBlockEntity>> THROWN_BLOCK =
            ENTITY_TYPES.register("thrown_block", () ->
                    EntityType.Builder.<ThrownBlockEntity>of(ThrownBlockEntity::new, MobCategory.MISC)
                            .sized(0.75F, 0.75F)
                            .clientTrackingRange(8)
                            .updateInterval(1)
                            .build("thrown_block")
            );

    public static final Supplier<EntityType<ThrownItemPayloadEntity>> THROWN_ITEM_PAYLOAD =
            ENTITY_TYPES.register("thrown_item_payload", () ->
                    EntityType.Builder.<ThrownItemPayloadEntity>of(ThrownItemPayloadEntity::new, MobCategory.MISC)
                            .sized(0.45F, 0.45F)
                            .clientTrackingRange(8)
                            .updateInterval(1)
                            .build("thrown_item_payload")
            );

    public static final Supplier<EntityType<SwordArrayControllerEntity>> SWORD_ARRAY_CONTROLLER =
            ENTITY_TYPES.register("sword_array_controller", () ->
                    EntityType.Builder.<SwordArrayControllerEntity>of(SwordArrayControllerEntity::new, MobCategory.MISC)
                            .sized(0.6F, 0.6F)
                            .clientTrackingRange(10)
                            .updateInterval(1)
                            .build("sword_array_controller")
            );

    public static final Supplier<EntityType<PhantomBladeEntity>> PHANTOM_BLADE =
            ENTITY_TYPES.register("phantom_blade", () ->
                    EntityType.Builder.<PhantomBladeEntity>of(PhantomBladeEntity::new, MobCategory.MISC)
                            .sized(0.5F, 0.5F)
                            .clientTrackingRange(10)
                            .updateInterval(1)
                            .build("phantom_blade")
            );

    public static final Supplier<EntityType<ThrownPickaxeEntity>> THROWN_PICKAXE =
            ENTITY_TYPES.register("thrown_pickaxe", () ->
                    EntityType.Builder.<ThrownPickaxeEntity>of(ThrownPickaxeEntity::new, MobCategory.MISC)
                            .sized(0.5F, 0.5F)
                            .eyeHeight(0.13F)
                            .clientTrackingRange(8)
                            .updateInterval(1)
                            .build("thrown_pickaxe")
            );

    public static final Supplier<EntityType<ImmortalSwordControllerEntity>> IMMORTAL_SWORD_CONTROLLER =
            ENTITY_TYPES.register("immortal_sword_controller", () ->
                    EntityType.Builder.<ImmortalSwordControllerEntity>of(ImmortalSwordControllerEntity::new, MobCategory.MISC)
                            .sized(0.5F, 0.5F)
                            .clientTrackingRange(10)
                            .updateInterval(1)
                            .build("immortal_sword_controller")
            );

    public static final Supplier<EntityType<ImmortalPhantomBladeEntity>> IMMORTAL_PHANTOM_BLADE =
            ENTITY_TYPES.register("immortal_phantom_blade", () ->
                    EntityType.Builder.<ImmortalPhantomBladeEntity>of(ImmortalPhantomBladeEntity::new, MobCategory.MISC)
                            .sized(0.5F, 0.5F)
                            .clientTrackingRange(10)
                            .updateInterval(1)
                            .build("immortal_phantom_blade")
            );

    public static final Supplier<EntityType<GravityWellEntity>> GRAVITY_WELL =
            ENTITY_TYPES.register("gravity_well", () ->
                    EntityType.Builder.<GravityWellEntity>of(GravityWellEntity::new, MobCategory.MISC)
                            .sized(0.5F, 0.5F)
                            .clientTrackingRange(10)
                            .updateInterval(2)
                            .build("gravity_well")
            );

    private ModEntities() {
    }
}
