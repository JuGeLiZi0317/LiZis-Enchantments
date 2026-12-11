package com.lizi.enchantments.event;

import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.entity.ThrownSwordEntity;
import com.lizi.enchantments.registry.ModEnchantments;
import java.util.List;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.item.enchantment.Enchantments;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;

/**
 * 斩首（lizi_enchantments:beheading）处理器。
 * 监听 LivingDropsEvent，支持内置原版头颅（含 1.21.1 ResolvableProfile 玩家头颅）与配置 customHeadMappings，
 * 联动抢夺附魔提升掉头概率，并避免在原版已掉头时重复掉落双头。
 */
public final class BeheadingHandler {
    private BeheadingHandler() {
    }

    public static void onLivingDrops(LivingDropsEvent event) {
        if (!LiziEnchantmentsConfig.BEHEADING.isEnabled()) {
            return;
        }

        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) {
            return;
        }

        ItemStack weapon = resolveKillerWeapon(event.getSource());
        int beheadingLevel = ModEnchantments.getEnchantmentLevel(weapon, ModEnchantments.BEHEADING);
        if (beheadingLevel <= 0) {
            return;
        }

        ItemStack headStack = resolveHeadDrop(victim);
        if (headStack.isEmpty()) {
            return;
        }

        // 若原版逻辑已掉落相同头颅（例如凋灵骷髅自然掉头），跳过避免单次双头
        for (ItemEntity existingDrop : event.getDrops()) {
            if (ItemStack.isSameItem(existingDrop.getItem(), headStack)) {
                return;
            }
        }

        int lootingLevel = ModEnchantments.getEnchantmentLevel(weapon, Enchantments.LOOTING);
        double chance = Mth.clamp(
                LiziEnchantmentsConfig.BEHEADING_BASE_CHANCE.get()
                        + beheadingLevel * LiziEnchantmentsConfig.BEHEADING_CHANCE_PER_LEVEL.get()
                        + lootingLevel * LiziEnchantmentsConfig.BEHEADING_LOOTING_BONUS_PER_LEVEL.get(),
                0.0D,
                1.0D
        );

        if (victim.getRandom().nextDouble() < chance) {
            ItemEntity headEntity = new ItemEntity(
                    victim.level(),
                    victim.getX(),
                    victim.getY() + 0.25D,
                    victim.getZ(),
                    headStack
            );
            headEntity.setDefaultPickUpDelay();
            event.getDrops().add(headEntity);
        }
    }

    private static ItemStack resolveKillerWeapon(DamageSource source) {
        if (source.getDirectEntity() instanceof ThrownSwordEntity thrownSword) {
            return thrownSword.getWeaponItem();
        }
        if (source.getEntity() instanceof LivingEntity killer) {
            return killer.getMainHandItem();
        }
        return ItemStack.EMPTY;
    }

    private static ItemStack resolveHeadDrop(LivingEntity victim) {
        if (victim instanceof Player targetPlayer) {
            ItemStack playerHead = new ItemStack(Items.PLAYER_HEAD);
            playerHead.set(DataComponents.PROFILE, new ResolvableProfile(targetPlayer.getGameProfile()));
            return playerHead;
        }

        EntityType<?> type = victim.getType();
        if (type == EntityType.ZOMBIE) {
            return new ItemStack(Items.ZOMBIE_HEAD);
        }
        if (type == EntityType.SKELETON) {
            return new ItemStack(Items.SKELETON_SKULL);
        }
        if (type == EntityType.WITHER_SKELETON) {
            return new ItemStack(Items.WITHER_SKELETON_SKULL);
        }
        if (type == EntityType.CREEPER) {
            return new ItemStack(Items.CREEPER_HEAD);
        }
        if (type == EntityType.PIGLIN) {
            return new ItemStack(Items.PIGLIN_HEAD);
        }

        // 未命中内置映射时，查询配置中的 customHeadMappings ("namespace:entity_id=namespace:item_id")
        return resolveCustomHeadMapping(type);
    }

    private static ItemStack resolveCustomHeadMapping(EntityType<?> entityType) {
        List<? extends String> mappings = LiziEnchantmentsConfig.BEHEADING_CUSTOM_HEAD_MAPPINGS.get();
        if (mappings.isEmpty()) {
            return ItemStack.EMPTY;
        }

        String targetEntityId = BuiltInRegistries.ENTITY_TYPE.getKey(entityType).toString();
        for (String entry : mappings) {
            int sep = entry.indexOf('=');
            if (sep <= 0 || sep >= entry.length() - 1) {
                continue;
            }
            String entityPart = entry.substring(0, sep).trim();
            if (!targetEntityId.equals(entityPart)) {
                continue;
            }
            ResourceLocation itemId = ResourceLocation.tryParse(entry.substring(sep + 1).trim());
            if (itemId == null) {
                continue;
            }
            Optional<Item> itemOpt = BuiltInRegistries.ITEM.getOptional(itemId);
            if (itemOpt.isPresent() && itemOpt.get() != Items.AIR) {
                return new ItemStack(itemOpt.get());
            }
        }
        return ItemStack.EMPTY;
    }
}
