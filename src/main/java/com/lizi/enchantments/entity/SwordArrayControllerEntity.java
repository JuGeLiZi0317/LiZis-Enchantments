package com.lizi.enchantments.entity;

import com.lizi.enchantments.api.LiziAnimationApi;
import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.event.BladeThrowHandler;
import com.lizi.enchantments.registry.ModEntities;
import com.lizi.enchantments.util.WeaponDamageHelper;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 剑阵主控实体（lizi_enchantments:sword_array_controller）。
 * 单真身 + 多虚影架构：全流程唯一持有真实 ItemStack，严格防刷物品与防丢剑。
 * 状态机：DEPLOYING -> ACTIVE -> MERGING -> RETURNING。
 */
public class SwordArrayControllerEntity extends Entity {
    public static final int STATE_DEPLOYING = 0;
    public static final int STATE_ACTIVE = 1;
    public static final int STATE_MERGING = 2;
    public static final int STATE_RETURNING = 3;

    private static final int MAX_DEPLOY_TICKS = 10;
    /** 万剑归一第一阶段：展环聚势、剑锋指心的时长（0.6 秒） */
    public static final int MERGE_GATHER_TICKS = 12;
    /** 万剑归一第二阶段：螺旋向心收拢的时长（1.1 秒） */
    public static final int MERGE_CONVERGE_TICKS = 22;
    private static final int MERGE_TOTAL_TARGET_TICKS = MERGE_GATHER_TICKS + MERGE_CONVERGE_TICKS;
    private static final int MAX_MERGE_TICKS = 48;
    private static final double MERGE_ARRIVAL_DIST_SQR = 0.55D * 0.55D;

