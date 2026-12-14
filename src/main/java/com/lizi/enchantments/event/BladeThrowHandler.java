package com.lizi.enchantments.event;

import com.lizi.enchantments.LiziEnchantments;
import com.lizi.enchantments.api.LiziAnimationApi;
import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.entity.ImmortalSwordControllerEntity;
import com.lizi.enchantments.entity.SwordArrayControllerEntity;
import com.lizi.enchantments.entity.ThrownPickaxeEntity;
import com.lizi.enchantments.entity.ThrownSwordEntity;
import com.lizi.enchantments.network.RecallSwordArrayPayload;
import com.lizi.enchantments.registry.ModEnchantments;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 统一蓄力工具投掷处理器：
 * 分发「投掷之刃 (blade_throw)」、「剑阵 (sword_array)」、「剑仙诀 (sword_immortal)」与「镐击 (pickaxe_throw)」的右键蓄力与释放，
 * 驱动剑仙诀与剑阵专属 Bedrock 1.8.0 玩家骨骼动画（蓄力 / 释放 / 召回），
 * 同时支持潜行空手右键主动召回剑阵，并严格保持副手盾牌/食物优先交互。
 */
public final class BladeThrowHandler {
    public static final ResourceLocation ANIM_SWORD_IMMORTAL_CHARGE =
            ResourceLocation.fromNamespaceAndPath(LiziEnchantments.MOD_ID, "animation.sword_immortal_charge");
    public static final ResourceLocation ANIM_SWORD_IMMORTAL_RELEASE =
            ResourceLocation.fromNamespaceAndPath(LiziEnchantments.MOD_ID, "animation.sword_immortal_release");
    public static final ResourceLocation ANIM_SWORD_ARRAY_CHARGE =
            ResourceLocation.fromNamespaceAndPath(LiziEnchantments.MOD_ID, "animation.sword_array_charge");
    public static final ResourceLocation ANIM_SWORD_ARRAY_RELEASE =
            ResourceLocation.fromNamespaceAndPath(LiziEnchantments.MOD_ID, "animation.sword_array_release");
    public static final ResourceLocation ANIM_SWORD_ARRAY_RECALL =
            ResourceLocation.fromNamespaceAndPath(LiziEnchantments.MOD_ID, "animation.sword_array_recall");

    /** 服务端追踪正在播放蓄力骨骼动画的玩家，用于切槽/丢弃/打断时安全兜底停止动画。 */
    private static final Map<UUID, ResourceLocation> ACTIVE_CHARGE_ANIMATIONS = new ConcurrentHashMap<>();

    private BladeThrowHandler() {
    }

