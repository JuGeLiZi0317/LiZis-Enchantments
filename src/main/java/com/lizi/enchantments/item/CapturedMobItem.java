package com.lizi.enchantments.item;

import com.lizi.enchantments.registry.ModItems;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * 生物捕获物品（lizi_enchantments:captured_mob）。
 * 使用 1.21.1 原生 DataComponents.ENTITY_DATA 存储序列化生物数据，
 * 支持动态名称、血量 Tooltip、3D 实时生物预览渲染、右键方块普通释放以及配合万象投射发射。
 */
public class CapturedMobItem extends Item {
    public CapturedMobItem(Properties properties) {
        super(properties);
    }

    /**
     * 将存活 Mob 序列化为 captured_mob 物品（自动清理 UUID/坐标/速度/朝向/拴绳/乘客等瞬态字段）。
     */
    public static ItemStack createFromMob(Mob mob) {
        CompoundTag tag = new CompoundTag();
        mob.saveWithoutId(tag);

        ResourceLocation typeId = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
        tag.putString("id", typeId.toString());

        stripVolatileTags(tag);

        ItemStack stack = new ItemStack(ModItems.CAPTURED_MOB.get());
        stack.set(DataComponents.ENTITY_DATA, CustomData.of(tag));
        return stack;
    }

    public static void stripVolatileTags(CompoundTag tag) {
        tag.remove("UUID");
        tag.remove("Pos");
        tag.remove("Motion");
        tag.remove("Rotation");
        tag.remove("Leash");
        tag.remove("leash");
        tag.remove("Passengers");
        tag.remove("FallDistance");
        tag.remove("HurtTime");
        tag.remove("DeathTime");
    }

    public static boolean hasCapturedEntity(ItemStack stack) {
        if (stack.isEmpty() || !stack.is(ModItems.CAPTURED_MOB.get())) {
            return false;
        }
        CustomData data = stack.get(DataComponents.ENTITY_DATA);
        return data != null && !data.isEmpty() && data.contains("id");
    }

    @Nullable
    public static ResourceLocation getCapturedEntityTypeId(ItemStack stack) {
        CustomData data = stack.get(DataComponents.ENTITY_DATA);
        if (data == null || data.isEmpty() || !data.contains("id")) {
            return null;
        }
        CompoundTag tag = data.copyTag();
        return ResourceLocation.tryParse(tag.getString("id"));
    }

    /**
     * 在服务端从物品的 ENTITY_DATA 还原真实生物（生成全新 UUID）并加入世界。
     */
    @Nullable
    public static Entity spawnCapturedEntity(
            ServerLevel level,
            ItemStack stack,
            Vec3 spawnPos,
            float yRot,
            float xRot
    ) {
        CustomData data = stack.get(DataComponents.ENTITY_DATA);
        if (data == null || data.isEmpty() || !data.contains("id")) {
            return null;
        }

        CompoundTag tag = data.copyTag();
        stripVolatileTags(tag);

        Optional<Entity> createdOpt = EntityType.create(tag, level);
        if (createdOpt.isEmpty()) {
            return null;
        }

        Entity entity = createdOpt.get();
        entity.moveTo(spawnPos.x, spawnPos.y, spawnPos.z, yRot, xRot);
        entity.setDeltaMovement(Vec3.ZERO);
        entity.fallDistance = 0.0F;

        if (level.addFreshEntity(entity)) {
            return entity;
        }
        return null;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        ItemStack stack = context.getItemInHand();
        if (!hasCapturedEntity(stack)) {
            return InteractionResult.PASS;
        }

        if (level instanceof ServerLevel serverLevel) {
            BlockPos clickedPos = context.getClickedPos();
            Direction face = context.getClickedFace();
            BlockState clickedState = serverLevel.getBlockState(clickedPos);
            BlockPos spawnBlockPos = clickedState.getCollisionShape(serverLevel, clickedPos).isEmpty()
                    ? clickedPos
                    : clickedPos.relative(face);

            Player player = context.getPlayer();
            float yRot = player != null ? player.getYRot() : 0.0F;
            Vec3 spawnPos = new Vec3(spawnBlockPos.getX() + 0.5D, spawnBlockPos.getY(), spawnBlockPos.getZ() + 0.5D);

            Entity spawned = spawnCapturedEntity(serverLevel, stack, spawnPos, yRot, 0.0F);
            if (spawned == null) {
                return InteractionResult.FAIL;
            }

            serverLevel.playSound(null, spawnPos.x, spawnPos.y, spawnPos.z,
                    SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.45F, 1.35F);

            if (player == null || !player.hasInfiniteMaterials()) {
                stack.shrink(1);
            }
        }

        return InteractionResult.sidedSuccess(level.isClientSide());
    }

    @Override
    public Component getName(ItemStack stack) {
        ResourceLocation typeId = getCapturedEntityTypeId(stack);
        if (typeId != null) {
            Optional<EntityType<?>> entityType = BuiltInRegistries.ENTITY_TYPE.getOptional(typeId);
            if (entityType.isPresent()) {
                return Component.translatable("item.lizi_enchantments.captured_mob.named", entityType.get().getDescription());
            }
        }
        return super.getName(stack);
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            TooltipContext context,
            List<Component> tooltipComponents,
            TooltipFlag tooltipFlag
    ) {
        super.appendHoverText(stack, context, tooltipComponents, tooltipFlag);
        CustomData data = stack.get(DataComponents.ENTITY_DATA);
        if (data == null || data.isEmpty()) {
            return;
        }

        CompoundTag tag = data.copyTag();
        if (tag.contains("CustomName", Tag.TAG_STRING) && context.registries() != null) {
            Component customName = Component.Serializer.fromJson(tag.getString("CustomName"), context.registries());
            if (customName != null) {
                tooltipComponents.add(Component.translatable(
                        "item.lizi_enchantments.captured_mob.tooltip.custom_name",
                        customName
                ).withStyle(ChatFormatting.AQUA));
            }
        }

        if (tag.contains("Health", Tag.TAG_ANY_NUMERIC)) {
            float health = tag.getFloat("Health");
            tooltipComponents.add(Component.translatable(
                    "item.lizi_enchantments.captured_mob.tooltip.health",
                    String.format(Locale.ROOT, "%.1f", health)
            ).withStyle(ChatFormatting.GREEN));
        }

        tooltipComponents.add(Component.translatable("item.lizi_enchantments.captured_mob.tooltip.hint")
                .withStyle(ChatFormatting.GRAY));
    }
}
