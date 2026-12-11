package com.lizi.enchantments.event;

import com.lizi.enchantments.attachment.HomingProjectileAttachment;
import com.lizi.enchantments.attachment.LaunchedMobAttachment;
import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.entity.ThrownBlockEntity;
import com.lizi.enchantments.entity.ThrownPickaxeEntity;
import com.lizi.enchantments.entity.ThrownSwordEntity;
import com.lizi.enchantments.item.CapturedMobItem;
import com.lizi.enchantments.registry.ModAttachments;
import com.lizi.enchantments.registry.ModEnchantments;
import com.lizi.enchantments.util.HomingHelper;
import com.lizi.enchantments.util.LiziEntityHelper;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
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
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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

    /**
     * 记录每个玩家在当前游戏刻（gameTime）已发射的万象投射载荷状态，防止多重射击刷物品/刷生物。
     */
    private static final Map<UUID, TickLaunchState> TICK_LAUNCH_STATES = new ConcurrentHashMap<>();

    private PayloadShotHandler() {
    }

    public static void onServerStopping(ServerStoppingEvent event) {
        TICK_LAUNCH_STATES.clear();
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
        if (isValidMobPayload(offhand) || isValidBlockPayload(offhand)) {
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
        if (stack.isEmpty() || !(stack.getItem() instanceof BlockItem blockItem)) {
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

    // ==================== (C) 发射替换与多重射击防刷保护 ====================

    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !LiziEnchantmentsConfig.PAYLOAD_SHOT.isEnabled()) {
            return;
        }
        if (!(event.getEntity() instanceof AbstractArrow arrow)
                || arrow instanceof ThrownSwordEntity
                || arrow instanceof ThrownPickaxeEntity) {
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
        double velocityMult = 1.0D + Math.max(0, payloadLevel - 1) * 0.2D;
        float damageMult = 1.0F + Math.max(0, payloadLevel - 1) * 0.25F;
        Vec3 launchPos = arrow.position();
        Vec3 launchVel = arrow.getDeltaMovement().scale(velocityMult);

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
                secondary.setPos(launchPos);
                secondary.setDeltaMovement(launchVel);
                serverLevel.addFreshEntity(secondary);
                event.setCanceled(true);
            }
            return;
        }

        // 同 Tick 第 1 支箭（主弹道）：检查副手合法载荷
        ItemStack offhand = player.getOffhandItem();
        if (isValidMobPayload(offhand)) {
            ItemStack mobStack = offhand.copyWithCount(1);
            boolean launched = launchCapturedMob(serverLevel, player, mobStack, launchPos, launchVel, weightless, damageMult, homingLevel);
            if (launched) {
                if (!player.hasInfiniteMaterials()) {
                    offhand.shrink(1);
                }
                TICK_LAUNCH_STATES.put(player.getUUID(), new TickLaunchState(gameTime, LaunchMode.MOB, null));
                event.setCanceled(true);
            }
            return;
        }

        if (isValidBlockPayload(offhand)) {
            BlockItem blockItem = (BlockItem) offhand.getItem();
            BlockState blockState = blockItem.getBlock().defaultBlockState();
            ItemStack blockStack = offhand.copyWithCount(1);

            launchPrimaryBlock(serverLevel, player, blockState, blockStack, launchPos, launchVel, weightless, damageMult, homingLevel);
            if (!player.hasInfiniteMaterials()) {
                offhand.shrink(1);
            }
            TICK_LAUNCH_STATES.put(player.getUUID(), new TickLaunchState(gameTime, LaunchMode.BLOCK, blockState));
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
                if (homingLevel > 0) {
                    tnt.setData(ModAttachments.HOMING_PROJECTILE_DATA, new HomingProjectileAttachment(player.getUUID(), homingLevel));
                }
                level.addFreshEntity(tnt);
                level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.TNT_PRIMED, SoundSource.BLOCKS, 1.0F, 1.0F);
                return;
            }
            // fuseTicks == 0：以撞击即爆模式发射 ThrownBlockEntity
            ThrownBlockEntity impactTnt = new ThrownBlockEntity(
                    level, player, blockState, sourceStack, true, weightless, damageMult, true, homingLevel
            );
            impactTnt.setPos(pos);
            impactTnt.setDeltaMovement(vel);
            level.addFreshEntity(impactTnt);
            level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.TNT_PRIMED, SoundSource.BLOCKS, 0.9F, 1.25F);
            return;
        }

        ThrownBlockEntity thrownBlock = new ThrownBlockEntity(
                level, player, blockState, sourceStack, true, weightless, damageMult, false, homingLevel
        );
        thrownBlock.setPos(pos);
        thrownBlock.setDeltaMovement(vel);
        level.addFreshEntity(thrownBlock);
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

        // 1. 接管带寻踪附件的 PrimedTnt
        if (entity instanceof PrimedTnt tnt && tnt.hasData(ModAttachments.HOMING_PROJECTILE_DATA)) {
            if (!tnt.onGround()
                    && LiziEnchantmentsConfig.HOMING.isEnabled()
                    && LiziEnchantmentsConfig.PAYLOAD_SHOT_ALLOW_HOMING_PAYLOAD.get()) {
                HomingProjectileAttachment homingData = tnt.getData(ModAttachments.HOMING_PROJECTILE_DATA);
                Entity owner = tnt.getOwner();
                if (owner == null && homingData.getShooterUuid() != null && tnt.level() instanceof ServerLevel sl) {
                    owner = sl.getPlayerByUUID(homingData.getShooterUuid());
                }
                HomingHelper.applyHomingSteering(tnt, owner, homingData.getShooterUuid(), homingData.getHomingLevel(), false);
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
        BLOCK
    }

    private static final class TickLaunchState {
        final long gameTime;
        final LaunchMode mode;
        @Nullable
        final BlockState blockState;
        int count = 1;

        TickLaunchState(long gameTime, LaunchMode mode, @Nullable BlockState blockState) {
            this.gameTime = gameTime;
            this.mode = mode;
            this.blockState = blockState;
        }
    }
}