    /**
     * 主手持带 blade_throw / sword_immortal / pickaxe_throw 的物品右键时进入蓄力；
     * 若副手持有可使用物品（盾牌格挡、食物、药水、弓弩等），优先放行给副手不抢占交互。
     */
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }

        Player player = event.getEntity();
        ItemStack mainHand = event.getItemStack();
        if (!hasAnyChargeableThrowEnchantment(mainHand)) {
            return;
        }

        // 若为随身剑仙诀，提前校验物品冷却、全局冷却与防多剑叠阵
        if (LiziEnchantmentsConfig.SWORD_IMMORTAL.isEnabled()
                && ModEnchantments.getEnchantmentLevel(mainHand, ModEnchantments.SWORD_IMMORTAL) > 0
                && !ImmortalSwordControllerEntity.canPlayerStartSwordImmortal(player, mainHand)) {
            return;
        }

        ItemStack offHand = player.getOffhandItem();
        if (!offHand.isEmpty() && isUsableOffhandItem(offHand, player)) {
            return;
        }

        player.startUsingItem(InteractionHand.MAIN_HAND);
        if (player instanceof ServerPlayer serverPlayer) {
            startSwordChargeAnimationIfApplicable(serverPlayer, mainHand);
        }
        event.setCancellationResult(InteractionResult.CONSUME);
        event.setCanceled(true);
    }

    /**
     * 玩家潜行空手右键方块时，若存在激活中的剑仙诀剑阵则主动召回。
     */
    public static void onRightClickBlockRecall(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || event.getLevel().isClientSide()) {
            return;
        }
        Player player = event.getEntity();
        if (player instanceof ServerPlayer serverPlayer
                && serverPlayer.isShiftKeyDown()
                && serverPlayer.getMainHandItem().isEmpty()) {
            if (SwordArrayControllerEntity.recallActiveArraysForPlayer(serverPlayer)) {
                event.setCancellationResult(InteractionResult.SUCCESS);
                event.setCanceled(true);
            }
        }
    }

    /**
     * 客户端潜行空手右键空气时发送 RecallSwordArrayPayload 通知服务端主动召回剑阵。
     */
    public static void onRightClickEmptyClient(PlayerInteractEvent.RightClickEmpty event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }
        Player player = event.getEntity();
        if (player.isShiftKeyDown() && player.getMainHandItem().isEmpty()) {
            PacketDistributor.sendToServer(RecallSwordArrayPayload.INSTANCE);
        }
    }

    /**
     * 服务端每 Tick 检查蓄力被打断（切快捷栏、丢弃物品、死亡等未触发 Stop 事件的情况），安全淡出蓄力动画。
     */
    public static void onPlayerTickPost(PlayerTickEvent.Post event) {
        if (ACTIVE_CHARGE_ANIMATIONS.isEmpty()) {
            return;
        }
        if (!(event.getEntity() instanceof ServerPlayer serverPlayer)) {
            return;
        }
        UUID playerId = serverPlayer.getUUID();
        ResourceLocation activeChargeAnim = ACTIVE_CHARGE_ANIMATIONS.get(playerId);
        if (activeChargeAnim == null) {
            return;
        }
        boolean stillChargingSame = serverPlayer.isUsingItem()
                && serverPlayer.getUsedItemHand() == InteractionHand.MAIN_HAND
                && matchesChargeAnimation(serverPlayer.getUseItem(), activeChargeAnim);
        if (!stillChargingSame) {
            if (ACTIVE_CHARGE_ANIMATIONS.remove(playerId, activeChargeAnim)) {
                LiziAnimationApi.stopAnimation(serverPlayer, activeChargeAnim, 0.10F);
            }
        }
    }

    private static boolean matchesChargeAnimation(ItemStack stack, ResourceLocation activeChargeAnim) {
        if (ANIM_SWORD_IMMORTAL_CHARGE.equals(activeChargeAnim)) {
            return LiziEnchantmentsConfig.SWORD_IMMORTAL.isEnabled()
                    && ModEnchantments.getEnchantmentLevel(stack, ModEnchantments.SWORD_IMMORTAL) > 0;
        }
        if (ANIM_SWORD_ARRAY_CHARGE.equals(activeChargeAnim)) {
            return LiziEnchantmentsConfig.SWORD_ARRAY.isEnabled()
                    && ModEnchantments.getEnchantmentLevel(stack, ModEnchantments.SWORD_ARRAY) > 0;
        }
        return false;
    }

    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        ACTIVE_CHARGE_ANIMATIONS.remove(event.getEntity().getUUID());
    }

    public static void onServerStopping(ServerStoppingEvent event) {
        ACTIVE_CHARGE_ANIMATIONS.clear();
        SwordArrayControllerEntity.clearServerCache();
        ImmortalSwordControllerEntity.clearServerCache();
    }

    /**
     * 玩家松开右键停止蓄力时，按附魔类型分发：剑仙诀 / 剑阵 / 投掷之刃 / 镐击。
     */
    public static void onUseItemStop(LivingEntityUseItemEvent.Stop event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        if (player.getUsedItemHand() != InteractionHand.MAIN_HAND) {
            return;
        }

        ItemStack stack = event.getItem();
        int useDuration = stack.getUseDuration(player);
        int chargeTicks = useDuration - event.getDuration();

        // 1. 剑仙诀 (sword_immortal - 随身御剑，不扣除主手剑)
        if (LiziEnchantmentsConfig.SWORD_IMMORTAL.isEnabled()) {
            int immortalLevel = ModEnchantments.getEnchantmentLevel(stack, ModEnchantments.SWORD_IMMORTAL);
            if (immortalLevel > 0) {
                if (player instanceof ServerPlayer serverPlayer) {
                    ACTIVE_CHARGE_ANIMATIONS.remove(serverPlayer.getUUID());
                    if (chargeTicks >= LiziEnchantmentsConfig.SWORD_IMMORTAL_MIN_CHARGE_TICKS.get()
                            && ImmortalSwordControllerEntity.canPlayerStartSwordImmortal(serverPlayer, stack)
                            && activateSwordImmortalHalo(serverPlayer, stack, immortalLevel)) {
                        LiziAnimationApi.playAnimation(serverPlayer, ANIM_SWORD_IMMORTAL_RELEASE, 0.06F);
                    } else {
                        LiziAnimationApi.stopAnimation(serverPlayer, ANIM_SWORD_IMMORTAL_CHARGE, 0.12F);
                    }
                }
                return;
            }
        }

        // 2. 剑阵 (sword_array - 脱手部署剑阵)
        if (LiziEnchantmentsConfig.SWORD_ARRAY.isEnabled()) {
            int arrayLevel = ModEnchantments.getEnchantmentLevel(stack, ModEnchantments.SWORD_ARRAY);
            if (arrayLevel > 0) {
                if (player instanceof ServerPlayer serverPlayer) {
                    ACTIVE_CHARGE_ANIMATIONS.remove(serverPlayer.getUUID());
                    if (chargeTicks >= LiziEnchantmentsConfig.SWORD_ARRAY_MIN_CHARGE_TICKS.get()) {
                        deploySwordArray(serverPlayer, stack, arrayLevel);
                        LiziAnimationApi.playAnimation(serverPlayer, ANIM_SWORD_ARRAY_RELEASE, 0.05F);
                    } else {
                        LiziAnimationApi.stopAnimation(serverPlayer, ANIM_SWORD_ARRAY_CHARGE, 0.12F);
                    }
                }
                return;
            }
        }

        // 3. 投掷之刃 (blade_throw)
        if (LiziEnchantmentsConfig.BLADE_THROW.isEnabled()) {
            int bladeLevel = ModEnchantments.getEnchantmentLevel(stack, ModEnchantments.BLADE_THROW);
            if (bladeLevel > 0) {
                if (chargeTicks >= LiziEnchantmentsConfig.BLADE_THROW_MIN_CHARGE_TICKS.get()) {
                    throwSingleSword(player, stack, bladeLevel);
                }
                return;
            }
        }

        // 4. 镐击 (pickaxe_throw)
        if (LiziEnchantmentsConfig.PICKAXE_THROW.isEnabled()) {
            int pickaxeLevel = ModEnchantments.getEnchantmentLevel(stack, ModEnchantments.PICKAXE_THROW);
            if (pickaxeLevel > 0 && chargeTicks >= LiziEnchantmentsConfig.PICKAXE_THROW_MIN_CHARGE_TICKS.get()) {
                throwPickaxe(player, stack, pickaxeLevel);
            }
        }
    }

    private static void startSwordChargeAnimationIfApplicable(ServerPlayer serverPlayer, ItemStack mainHand) {
        if (LiziEnchantmentsConfig.SWORD_IMMORTAL.isEnabled()
                && ModEnchantments.getEnchantmentLevel(mainHand, ModEnchantments.SWORD_IMMORTAL) > 0) {
            ACTIVE_CHARGE_ANIMATIONS.put(serverPlayer.getUUID(), ANIM_SWORD_IMMORTAL_CHARGE);
            LiziAnimationApi.playAnimation(serverPlayer, ANIM_SWORD_IMMORTAL_CHARGE, 0.08F);
        } else if (LiziEnchantmentsConfig.SWORD_ARRAY.isEnabled()
                && ModEnchantments.getEnchantmentLevel(mainHand, ModEnchantments.SWORD_ARRAY) > 0) {
            ACTIVE_CHARGE_ANIMATIONS.put(serverPlayer.getUUID(), ANIM_SWORD_ARRAY_CHARGE);
            LiziAnimationApi.playAnimation(serverPlayer, ANIM_SWORD_ARRAY_CHARGE, 0.08F);
        }
    }

    private static boolean activateSwordImmortalHalo(ServerPlayer serverPlayer, ItemStack stack, int immortalLevel) {
        ServerLevel serverLevel = serverPlayer.serverLevel();

        int totalDurationTicks = LiziEnchantmentsConfig.SWORD_IMMORTAL_DURATION_BASE_TICKS.get()
                + immortalLevel * LiziEnchantmentsConfig.SWORD_IMMORTAL_DURATION_PER_LEVEL_TICKS.get();

        // 向主手剑写入临时追踪令牌（不扣除主手剑，允许玩家自由切手）
        UUID token = UUID.randomUUID();
        ImmortalSwordControllerEntity.writeSwordToken(stack, token);

        ItemStack snapshot = stack.copy();
        ImmortalSwordControllerEntity controller = new ImmortalSwordControllerEntity(
                serverLevel, serverPlayer, snapshot, immortalLevel, totalDurationTicks, token
        );

        if (serverLevel.addFreshEntity(controller)) {
            controller.spawnPhantomHalo(serverLevel);
            // 立即施加原版物品冷却 + 服务端全局冷却与防叠阵登记
            serverPlayer.getCooldowns().addCooldown(stack.getItem(), totalDurationTicks);
            ImmortalSwordControllerEntity.registerPlayerActivation(serverPlayer, controller, totalDurationTicks);
            serverPlayer.awardStat(Stats.ITEM_USED.get(stack.getItem()));
            return true;
        }
        ImmortalSwordControllerEntity.stripSwordToken(stack, token);
        return false;
    }

    private static void deploySwordArray(Player player, ItemStack stack, int arrayLevel) {
        Level level = player.level();
        if (level.isClientSide()) {
            return;
        }

        int originalSlot = player.getInventory().selected;
        ItemStack swordCopy = stack.copy();
        boolean creativeCopy = player.hasInfiniteMaterials();

        SwordArrayControllerEntity controller = new SwordArrayControllerEntity(
                level, player, swordCopy, arrayLevel, originalSlot, creativeCopy
        );

        if (!creativeCopy) {
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        }

        level.addFreshEntity(controller);
        level.playSound(null, controller.getX(), controller.getY(), controller.getZ(),
                SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 1.0F, 1.3F);
        player.awardStat(Stats.ITEM_USED.get(swordCopy.getItem()));
    }

    private static void throwSingleSword(Player player, ItemStack stack, int bladeLevel) {
        Level level = player.level();
        if (level.isClientSide()) {
            return;
        }

        int originalSlot = player.getInventory().selected;
        ItemStack thrownCopy = stack.copy();

        ThrownSwordEntity swordEntity = new ThrownSwordEntity(level, player, thrownCopy, bladeLevel, originalSlot);
        float velocity = (float) (LiziEnchantmentsConfig.BLADE_THROW_BASE_VELOCITY.get()
                + Math.max(0, bladeLevel - 1) * LiziEnchantmentsConfig.BLADE_THROW_VELOCITY_PER_LEVEL.get());
        swordEntity.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, velocity, 1.0F);

        if (player.hasInfiniteMaterials()) {
            swordEntity.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
        } else {
            swordEntity.pickup = AbstractArrow.Pickup.ALLOWED;
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        }

        level.addFreshEntity(swordEntity);
        level.playSound(null, swordEntity, SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 1.0F, 1.15F);
        player.awardStat(Stats.ITEM_USED.get(thrownCopy.getItem()));
    }

    private static void throwPickaxe(Player player, ItemStack stack, int pickaxeLevel) {
        Level level = player.level();
        if (level.isClientSide()) {
            return;
        }

        int originalSlot = player.getInventory().selected;
        ItemStack thrownCopy = stack.copy();

        ThrownPickaxeEntity pickaxeEntity = new ThrownPickaxeEntity(level, player, thrownCopy, pickaxeLevel, originalSlot);
        float velocity = (float) (LiziEnchantmentsConfig.PICKAXE_THROW_BASE_VELOCITY.get()
                + Math.max(0, pickaxeLevel - 1) * LiziEnchantmentsConfig.PICKAXE_THROW_VELOCITY_PER_LEVEL.get());
        pickaxeEntity.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F, velocity, 1.0F);
        pickaxeEntity.setLaunchDirection(pickaxeEntity.getDeltaMovement());

        if (player.hasInfiniteMaterials()) {
            pickaxeEntity.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
        } else {
            pickaxeEntity.pickup = AbstractArrow.Pickup.ALLOWED;
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        }

        level.addFreshEntity(pickaxeEntity);
        level.playSound(null, pickaxeEntity, SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 1.0F, 0.95F);
        player.awardStat(Stats.ITEM_USED.get(thrownCopy.getItem()));
    }

    private static boolean hasAnyChargeableThrowEnchantment(ItemStack stack) {
        return (LiziEnchantmentsConfig.BLADE_THROW.isEnabled()
                && ModEnchantments.getEnchantmentLevel(stack, ModEnchantments.BLADE_THROW) > 0)
                || (LiziEnchantmentsConfig.SWORD_ARRAY.isEnabled()
                && ModEnchantments.getEnchantmentLevel(stack, ModEnchantments.SWORD_ARRAY) > 0)
                || (LiziEnchantmentsConfig.SWORD_IMMORTAL.isEnabled()
                && ModEnchantments.getEnchantmentLevel(stack, ModEnchantments.SWORD_IMMORTAL) > 0)
                || (LiziEnchantmentsConfig.PICKAXE_THROW.isEnabled()
                && ModEnchantments.getEnchantmentLevel(stack, ModEnchantments.PICKAXE_THROW) > 0);
    }

    private static boolean isUsableOffhandItem(ItemStack offHand, Player player) {
        return offHand.getUseDuration(player) > 0
                || offHand.getUseAnimation() != UseAnim.NONE
                || offHand.getFoodProperties(player) != null;
    }
}