    private static final EntityDataAccessor<ItemStack> DATA_SWORD_STACK =
            SynchedEntityData.defineId(SwordArrayControllerEntity.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<Integer> DATA_STATE =
            SynchedEntityData.defineId(SwordArrayControllerEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_MERGE_PROGRESS =
            SynchedEntityData.defineId(SwordArrayControllerEntity.class, EntityDataSerializers.FLOAT);

    /**
     * 服务端活跃剑阵索引，用于 O(1) 响应玩家主动召回与停服清理。
     */
    private static final Set<SwordArrayControllerEntity> ACTIVE_CONTROLLERS = ConcurrentHashMap.newKeySet();

    // 客户端拖尾历史（部署与返还飞行阶段使用）
    public final Deque<Vec3> clientTrailPositions = new ArrayDeque<>();

    private ItemStack realSwordStack = new ItemStack(Items.IRON_SWORD);
    private boolean creativeCopy = false;
    @Nullable
    private UUID ownerUuid;
    private int originalSlot = -1;
    private int swordImmortalLevel = 1;
    private int stateTicks = 0;
    private int remainingActiveTicks = 100;
    private boolean broken = false;
    private final List<UUID> phantomUuids = new ArrayList<>();

    public SwordArrayControllerEntity(EntityType<? extends SwordArrayControllerEntity> entityType, Level level) {
        super(entityType, level);
        this.noPhysics = true;
    }

    public SwordArrayControllerEntity(
            Level level,
            Player owner,
            ItemStack swordStack,
            int swordImmortalLevel,
            int originalSlot,
            boolean creativeCopy
    ) {
        this(ModEntities.SWORD_ARRAY_CONTROLLER.get(), level);
        this.ownerUuid = owner.getUUID();
        this.realSwordStack = swordStack.copy();
        this.swordImmortalLevel = Math.max(1, swordImmortalLevel);
        this.originalSlot = originalSlot;
        this.creativeCopy = creativeCopy;
        this.remainingActiveTicks = LiziEnchantmentsConfig.SWORD_ARRAY_DURATION_BASE_TICKS.get()
                + this.swordImmortalLevel * LiziEnchantmentsConfig.SWORD_ARRAY_DURATION_PER_LEVEL_TICKS.get();
        this.entityData.set(DATA_SWORD_STACK, swordStack.copy());
        this.entityData.set(DATA_STATE, STATE_DEPLOYING);

        Vec3 startPos = owner.getEyePosition().add(owner.getLookAngle().scale(0.6D));
        this.setPos(startPos);
        Vec3 launchVel = owner.getLookAngle().normalize().scale(1.55D);
        this.setDeltaMovement(launchVel);
        this.updateFacingFromVelocity(launchVel);
    }

    public static void clearServerCache() {
        ACTIVE_CONTROLLERS.clear();
    }

    public static boolean recallActiveArraysForPlayer(ServerPlayer player) {
        boolean recalledAny = false;
        UUID playerId = player.getUUID();
        for (SwordArrayControllerEntity controller : ACTIVE_CONTROLLERS) {
            if (controller.isAlive()
                    && playerId.equals(controller.ownerUuid)
                    && (controller.getArrayState() == STATE_ACTIVE || controller.getArrayState() == STATE_DEPLOYING)) {
                controller.requestRecall();
                recalledAny = true;
            }
        }
        if (recalledAny) {
            LiziAnimationApi.playAnimation(player, BladeThrowHandler.ANIM_SWORD_ARRAY_RECALL, 0.06F);
        }
        return recalledAny;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_SWORD_STACK, new ItemStack(Items.IRON_SWORD));
        builder.define(DATA_STATE, STATE_DEPLOYING);
        builder.define(DATA_MERGE_PROGRESS, 0.0F);
    }

    public ItemStack getDisplaySwordStack() {
        return this.entityData.get(DATA_SWORD_STACK);
    }

    public int getArrayState() {
        return this.entityData.get(DATA_STATE);
    }

    public int getStateTicks() {
        return this.stateTicks;
    }

    public float getMergeProgress() {
        return this.entityData.get(DATA_MERGE_PROGRESS);
    }

    private void setArrayState(int newState) {
        this.entityData.set(DATA_STATE, newState);
        this.stateTicks = 0;
        this.entityData.set(DATA_MERGE_PROGRESS, 0.0F);
        if (newState == STATE_MERGING && this.level() instanceof ServerLevel serverLevel) {
            // 万剑归一起势提示音与核心聚灵粒子
            serverLevel.playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.9F, 1.15F);
            serverLevel.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 0.45D, this.getZ(),
                    12, 0.55D, 0.35D, 0.55D, 0.04D);
        }
    }

    @Nullable
    public UUID getOwnerUuid() {
        return this.ownerUuid;
    }

    @Nullable
    public Player getOwnerInSameLevel() {
        if (this.ownerUuid == null) {
            return null;
        }
        return this.level().getPlayerByUUID(this.ownerUuid);
    }

    public boolean isBroken() {
        return this.broken;
    }

    public void requestRecall() {
        int state = this.getArrayState();
        if (state == STATE_DEPLOYING) {
            // 尚未分裂出虚影，直接进入返还
            this.setArrayState(STATE_RETURNING);
        } else if (state == STATE_ACTIVE) {
            this.setArrayState(STATE_MERGING);
        }
    }

    @Override
    public void onAddedToLevel() {
        super.onAddedToLevel();
        if (!this.level().isClientSide()) {
            ACTIVE_CONTROLLERS.add(this);
        }
    }

    @Override
    public void onRemovedFromLevel() {
        super.onRemovedFromLevel();
        if (!this.level().isClientSide()) {
            ACTIVE_CONTROLLERS.remove(this);
        }
    }

    @Override
    public void tick() {
        super.tick();
        this.stateTicks++;

        if (this.level().isClientSide()) {
            tickClientVisuals();
            return;
        }

        if (this.broken) {
            destroyAllPhantoms((ServerLevel) this.level());
            this.discard();
            return;
        }

        ServerLevel serverLevel = (ServerLevel) this.level();

        // 防掉虚空保护
        if (this.getY() < serverLevel.getMinBuildHeight() + 1.0D && this.getArrayState() != STATE_RETURNING) {
            this.setPos(this.getX(), serverLevel.getMinBuildHeight() + 1.0D, this.getZ());
            destroyAllPhantoms(serverLevel);
            this.setArrayState(STATE_RETURNING);
        }

        switch (this.getArrayState()) {
            case STATE_DEPLOYING -> tickDeploying(serverLevel);
            case STATE_ACTIVE -> tickActive(serverLevel);
            case STATE_MERGING -> tickMerging(serverLevel);
            case STATE_RETURNING -> tickReturning(serverLevel);
            default -> this.setArrayState(STATE_RETURNING);
        }
    }

    private void tickClientVisuals() {
        Vec3 pos = this.position();
        Vec3 vel = this.getDeltaMovement();
        if (vel.lengthSqr() > 1.0E-5D) {
            this.setPos(pos.add(vel));
            this.updateFacingFromVelocity(vel);
        }

        int maxTrail = LiziEnchantmentsConfig.SWORD_ARRAY_TRAIL_LENGTH.get();
        int state = this.getArrayState();
        if ((state == STATE_DEPLOYING || state == STATE_RETURNING) && maxTrail > 0) {
            this.clientTrailPositions.addFirst(this.position().add(0.0D, 0.3D, 0.0D));
            while (this.clientTrailPositions.size() > maxTrail) {
                this.clientTrailPositions.removeLast();
            }
        } else {
            this.clientTrailPositions.clear();
        }
    }

    private void tickDeploying(ServerLevel level) {
        Vec3 pos = this.position();
        Vec3 vel = this.getDeltaMovement();
        Vec3 nextPos = pos.add(vel);

        HitResult blockHit = level.clip(new ClipContext(
                pos, nextPos, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this
        ));

        boolean hitBlock = blockHit.getType() != HitResult.Type.MISS;
        if (hitBlock) {
            Vec3 hitLoc = blockHit.getLocation();
            this.setPos(hitLoc.x, hitLoc.y + 0.8D, hitLoc.z);
        } else {
            this.setPos(nextPos);
            this.updateFacingFromVelocity(vel);
        }

        boolean hitEntity = !level.getEntitiesOfClass(
                LivingEntity.class,
                this.getBoundingBox().inflate(0.35D),
                e -> e.isAlive() && (this.ownerUuid == null || !this.ownerUuid.equals(e.getUUID()))
        ).isEmpty();

        if (hitBlock || hitEntity || this.stateTicks >= MAX_DEPLOY_TICKS) {
            deploySwordArray(level);
        }
    }

    private void deploySwordArray(ServerLevel level) {
        this.setDeltaMovement(Vec3.ZERO);
        this.setArrayState(STATE_ACTIVE);
        this.phantomUuids.clear();

        int bladeCount = LiziEnchantmentsConfig.SWORD_ARRAY_BLADES_BASE.get()
                + this.swordImmortalLevel * LiziEnchantmentsConfig.SWORD_ARRAY_BLADES_PER_LEVEL.get();
        bladeCount = Mth.clamp(bladeCount, 1, 25);

        for (int i = 0; i < bladeCount; i++) {
            PhantomBladeEntity phantom = new PhantomBladeEntity(
                    level,
                    this,
                    this.realSwordStack,
                    i,
                    bladeCount
            );
            double angle = (Math.PI * 2.0D * i) / bladeCount;
            double spawnX = this.getX() + Math.cos(angle) * 1.4D;
            double spawnY = this.getY() + 0.5D;
            double spawnZ = this.getZ() + Math.sin(angle) * 1.4D;
            phantom.setPos(spawnX, spawnY, spawnZ);
            if (level.addFreshEntity(phantom)) {
                this.phantomUuids.add(phantom.getUUID());
            }
        }

        level.playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 1.0F, 1.35F);
        level.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY() + 0.3D, this.getZ(),
                18, 0.7D, 0.35D, 0.7D, 0.08D);
    }

    private void tickActive(ServerLevel level) {
        this.remainingActiveTicks--;
        if (this.remainingActiveTicks <= 0 || !LiziEnchantmentsConfig.SWORD_ARRAY.isEnabled()) {
            this.setArrayState(STATE_MERGING);
            return;
        }

        Player owner = this.getOwnerInSameLevel();
        if (owner == null || !owner.isAlive() || owner.isSpectator()) {
            this.setArrayState(STATE_MERGING);
            return;
        }

        // 若玩家远离超过 searchRadius * 1.5，平滑牵引锚点跟随至玩家上方
        double followDist = LiziEnchantmentsConfig.SWORD_ARRAY_SEARCH_RADIUS.get() * 1.5D;
        if (this.distanceToSqr(owner) > followDist * followDist) {
            Vec3 desired = owner.position().add(0.0D, 2.4D, 0.0D);
            Vec3 toDesired = desired.subtract(this.position());
            Vec3 move = toDesired.normalize().scale(Math.min(0.85D, toDesired.length() * 0.2D));
            this.setDeltaMovement(move);
            this.setPos(this.position().add(move));
        } else {
            this.setDeltaMovement(Vec3.ZERO);
        }
    }

    private void tickMerging(ServerLevel level) {
        this.setDeltaMovement(Vec3.ZERO);
        Vec3 corePos = this.position().add(0.0D, 0.45D, 0.0D);
        float progress = Mth.clamp((float) this.stateTicks / (float) MERGE_TOTAL_TARGET_TICKS, 0.0F, 1.0F);
        this.entityData.set(DATA_MERGE_PROGRESS, progress);

        if (this.stateTicks % 3 == 0) {
            double spread = 0.65D * (1.0D - progress * 0.65D);
            level.sendParticles(ParticleTypes.END_ROD, corePos.x, corePos.y, corePos.z,
                    3, spread, 0.25D, spread, 0.02D);
        }

        boolean allArrived = true;
        for (UUID uuid : this.phantomUuids) {
            Entity entity = level.getEntity(uuid);
            if (entity instanceof PhantomBladeEntity phantom && phantom.isAlive()) {
                if (phantom.position().distanceToSqr(corePos) > MERGE_ARRIVAL_DIST_SQR) {
                    allArrived = false;
                }
            }
        }

        // 保证完整播放展环 -> 螺旋向心收拢的“万剑归一”演出后，再于核心合剑归主
        if ((this.stateTicks >= MERGE_TOTAL_TARGET_TICKS && allArrived) || this.stateTicks >= MAX_MERGE_TICKS) {
            destroyAllPhantoms(level);
            level.playSound(null, corePos.x, corePos.y, corePos.z,
                    SoundEvents.TRIDENT_RETURN, SoundSource.PLAYERS, 1.0F, 1.25F);
            level.playSound(null, corePos.x, corePos.y, corePos.z,
                    SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.75F, 1.5F);
            level.sendParticles(ParticleTypes.ENCHANTED_HIT, corePos.x, corePos.y, corePos.z,
                    22, 0.45D, 0.45D, 0.45D, 0.12D);
            level.sendParticles(ParticleTypes.END_ROD, corePos.x, corePos.y, corePos.z,
                    18, 0.35D, 0.35D, 0.35D, 0.08D);
            this.setArrayState(STATE_RETURNING);
        }
    }

    private void tickReturning(ServerLevel level) {
        Player owner = this.getOwnerInSameLevel();
        if (owner != null) {
            if (!owner.isAlive() || owner.isSpectator()) {
                dropRealSwordSafelyAndDiscard(level);
                return;
            }
            Vec3 toOwner = owner.getEyePosition().subtract(this.position());
            double dist = toOwner.length();
            if (dist < 1.6D) {
                deliverSwordToPlayer(owner);
                return;
            }
            double accel = 0.22D + this.swordImmortalLevel * 0.06D;
            Vec3 vel = this.getDeltaMovement().scale(0.88D).add(toOwner.scale(accel / Math.max(0.01D, dist)));
            double maxSpeed = 2.6D + this.swordImmortalLevel * 0.4D;
            if (vel.lengthSqr() > maxSpeed * maxSpeed) {
                vel = vel.normalize().scale(maxSpeed);
            }
            this.setDeltaMovement(vel);
            this.setPos(this.position().add(vel));
            this.updateFacingFromVelocity(vel);
            return;
        }

        // 检查全服在线玩家（区分跨维度与下线）
        MinecraftServer server = level.getServer();
        if (this.ownerUuid != null && server != null) {
            ServerPlayer onlineOwner = server.getPlayerList().getPlayer(this.ownerUuid);
            if (onlineOwner != null) {
                if (onlineOwner.isAlive() && !onlineOwner.isSpectator()) {
                    deliverSwordToPlayer(onlineOwner);
                } else {
                    dropRealSwordSafelyAndDiscard(level);
                }
                return;
            }

            // 发射者已离线：创造副本清理，真实剑安全悬停等待重连
            if (this.creativeCopy) {
                this.discard();
                return;
            }
            this.setDeltaMovement(Vec3.ZERO);
            if (this.getY() < level.getMinBuildHeight() + 1.0D) {
                this.setPos(this.getX(), level.getMinBuildHeight() + 1.0D, this.getZ());
            }
            return;
        }

        dropRealSwordSafelyAndDiscard(level);
    }

    /**
     * 由虚影命中目标时统一回调：基于主控真实剑结算面板伤害、原附魔效果，并在真实剑上统一扣除 1 点耐久。
     */
    public void applyPhantomHit(ServerLevel level, LivingEntity target, Vec3 strikeVelocity) {
        if (this.broken || this.realSwordStack.isEmpty() || !target.isAlive()) {
            return;
        }

        Player owner = this.getOwnerInSameLevel();
        DamageSource damageSource = owner != null
                ? this.damageSources().playerAttack(owner)
                : this.damageSources().trident(this, this);

        float baseDamage = WeaponDamageHelper.computeBaseAttackDamage(this.realSwordStack);
        float modified = EnchantmentHelper.modifyDamage(level, this.realSwordStack, target, damageSource, baseDamage);
        float finalDamage = modified * (float) LiziEnchantmentsConfig.SWORD_ARRAY_DAMAGE_MULTIPLIER.get().doubleValue();

        if (target.hurt(damageSource, finalDamage)) {
            EnchantmentHelper.doPostAttackEffectsWithItemSource(level, target, damageSource, this.realSwordStack);

            double knockback = EnchantmentHelper.modifyKnockback(level, this.realSwordStack, target, damageSource, 0.0F);
            if (knockback > 0.0D) {
                double resistance = Math.max(0.0D, 1.0D - target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
                Vec3 horiz = new Vec3(strikeVelocity.x, 0.0D, strikeVelocity.z);
                if (horiz.lengthSqr() > 1.0E-5D) {
                    Vec3 impulse = horiz.normalize().scale(knockback * 0.55D * resistance);
                    target.push(impulse.x, 0.1D, impulse.z);
                }
            }

            // 统一扣减主控真实剑 1 点耐久（受耐久附魔影响，创造模式不扣耐久）
            if (!this.creativeCopy) {
                boolean[] didBreak = {false};
                this.realSwordStack.hurtAndBreak(1, level, owner, brokenItem -> didBreak[0] = true);
                if (didBreak[0] || this.realSwordStack.isEmpty()) {
                    this.broken = true;
                    level.playSound(null, this.getX(), this.getY(), this.getZ(),
                            SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, 1.0F, 1.0F);
                    destroyAllPhantoms(level);
                    this.discard();
                    return;
                }
                this.entityData.set(DATA_SWORD_STACK, this.realSwordStack.copy());
            }
        }
    }

    private void destroyAllPhantoms(ServerLevel level) {
        for (UUID uuid : this.phantomUuids) {
            Entity entity = level.getEntity(uuid);
            if (entity instanceof PhantomBladeEntity phantom) {
                phantom.discard();
            }
        }
        this.phantomUuids.clear();
    }

    private void deliverSwordToPlayer(Player player) {
        if (this.broken || this.creativeCopy) {
            this.discard();
            return;
        }
        ItemStack copy = this.realSwordStack.copy();
        if (!copy.isEmpty()) {
            boolean placed = false;
            if (this.originalSlot >= 0 && this.originalSlot < 36 && player.getInventory().getItem(this.originalSlot).isEmpty()) {
                player.getInventory().setItem(this.originalSlot, copy);
                placed = true;
            } else if (player.getInventory().add(copy)) {
                placed = true;
            }

            if (!placed) {
                ItemEntity drop = new ItemEntity(player.level(), player.getX(), player.getY(), player.getZ(), copy);
                drop.setNoPickUpDelay();
                drop.setDeltaMovement(Vec3.ZERO);
                player.level().addFreshEntity(drop);
            } else {
                player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.45F, 1.35F);
            }
        }
        this.discard();
    }

    private void dropRealSwordSafelyAndDiscard(ServerLevel level) {
        destroyAllPhantoms(level);
        if (!this.broken && !this.creativeCopy && !this.realSwordStack.isEmpty()) {
            double safeY = Math.max(this.getY(), level.getMinBuildHeight() + 1.0D);
            ItemEntity drop = new ItemEntity(level, this.getX(), safeY, this.getZ(), this.realSwordStack.copy());
            drop.setNoPickUpDelay();
            drop.setDeltaMovement(Vec3.ZERO);
            level.addFreshEntity(drop);
        }
        this.discard();
    }

    @Override
    protected void onBelowWorld() {
        if (this.creativeCopy) {
            this.discard();
            return;
        }
        this.setPos(this.getX(), this.level().getMinBuildHeight() + 1.0D, this.getZ());
        if (this.level() instanceof ServerLevel serverLevel) {
            destroyAllPhantoms(serverLevel);
        }
        this.setArrayState(STATE_RETURNING);
    }

    private void updateFacingFromVelocity(Vec3 vel) {
        double horiz = vel.horizontalDistance();
        if (horiz > 1.0E-5D || Math.abs(vel.y) > 1.0E-5D) {
            this.setYRot((float) (Mth.atan2(vel.x, vel.z) * Mth.RAD_TO_DEG));
            this.setXRot((float) (Mth.atan2(vel.y, horiz) * Mth.RAD_TO_DEG));
        }
    }

    @Override
    public boolean shouldRender(double x, double y, double z) {
        return true;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag compound) {
        if (compound.contains("RealSword")) {
            this.realSwordStack = ItemStack.parse(this.registryAccess(), compound.getCompound("RealSword"))
                    .orElse(new ItemStack(Items.IRON_SWORD));
            this.entityData.set(DATA_SWORD_STACK, this.realSwordStack.copy());
        }
        this.creativeCopy = compound.getBoolean("CreativeCopy");
        if (compound.hasUUID("OwnerUuid")) {
            this.ownerUuid = compound.getUUID("OwnerUuid");
        }
        this.originalSlot = compound.contains("OriginalSlot") ? compound.getInt("OriginalSlot") : -1;
        this.swordImmortalLevel = Math.max(1, compound.getInt("SwordImmortalLevel"));
        this.entityData.set(DATA_STATE, compound.getInt("ArrayState"));
        this.stateTicks = compound.getInt("StateTicks");
        this.remainingActiveTicks = compound.getInt("RemainingActiveTicks");
        this.broken = compound.getBoolean("Broken");

        this.phantomUuids.clear();
        if (compound.contains("PhantomUuids", Tag.TAG_LIST)) {
            ListTag list = compound.getList("PhantomUuids", Tag.TAG_INT_ARRAY);
            for (Tag element : list) {
                this.phantomUuids.add(NbtUtils.loadUUID(element));
            }
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag compound) {
        if (!this.realSwordStack.isEmpty()) {
            compound.put("RealSword", this.realSwordStack.save(this.registryAccess()));
        }
        compound.putBoolean("CreativeCopy", this.creativeCopy);
        if (this.ownerUuid != null) {
            compound.putUUID("OwnerUuid", this.ownerUuid);
        }
        compound.putInt("OriginalSlot", this.originalSlot);
        compound.putInt("SwordImmortalLevel", this.swordImmortalLevel);
        compound.putInt("ArrayState", this.getArrayState());
        compound.putInt("StateTicks", this.stateTicks);
        compound.putInt("RemainingActiveTicks", this.remainingActiveTicks);
        compound.putBoolean("Broken", this.broken);

        ListTag list = new ListTag();
        for (UUID uuid : this.phantomUuids) {
            list.add(NbtUtils.createUUID(uuid));
        }
        compound.put("PhantomUuids", list);
    }
}
