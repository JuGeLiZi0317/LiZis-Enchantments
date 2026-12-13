package com.lizi.enchantments.event;

import com.lizi.enchantments.attachment.HomingProjectileAttachment;
import com.lizi.enchantments.attachment.LaunchedMobAttachment;
import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.entity.ThrownBlockEntity;
import com.lizi.enchantments.entity.ThrownItemPayloadEntity;
import com.lizi.enchantments.entity.ThrownPickaxeEntity;
import com.lizi.enchantments.entity.ThrownSwordEntity;
import com.lizi.enchantments.item.CapturedMobItem;
import com.lizi.enchantments.payload.PayloadBehaviorRegistry;
import com.lizi.enchantments.payload.PayloadItemBehavior;
import com.lizi.enchantments.registry.ModAttachments;
import com.lizi.enchantments.registry.ModEnchantments;
import com.lizi.enchantments.util.HomingHelper;
import com.lizi.enchantments.util.LiziEntityHelper;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.StructureTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.EyeOfEnder;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.entity.projectile.ThrownEgg;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.entity.projectile.ThrownExperienceBottle;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.entity.projectile.WitherSkull;
import net.minecraft.world.entity.projectile.windcharge.AbstractWindCharge;
import net.minecraft.world.entity.projectile.windcharge.WindCharge;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.EggItem;
import net.minecraft.world.item.EnderEyeItem;
import net.minecraft.world.item.EnderpearlItem;
import net.minecraft.world.item.ExperienceBottleItem;
import net.minecraft.world.item.FireworkRocketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.LingeringPotionItem;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.SnowballItem;
import net.minecraft.world.item.SolidBucketItem;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.SplashPotionItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.WindChargeItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingGetProjectileEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * 万象投射（lizi_enchantments:payload_shot）核心事件处理器：
 * 1. 潜行右键抓捕生物为 captured_mob 物品（PlayerInteractEvent.EntityInteract）。
 * 2. 弓/弩副手装填劫持（LivingGetProjectileEvent）。
 * 3. 发射替换与多重射击防刷保护（EntityJoinLevelEvent, HIGH 优先级）。
 * 4. 被发射生物的飞行阻力抵消、碰撞动能伤害、苦力怕自动点燃及超时/落地恢复（EntityTickEvent.Post）。
 */
public final class PayloadShotHandler {
    private static final int MAX_MOB_FLIGHT_TICKS = 100;
    private static final String TAG_NO_BLOCK_GRIEF = "lizi_payload_no_block_grief";

    /**
     * 记录每个玩家在当前游戏刻（gameTime）已发射的万象投射载荷状态，防止多重射击刷物品/刷生物。
     */
    private static final Map<UUID, TickLaunchState> TICK_LAUNCH_STATES = new ConcurrentHashMap<>();

    private PayloadShotHandler() {
    }

    public static void onServerStopping(ServerStoppingEvent event) {
        TICK_LAUNCH_STATES.clear();
    }

    /**
     * 拦截非破坏性终局投射物（如凋灵之首）在默认安全配置下对地形方块的破坏。
     */
    public static void onExplosionDetonate(ExplosionEvent.Detonate event) {
        Entity directSource = event.getExplosion().getDirectSourceEntity();
        if (directSource != null && directSource.getPersistentData().getBoolean(TAG_NO_BLOCK_GRIEF)) {
            event.getAffectedBlocks().clear();
        }
    }

    // ==================== (A) 生物抓捕交互 ====================

    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (!LiziEnchantmentsConfig.PAYLOAD_SHOT.isEnabled()
                || !LiziEnchantmentsConfig.PAYLOAD_SHOT_ALLOW_MOB_LAUNCH.get()) {
            return;
        }
        if (event.getHand() != InteractionHand.MAIN_HAND) {
            return;
        }

        Player player = event.getEntity();
        if (!player.isShiftKeyDown()) {
            return;
        }

        ItemStack mainHand = event.getItemStack();
        if (ModEnchantments.getEnchantmentLevel(mainHand, ModEnchantments.PAYLOAD_SHOT) <= 0) {
            return;
        }

        Entity target = event.getTarget();
        if (!canCaptureEntity(player, target)) {
            return;
        }

        // 客户端与服务端均取消事件，防止打开村民交易或触发原版交互
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);

        if (player.level().isClientSide()) {
            return;
        }

        Mob mob = (Mob) target;
        ItemStack capturedStack = CapturedMobItem.createFromMob(mob);

        // 优先放入副手；副手非空则放入背包，背包满则无延迟掉落在脚下
        if (player.getOffhandItem().isEmpty()) {
            player.setItemInHand(InteractionHand.OFF_HAND, capturedStack);
        } else if (!player.getInventory().add(capturedStack)) {
            ItemEntity drop = new ItemEntity(player.level(), player.getX(), player.getY(), player.getZ(), capturedStack);
            drop.setNoPickUpDelay();
            player.level().addFreshEntity(drop);
        }

        player.level().playSound(null, mob.getX(), mob.getY(), mob.getZ(),
                SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.8F, 1.35F);
        mob.discard();
    }

    private static boolean canCaptureEntity(Player player, Entity target) {
        if (!(target instanceof Mob mob) || !mob.isAlive() || mob.isRemoved()) {
            return false;
        }
        if (target instanceof Player || target instanceof PartEntity<?>) {
            return false;
        }
        if (LiziEntityHelper.isBossOrProtected(mob)) {
            return false;
        }

        ResourceLocation entityId = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType());
        if (LiziEnchantmentsConfig.PAYLOAD_SHOT_ENTITY_BLACKLIST.get().contains(entityId.toString())) {
            return false;
        }

        // 若生物已驯服（OwnableEntity 且存在主人），仅允许其主人抓捕
        if (mob instanceof OwnableEntity ownable && ownable.getOwnerUUID() != null) {
            return player.getUUID().equals(ownable.getOwnerUUID());
        }
        return true;
    }

    // ==================== (B) 统一弹药劫持（弓与弩通用） ====================

    public static void onGetProjectile(LivingGetProjectileEvent event) {
        if (!LiziEnchantmentsConfig.PAYLOAD_SHOT.isEnabled()) {
            return;
        }
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }

        ItemStack weapon = event.getProjectileWeaponItemStack();
        if (ModEnchantments.getEnchantmentLevel(weapon, ModEnchantments.PAYLOAD_SHOT) <= 0) {
            return;
        }

        ItemStack offhand = player.getOffhandItem();
        if (isValidMobPayload(offhand) || isValidBlockPayload(offhand) || isValidItemPayload(offhand)) {
            // 提供临时箭矢栈，使弓/弩无需普通箭即可完成拉弓或上弦
            event.setProjectileItemStack(new ItemStack(Items.ARROW));
        }
    }

    private static boolean isValidMobPayload(ItemStack stack) {
        if (!LiziEnchantmentsConfig.PAYLOAD_SHOT_ALLOW_MOB_LAUNCH.get()) {
            return false;
        }
        if (!CapturedMobItem.hasCapturedEntity(stack)) {
            return false;
        }
        ResourceLocation entityId = CapturedMobItem.getCapturedEntityTypeId(stack);
        if (entityId == null) {
            return false;
        }
        if (LiziEnchantmentsConfig.PAYLOAD_SHOT_ENTITY_BLACKLIST.get().contains(entityId.toString())) {
            return false;
        }
        return BuiltInRegistries.ENTITY_TYPE.getOptional(entityId)
                .map(type -> !LiziEntityHelper.isBossOrProtected(type))
                .orElse(false);
    }

    private static boolean isValidBlockPayload(ItemStack stack) {
        if (!LiziEnchantmentsConfig.PAYLOAD_SHOT_ALLOW_BLOCK_LAUNCH.get()) {
            return false;
        }
        if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem blockItem) || isItemOverrideBlockItem(stack)) {
            return false;
        }

        Block block = blockItem.getBlock();
        ResourceLocation blockId = BuiltInRegistries.BLOCK.getKey(block);
        if (LiziEnchantmentsConfig.PAYLOAD_SHOT_BLOCK_BLACKLIST.get().contains(blockId.toString())) {
            return false;
        }

        BlockState defaultState = block.defaultBlockState();
        if (defaultState.hasBlockEntity() && !LiziEnchantmentsConfig.PAYLOAD_SHOT_ALLOW_BLOCK_ENTITIES.get()) {
            return false;
        }
        return !defaultState.isAir();
    }

    /**
     * 某些物品在原版中继承自 BlockItem，但在万象投射下应按专属物品/原生投射物管线处理：
     * - 细雪桶（SolidBucketItem）：走桶类交互并返还空桶
     * - 重核心（HEAVY_CORE）：走高重力落差重击并孤品保护
     * - 凋灵骷髅头（WITHER_SKELETON_SKULL）：走原版凋灵之首转接（即使 allowBlockEntities=false 也可用）
     * - 钟（BELL）：走远程鸣钟高亮并安全返还（即使 allowBlockEntities=false 也可用）
     */
    private static boolean isItemOverrideBlockItem(ItemStack stack) {
        return stack.getItem() instanceof SolidBucketItem
                || stack.is(Items.HEAVY_CORE)
                || stack.is(Items.WITHER_SKELETON_SKULL)
                || stack.is(Items.BELL);
    }

    /**
     * 校验副手普通物品是否允许作为万象投射弹药（优先级低于生物与普通方块）。
     * 强制跳过箭矢、烟花、盾牌、弓弩及物品黑名单，防止破坏原版弹药逻辑或误射副手保命装备。
     */
    private static boolean isValidItemPayload(ItemStack stack) {
        if (!LiziEnchantmentsConfig.PAYLOAD_SHOT_ALLOW_ITEM_LAUNCH.get()) {
            return false;
        }
        if (stack.isEmpty()) {
            return false;
        }
        Item item = stack.getItem();
        if (item instanceof SpawnEggItem && !LiziEnchantmentsConfig.PAYLOAD_SHOT_ALLOW_SPAWN_EGG_LAUNCH.get()) {
            return false;
        }
        if (item instanceof CapturedMobItem
                || (item instanceof BlockItem && !isItemOverrideBlockItem(stack))
                || item instanceof ArrowItem
                || item instanceof FireworkRocketItem
                || item instanceof ShieldItem
                || item instanceof ProjectileWeaponItem
                || stack.is(Tags.Items.TOOLS_SHIELD)) {
            return false;
        }
        ResourceLocation itemId = BuiltInRegistries.ITEM.getKey(item);
        return !LiziEnchantmentsConfig.PAYLOAD_SHOT_ITEM_BLACKLIST.get().contains(itemId.toString());
    }

    // ==================== (C) 发射替换与多重射击防刷保护 ====================

    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !LiziEnchantmentsConfig.PAYLOAD_SHOT.isEnabled()) {
            return;
        }
        if (!(event.getEntity() instanceof AbstractArrow arrow)
                || arrow instanceof ThrownSwordEntity
                || arrow instanceof ThrownPickaxeEntity
                || arrow instanceof ThrownTrident) {
            return;
        }
        if (!(arrow.getOwner() instanceof Player player)) {
            return;
        }

        ItemStack weapon = arrow.getWeaponItem();
        int payloadLevel = ModEnchantments.getEnchantmentLevel(weapon, ModEnchantments.PAYLOAD_SHOT);
        if (payloadLevel <= 0) {
            return;
        }

        ServerLevel serverLevel = (ServerLevel) event.getLevel();
        long gameTime = serverLevel.getGameTime();
        boolean weightless = LiziEnchantmentsConfig.WEIGHTLESS.isEnabled()
                && ModEnchantments.getEnchantmentLevel(weapon, ModEnchantments.WEIGHTLESS) > 0;
        int homingLevel = (LiziEnchantmentsConfig.HOMING.isEnabled()
                && LiziEnchantmentsConfig.PAYLOAD_SHOT_ALLOW_HOMING_PAYLOAD.get())
                ? ModEnchantments.getEnchantmentLevel(weapon, ModEnchantments.HOMING)
                : 0;
        int bonusLevels = Math.max(0, payloadLevel - 1);
        double velocityMult = 1.0D + bonusLevels * LiziEnchantmentsConfig.PAYLOAD_SHOT_VELOCITY_BONUS_PER_LEVEL.get();
        float damageMult = (float) (1.0D + bonusLevels * LiziEnchantmentsConfig.PAYLOAD_SHOT_DAMAGE_BONUS_PER_LEVEL.get());
        float maxDamageMult = (float) (1.0D + bonusLevels * LiziEnchantmentsConfig.PAYLOAD_SHOT_MAX_DAMAGE_BONUS_PER_LEVEL.get());
        Vec3 rawVel = arrow.getDeltaMovement();
        float chargeFactor = Mth.clamp((float) (rawVel.length() / 3.0D), 0.35F, 1.25F);
        Vec3 launchPos = arrow.position();
        Vec3 launchVel = rawVel.scale(velocityMult);

        TickLaunchState existing = TICK_LAUNCH_STATES.get(player.getUUID());
        if (existing != null && existing.gameTime == gameTime) {
            // 同一 Tick 内的第 2+ 支箭（多重射击侧翼弹道）
            existing.count++;
            if (existing.mode == LaunchMode.MOB) {
                // 生物模式严禁复制生物：直接取消多余侧翼箭矢
                event.setCanceled(true);
            } else if (existing.mode == LaunchMode.BLOCK && existing.blockState != null) {
                // 方块模式次级弹道：canPlaceBlock = false，按 multishotSecondaryDamageMultiplier 缩放伤害并在命中时碎裂为粒子
                float secondaryDamageMult = damageMult
                        * (float) LiziEnchantmentsConfig.PAYLOAD_SHOT_MULTISHOT_SECONDARY_DAMAGE_MULTIPLIER.get().doubleValue();
                ThrownBlockEntity secondary = new ThrownBlockEntity(
                        serverLevel,
                        player,
                        existing.blockState,
                        ItemStack.EMPTY,
                        false,
                        weightless,
                        secondaryDamageMult,
                        false,
                        homingLevel
                );
                secondary.setMaxDamageMultiplier(maxDamageMult);
                secondary.setPos(launchPos);
                secondary.setDeltaMovement(launchVel);
                serverLevel.addFreshEntity(secondary);
                event.setCanceled(true);
            } else if (existing.mode == LaunchMode.ITEM) {
                // 原生投射物或仅主弹道物品（刷怪蛋/桶/船/矿车/终局奇物/三叉戟/珍珠等）侧翼直接跳过，严禁刷物或重复触发
                if (existing.primaryOnly || existing.itemPayload == null || existing.itemPayload.isEmpty()) {
                    event.setCanceled(true);
                    return;
                }
                // 普通物品次级弹道：primary = false，伤害按次级倍率缩放且绝不掉落/复制装备
                float secondaryDamageMult = damageMult
                        * (float) LiziEnchantmentsConfig.PAYLOAD_SHOT_MULTISHOT_SECONDARY_DAMAGE_MULTIPLIER.get().doubleValue();
                PayloadItemBehavior secondaryBehavior = PayloadBehaviorRegistry.resolve(existing.itemPayload);
                Vec3 itemVel = launchVel.scale(secondaryBehavior.launchSpeedMultiplier(existing.itemPayload));
                ThrownItemPayloadEntity secondaryItem = new ThrownItemPayloadEntity(
                        serverLevel,
                        player,
                        existing.itemPayload,
                        false,
                        true,
                        weightless,
                        secondaryDamageMult,
                        chargeFactor,
                        homingLevel
                );
                secondaryItem.setMaxDamageMultiplier(maxDamageMult);
                secondaryItem.setPos(launchPos);
                secondaryItem.setLaunchY(launchPos.y);
                secondaryItem.setDeltaMovement(itemVel);
                serverLevel.addFreshEntity(secondaryItem);
                event.setCanceled(true);
            }
            return;
        }

        // 同 Tick 第 1 支箭（主弹道）：按优先级检查副手载荷（生物 > 方块 > 普通物品）
        ItemStack offhand = player.getOffhandItem();
        if (isValidMobPayload(offhand)) {
            ItemStack mobStack = offhand.copyWithCount(1);
            boolean launched = launchCapturedMob(serverLevel, player, mobStack, launchPos, launchVel, weightless, damageMult, homingLevel);
            if (launched) {
                if (!player.hasInfiniteMaterials()) {
                    offhand.shrink(1);
                }
                TICK_LAUNCH_STATES.put(player.getUUID(), new TickLaunchState(gameTime, LaunchMode.MOB, null, null, false));
                event.setCanceled(true);
            }
            return;
        }

        if (isValidBlockPayload(offhand)) {
            BlockItem blockItem = (BlockItem) offhand.getItem();
            BlockState blockState = blockItem.getBlock().defaultBlockState();
            ItemStack blockStack = offhand.copyWithCount(1);

            launchPrimaryBlock(serverLevel, player, blockState, blockStack, launchPos, launchVel, weightless, damageMult, maxDamageMult, homingLevel);
            if (!player.hasInfiniteMaterials()) {
                offhand.shrink(1);
            }
            TICK_LAUNCH_STATES.put(player.getUUID(), new TickLaunchState(gameTime, LaunchMode.BLOCK, blockState, null, false));
            event.setCanceled(true);
            return;
        }

        if (isValidItemPayload(offhand)) {
            ItemStack itemCopy = offhand.copyWithCount(1);
            boolean creative = player.hasInfiniteMaterials();
            boolean nativeForwarded = tryLaunchNativeProjectile(
                    serverLevel, player, itemCopy, creative, launchPos, launchVel, arrow.getYRot(), arrow.getXRot(), weightless, homingLevel
            );
            boolean primaryOnly = nativeForwarded;
            if (!nativeForwarded) {
                PayloadItemBehavior behavior = PayloadBehaviorRegistry.resolve(itemCopy);
                primaryOnly = behavior.primaryOnlyMultishot(itemCopy);
                Vec3 itemVel = launchVel.scale(behavior.launchSpeedMultiplier(itemCopy));
                ThrownItemPayloadEntity thrownItem = new ThrownItemPayloadEntity(
                        serverLevel,
                        player,
                        itemCopy,
                        true,
                        creative,
                        weightless,
                        damageMult,
                        chargeFactor,
                        homingLevel
                );
                thrownItem.setMaxDamageMultiplier(maxDamageMult);
                thrownItem.setPos(launchPos);
                thrownItem.setLaunchY(launchPos.y);
                thrownItem.setDeltaMovement(itemVel);
                serverLevel.addFreshEntity(thrownItem);
            }
            if (!creative) {
                offhand.shrink(1);
            }
            TICK_LAUNCH_STATES.put(player.getUUID(), new TickLaunchState(gameTime, LaunchMode.ITEM, null, itemCopy, primaryOnly));
            event.setCanceled(true);
        }
    }

    private static void launchPrimaryBlock(
            ServerLevel level,
            Player player,
            BlockState blockState,
            ItemStack sourceStack,
            Vec3 pos,
            Vec3 vel,
            boolean weightless,
            float damageMult,
            float maxDamageMult,
            int homingLevel
    ) {
        // 重火力特例：TNT 发射
        if (blockState.is(Blocks.TNT)) {
            int fuseTicks = LiziEnchantmentsConfig.PAYLOAD_SHOT_TNT_FUSE_TICKS.get();
            if (fuseTicks > 0) {
                PrimedTnt tnt = new PrimedTnt(level, pos.x, pos.y, pos.z, player);
                tnt.setFuse(fuseTicks);
                tnt.setDeltaMovement(vel);
                if (weightless) {
                    tnt.setNoGravity(true);
                }
                int weightlessTicks = weightless ? LiziEnchantmentsConfig.WEIGHTLESS_MAX_NO_GRAVITY_TICKS.get() : 0;
                if (homingLevel > 0 || weightlessTicks > 0) {
                    tnt.setData(ModAttachments.HOMING_PROJECTILE_DATA,
                            new HomingProjectileAttachment(player.getUUID(), homingLevel, weightlessTicks));
                }
                level.addFreshEntity(tnt);
                level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.TNT_PRIMED, SoundSource.BLOCKS, 1.0F, 1.0F);
                return;
            }
            // fuseTicks == 0：以撞击即爆模式发射 ThrownBlockEntity
            ThrownBlockEntity impactTnt = new ThrownBlockEntity(
                    level, player, blockState, sourceStack, true, weightless, damageMult, true, homingLevel
            );
            impactTnt.setMaxDamageMultiplier(maxDamageMult);
            impactTnt.setPos(pos);
            impactTnt.setDeltaMovement(vel);
            level.addFreshEntity(impactTnt);
            level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.TNT_PRIMED, SoundSource.BLOCKS, 0.9F, 1.25F);
            return;
        }

        ThrownBlockEntity thrownBlock = new ThrownBlockEntity(
                level, player, blockState, sourceStack, true, weightless, damageMult, false, homingLevel
        );
        thrownBlock.setMaxDamageMultiplier(maxDamageMult);
        thrownBlock.setPos(pos);
        thrownBlock.setDeltaMovement(vel);
        level.addFreshEntity(thrownBlock);
    }

    /**
     * 原生投射物转接（仅主弹道调用）：
     * - 喷溅/滞留药水 -> ThrownPotion（保留完整 ItemStack 兼容模组药水）
     * - 附魔之瓶 -> ThrownExperienceBottle
     * - 末影珍珠 -> ThrownEnderpearl（继承弓箭高初速）
     * - 风弹 -> 1.21.1 原生 WindCharge
     * - 三叉戟 -> 原版 ThrownTrident（完整保留忠诚/引雷/穿刺）
     * - 凋灵骷髅头 -> 原版 WitherSkull（默认遵循防炸地形保护）
     * - 雪球 / 鸡蛋 -> 原版高速 Snowball / ThrownEgg
     * - 末影之眼 -> 原版 EyeOfEnder（自动指向最近要塞）
     */
    private static boolean tryLaunchNativeProjectile(
            ServerLevel level,
            Player player,
            ItemStack itemStack,
            boolean creative,
            Vec3 pos,
            Vec3 vel,
            float yRot,
            float xRot,
            boolean weightless,
            int homingLevel
    ) {
        Item item = itemStack.getItem();
        int weightlessTicks = weightless ? LiziEnchantmentsConfig.WEIGHTLESS_MAX_NO_GRAVITY_TICKS.get() : 0;

        if (item instanceof SplashPotionItem || item instanceof LingeringPotionItem) {
            ThrownPotion potion = new ThrownPotion(level, player);
            potion.setItem(itemStack);
            potion.setPos(pos);
            potion.setDeltaMovement(vel);
            potion.setYRot(yRot);
            potion.setXRot(xRot);
            applyWeightlessAndHoming(potion, player.getUUID(), weightless, weightlessTicks, homingLevel);
            level.addFreshEntity(potion);
            level.playSound(null, pos.x, pos.y, pos.z,
                    item instanceof LingeringPotionItem ? SoundEvents.LINGERING_POTION_THROW : SoundEvents.SPLASH_POTION_THROW,
                    SoundSource.PLAYERS, 0.7F, 0.9F);
            return true;
        }

        if (item instanceof ExperienceBottleItem) {
            ThrownExperienceBottle bottle = new ThrownExperienceBottle(level, player);
            bottle.setItem(itemStack);
            bottle.setPos(pos);
            bottle.setDeltaMovement(vel);
            bottle.setYRot(yRot);
            bottle.setXRot(xRot);
            applyWeightlessAndHoming(bottle, player.getUUID(), weightless, weightlessTicks, homingLevel);
            level.addFreshEntity(bottle);
            level.playSound(null, pos.x, pos.y, pos.z,
                    SoundEvents.EXPERIENCE_BOTTLE_THROW, SoundSource.PLAYERS, 0.7F, 0.9F);
            return true;
        }

        if (item instanceof EnderpearlItem) {
            ThrownEnderpearl pearl = new ThrownEnderpearl(level, player);
            pearl.setItem(itemStack);
            pearl.setPos(pos);
            pearl.setDeltaMovement(vel);
            pearl.setYRot(yRot);
            pearl.setXRot(xRot);
            applyWeightlessAndHoming(pearl, player.getUUID(), weightless, weightlessTicks, homingLevel);
            level.addFreshEntity(pearl);
            level.playSound(null, pos.x, pos.y, pos.z,
                    SoundEvents.ENDER_PEARL_THROW, SoundSource.PLAYERS, 0.75F, 0.9F);
            return true;
        }

        if (item instanceof WindChargeItem) {
            WindCharge windCharge = new WindCharge(player, level, pos.x, pos.y, pos.z);
            windCharge.setDeltaMovement(vel);
            windCharge.setYRot(yRot);
            windCharge.setXRot(xRot);
            if (homingLevel > 0) {
                windCharge.setData(ModAttachments.HOMING_PROJECTILE_DATA,
                        new HomingProjectileAttachment(player.getUUID(), homingLevel, 0));
            }
            level.addFreshEntity(windCharge);
            level.playSound(null, pos.x, pos.y, pos.z,
                    SoundEvents.WIND_CHARGE_THROW, SoundSource.PLAYERS, 0.75F, 1.0F);
            return true;
        }

        if (item instanceof TridentItem) {
            ThrownTrident trident = new ThrownTrident(level, player, itemStack);
            trident.setPos(pos);
            trident.setDeltaMovement(vel);
            trident.setYRot(yRot);
            trident.setXRot(xRot);
            trident.pickup = creative ? AbstractArrow.Pickup.CREATIVE_ONLY : AbstractArrow.Pickup.ALLOWED;
            applyWeightlessAndHoming(trident, player.getUUID(), weightless, weightlessTicks, homingLevel);
            level.addFreshEntity(trident);
            level.playSound(null, pos.x, pos.y, pos.z,
                    SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 1.0F, 1.0F);
            return true;
        }

        if (itemStack.is(Items.WITHER_SKELETON_SKULL)) {
            Vec3 dir = vel.lengthSqr() > 1.0E-5D ? vel.normalize() : player.getLookAngle().normalize();
            WitherSkull skull = new WitherSkull(level, player, dir);
            skull.setPos(pos);
            skull.setDeltaMovement(vel.scale(0.65D));
            if (!LiziEnchantmentsConfig.PAYLOAD_SHOT_ALLOW_DESTRUCTIVE_ENDGAME_EXPLOSIONS.get()) {
                skull.getPersistentData().putBoolean(TAG_NO_BLOCK_GRIEF, true);
            }
            if (homingLevel > 0) {
                skull.setData(ModAttachments.HOMING_PROJECTILE_DATA,
                        new HomingProjectileAttachment(player.getUUID(), homingLevel, 0));
            }
            level.addFreshEntity(skull);
            level.playSound(null, pos.x, pos.y, pos.z,
                    SoundEvents.WITHER_SHOOT, SoundSource.PLAYERS, 0.9F, 1.1F);
            return true;
        }

        if (item instanceof SnowballItem) {
            Snowball snowball = new Snowball(level, player);
            snowball.setItem(itemStack);
            snowball.setPos(pos);
            snowball.setDeltaMovement(vel);
            snowball.setYRot(yRot);
            snowball.setXRot(xRot);
            applyWeightlessAndHoming(snowball, player.getUUID(), weightless, weightlessTicks, homingLevel);
            level.addFreshEntity(snowball);
            level.playSound(null, pos.x, pos.y, pos.z,
                    SoundEvents.SNOWBALL_THROW, SoundSource.PLAYERS, 0.7F, 1.05F);
            return true;
        }

        if (item instanceof EggItem) {
            ThrownEgg egg = new ThrownEgg(level, player);
            egg.setItem(itemStack);
            egg.setPos(pos);
            egg.setDeltaMovement(vel);
            egg.setYRot(yRot);
            egg.setXRot(xRot);
            applyWeightlessAndHoming(egg, player.getUUID(), weightless, weightlessTicks, homingLevel);
            level.addFreshEntity(egg);
            level.playSound(null, pos.x, pos.y, pos.z,
                    SoundEvents.EGG_THROW, SoundSource.PLAYERS, 0.7F, 1.05F);
            return true;
        }

        if (item instanceof EnderEyeItem) {
            BlockPos stronghold = level.findNearestMapStructure(
                    StructureTags.EYE_OF_ENDER_LOCATED, player.blockPosition(), 100, false);
            EyeOfEnder eye = new EyeOfEnder(level, pos.x, pos.y, pos.z);
            eye.setItem(itemStack);
            if (stronghold != null) {
                eye.signalTo(stronghold);
            } else {
                Vec3 targetPos = pos.add(vel.normalize().scale(24.0D));
                eye.signalTo(BlockPos.containing(targetPos));
            }
            level.addFreshEntity(eye);
            level.playSound(null, pos.x, pos.y, pos.z,
                    SoundEvents.ENDER_EYE_LAUNCH, SoundSource.PLAYERS, 0.9F, 1.05F);
            return true;
        }

        return false;
    }

    private static void applyWeightlessAndHoming(
            Entity entity,
            UUID shooterUuid,
            boolean weightless,
            int weightlessTicks,
            int homingLevel
    ) {
        if (weightless) {
            entity.setNoGravity(true);
        }
        if (homingLevel > 0 || weightlessTicks > 0) {
            entity.setData(ModAttachments.HOMING_PROJECTILE_DATA,
                    new HomingProjectileAttachment(shooterUuid, homingLevel, weightlessTicks));
        }
    }

    private static boolean launchCapturedMob(
            ServerLevel level,
            Player player,
            ItemStack mobStack,
            Vec3 pos,
            Vec3 vel,
            boolean weightless,
            float damageMult,
            int homingLevel
    ) {
        Vec3 forward = vel.lengthSqr() > 1.0E-5D ? vel.normalize() : player.getLookAngle();
        Vec3 spawnPos = player.getEyePosition().add(forward.scale(0.6D)).subtract(0.0D, 0.35D, 0.0D);

        Entity spawned = CapturedMobItem.spawnCapturedEntity(level, mobStack, spawnPos, player.getYRot(), player.getXRot());
        if (spawned == null) {
            return false;
        }

        spawned.setDeltaMovement(vel);
        spawned.hurtMarked = true;

        int noGravityTicks = 0;
        if (weightless) {
            spawned.setNoGravity(true);
            noGravityTicks = LiziEnchantmentsConfig.WEIGHTLESS_MAX_NO_GRAVITY_TICKS.get();
        }

        boolean igniteCreepers = LiziEnchantmentsConfig.PAYLOAD_SHOT_IGNITE_LAUNCHED_CREEPERS.get();
        if (igniteCreepers && spawned instanceof Creeper creeper) {
            creeper.ignite();
        }

        LaunchedMobAttachment attachment = new LaunchedMobAttachment(
                player.getUUID(),
                0,
                false,
                noGravityTicks,
                damageMult,
                igniteCreepers,
                homingLevel
        );
        spawned.setData(ModAttachments.LAUNCHED_MOB_DATA, attachment);
        return true;
    }

    // ==================== (D) 被发射生物与 TNT 的飞行物理、寻踪与碰撞 ====================

    public static void onEntityTickPost(EntityTickEvent.Post event) {
        Entity entity = event.getEntity();
        if (entity.level().isClientSide()) {
            return;
        }

        // 1. 接管带寻踪/失重附件的 PrimedTnt 及原生转接投射物（药水、附魔之瓶、末影珍珠、风弹等）
        if ((entity instanceof PrimedTnt || entity instanceof Projectile)
                && entity.hasData(ModAttachments.HOMING_PROJECTILE_DATA)) {
            HomingProjectileAttachment homingData = entity.getData(ModAttachments.HOMING_PROJECTILE_DATA);
            if (homingData.getWeightlessTicks() > 0 && !(entity instanceof AbstractWindCharge)) {
                if (homingData.decrementWeightlessTicks() <= 0) {
                    entity.setNoGravity(false);
                }
            }
            if (homingData.getHomingLevel() > 0
                    && !entity.onGround()
                    && LiziEnchantmentsConfig.HOMING.isEnabled()
                    && LiziEnchantmentsConfig.PAYLOAD_SHOT_ALLOW_HOMING_PAYLOAD.get()) {
                Entity owner = null;
                if (entity instanceof PrimedTnt tnt) {
                    owner = tnt.getOwner();
                } else if (entity instanceof Projectile proj) {
                    owner = proj.getOwner();
                }
                if (owner == null && homingData.getShooterUuid() != null && entity.level() instanceof ServerLevel sl) {
                    owner = sl.getPlayerByUUID(homingData.getShooterUuid());
                }
                HomingHelper.applyHomingSteering(entity, owner, homingData.getShooterUuid(), homingData.getHomingLevel(), false);
            }
            if (homingData.getHomingLevel() <= 0 && homingData.getWeightlessTicks() <= 0) {
                entity.removeData(ModAttachments.HOMING_PROJECTILE_DATA);
            }
            return;
        }

        // 2. 处理被发射生物的飞行、寻踪与碰撞
        if (!(entity instanceof Mob mob) || !mob.hasData(ModAttachments.LAUNCHED_MOB_DATA)) {
            return;
        }

        LaunchedMobAttachment data = mob.getData(ModAttachments.LAUNCHED_MOB_DATA);
        int ticks = data.incrementFlightTicks();

        // 失重倒计时恢复重力
        if (data.getNoGravityTicks() > 0) {
            if (data.decrementNoGravityTicks() <= 0) {
                mob.setNoGravity(false);
            }
        }

        // 飞行中检测与周围其他 LivingEntity 碰撞并结算动能伤害
        if (!data.hasImpacted() && ticks >= 2) {
            handleMobMidairCollision(mob, data);
        }

        // 落地、撞墙、入水或飞行超过 100 Tick 后解除飞行状态并恢复正常重力
        boolean shouldEndFlight = ticks > MAX_MOB_FLIGHT_TICKS
                || (ticks > 3 && (mob.onGround() || mob.horizontalCollision || mob.verticalCollision || mob.isInWater()));

        if (shouldEndFlight) {
            if (!data.hasImpacted() && (mob.horizontalCollision || mob.verticalCollision)) {
                data.setHasImpacted(true);
                if (data.shouldIgniteCreeper() && mob instanceof Creeper creeper) {
                    creeper.ignite();
                }
            }
            mob.setNoGravity(false);
            mob.removeData(ModAttachments.LAUNCHED_MOB_DATA);
            return;
        }

        // 适度抵消原版生物过高的水平空气阻力（0.91 -> 接近 0.98），保持顺滑抛物线飞行手感
        Vec3 vel = mob.getDeltaMovement();
        if (vel.horizontalDistanceSqr() > 0.01D && vel.horizontalDistanceSqr() < 25.0D) {
            double boost = 1.075D;
            mob.setDeltaMovement(vel.x * boost, vel.y, vel.z * boost);
            mob.hurtMarked = true;
        }

        // 寻踪适配：未碰撞前对飞行中的生物执行平滑速度向量插值
        if (!data.hasImpacted()
                && data.getHomingLevel() > 0
                && LiziEnchantmentsConfig.HOMING.isEnabled()
                && LiziEnchantmentsConfig.PAYLOAD_SHOT_ALLOW_HOMING_PAYLOAD.get()) {
            Entity owner = (data.getShooterUuid() != null && mob.level() instanceof ServerLevel sl)
                    ? sl.getPlayerByUUID(data.getShooterUuid())
                    : null;
            HomingHelper.applyHomingSteering(mob, owner, data.getShooterUuid(), data.getHomingLevel(), false);
        }
    }

    private static void handleMobMidairCollision(Mob projectileMob, LaunchedMobAttachment data) {
        Level level = projectileMob.level();
        UUID shooterUuid = data.getShooterUuid();
        AABB hitBox = projectileMob.getBoundingBox().inflate(0.35D);

        List<LivingEntity> victims = level.getEntitiesOfClass(
                LivingEntity.class,
                hitBox,
                candidate -> candidate != projectileMob
                        && candidate.isAlive()
                        && !candidate.isSpectator()
                        && (shooterUuid == null || !shooterUuid.equals(candidate.getUUID()))
        );

        if (victims.isEmpty()) {
            return;
        }

        LivingEntity victim = victims.get(0);
        Vec3 vel = projectileMob.getDeltaMovement();
        double speed = vel.length();
        float damage = Math.max(3.0F, (float) (speed * 6.0D)) * data.getDamageMultiplier();

        Player shooter = (shooterUuid != null && level instanceof ServerLevel serverLevel)
                ? serverLevel.getPlayerByUUID(shooterUuid)
                : null;
        DamageSource damageSource = shooter != null
                ? projectileMob.damageSources().playerAttack(shooter)
                : projectileMob.damageSources().mobAttack(projectileMob);

        victim.hurt(damageSource, damage);
        Vec3 pushDir = vel.lengthSqr() > 1.0E-5D ? vel.normalize() : Vec3.ZERO;
        victim.push(pushDir.x * 0.85D, 0.3D, pushDir.z * 0.85D);
        victim.hurtMarked = true;

        level.playSound(null, victim.getX(), victim.getY(), victim.getZ(),
                SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 0.9F, 1.0F);

        if (data.shouldIgniteCreeper() && projectileMob instanceof Creeper creeper) {
            creeper.ignite();
        }
        data.setHasImpacted(true);
    }

    private enum LaunchMode {
        MOB,
        BLOCK,
        ITEM
    }

    private static final class TickLaunchState {
        final long gameTime;
        final LaunchMode mode;
        @Nullable
        final BlockState blockState;
        @Nullable
        final ItemStack itemPayload;
        final boolean primaryOnly;
        int count = 1;

        TickLaunchState(
                long gameTime,
                LaunchMode mode,
                @Nullable BlockState blockState,
                @Nullable ItemStack itemPayload,
                boolean primaryOnly
        ) {
            this.gameTime = gameTime;
            this.mode = mode;
            this.blockState = blockState;
            this.itemPayload = itemPayload;
            this.primaryOnly = primaryOnly;
        }
    }
}
