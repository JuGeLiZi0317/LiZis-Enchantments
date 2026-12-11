package com.lizi.enchantments.entity;

import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.registry.ModEntities;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * 剑仙诀随身幻影剑实体（lizi_enchantments:immortal_phantom_blade）。
 * 四阶段状态机：
 * 0. ORBITING（头顶放射状剑莲悬停公转）
 * 1. LAUNCHING（3~4 Tick 短暂蓄势后拉/上扬出鞘）
 * 2. STRIKING（多角度弧线冲锋、穿刺打击与冷却后折返追击）
 * 3. RETURNING（平滑弧线归位至头顶圆环槽位）
 */
public class ImmortalPhantomBladeEntity extends Entity {
    public static final int STATE_ORBITING = 0;
    public static final int STATE_LAUNCHING = 1;
    public static final int STATE_STRIKING = 2;
    public static final int STATE_RETURNING = 3;

    // 与“剑阵”对齐的出鞘、追击与突刺速度常量
    private static final int LAUNCH_PREP_TICKS = 2;
    private static final int MAX_STRIKE_CHASE_TICKS = 24;
    private static final double STRIKE_SPEED = 1.35D;

    private static final EntityDataAccessor<ItemStack> DATA_DISPLAY_STACK =
            SynchedEntityData.defineId(ImmortalPhantomBladeEntity.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<Integer> DATA_CONTROLLER_ID =
            SynchedEntityData.defineId(ImmortalPhantomBladeEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_OWNER_ENTITY_ID =
            SynchedEntityData.defineId(ImmortalPhantomBladeEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_SLOT_INDEX =
            SynchedEntityData.defineId(ImmortalPhantomBladeEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_SLOT_TOTAL =
            SynchedEntityData.defineId(ImmortalPhantomBladeEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_BLADE_STATE =
            SynchedEntityData.defineId(ImmortalPhantomBladeEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> DATA_FAN_BODY_YAW =
            SynchedEntityData.defineId(ImmortalPhantomBladeEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> DATA_FAN_SLOT_ANGLE_DEG =
            SynchedEntityData.defineId(ImmortalPhantomBladeEntity.class, EntityDataSerializers.FLOAT);

    // 客户端拖影轨迹缓存与每帧平滑视角偏航插值
    public final Deque<Vec3> clientTrailPositions = new ArrayDeque<>();
    public float prevClientFanBodyYaw = 0.0F;
    public float clientFanBodyYaw = 0.0F;
    private boolean clientYawInitialized = false;

    @Nullable
    private UUID controllerUuid;
    @Nullable
    private UUID targetUuid;
    private int stateTicks = 0;
    private int approachPattern = 0;
    private int reattackCooldown = 0;
    private int strikeChaseTicks = 0;
    private boolean loopingOutAfterHit = false;
    private int hitsThisSortie = 0;
    private int targetHitsThisSortie = 1;
    private int restTicks = 0;
    private boolean fastReturn = false;

    public ImmortalPhantomBladeEntity(EntityType<? extends ImmortalPhantomBladeEntity> entityType, Level level) {
        super(entityType, level);
        this.noPhysics = true;
    }

    public ImmortalPhantomBladeEntity(
            Level level,
            ImmortalSwordControllerEntity controller,
            ItemStack displayStack,
            int slotIndex,
            int slotTotal
    ) {
        this(ModEntities.IMMORTAL_PHANTOM_BLADE.get(), level);
        this.controllerUuid = controller.getUUID();
        Player owner = controller.getOwnerInSameLevel();
        this.entityData.set(DATA_DISPLAY_STACK, displayStack.copy());
        this.entityData.set(DATA_CONTROLLER_ID, controller.getId());
        this.entityData.set(DATA_OWNER_ENTITY_ID, owner != null ? owner.getId() : -1);
        this.entityData.set(DATA_SLOT_INDEX, slotIndex);
        this.entityData.set(DATA_SLOT_TOTAL, Math.max(1, slotTotal));
        this.entityData.set(DATA_BLADE_STATE, STATE_ORBITING);
        this.entityData.set(DATA_FAN_BODY_YAW, controller.getFanBodyYaw());
        this.entityData.set(DATA_FAN_SLOT_ANGLE_DEG,
                ImmortalSwordControllerEntity.computeFanSlotAngleDegrees(slotIndex, slotTotal));
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_DISPLAY_STACK, new ItemStack(Items.IRON_SWORD));
        builder.define(DATA_CONTROLLER_ID, -1);
        builder.define(DATA_OWNER_ENTITY_ID, -1);
        builder.define(DATA_SLOT_INDEX, 0);
        builder.define(DATA_SLOT_TOTAL, 1);
        builder.define(DATA_BLADE_STATE, STATE_ORBITING);
        builder.define(DATA_FAN_BODY_YAW, 0.0F);
        builder.define(DATA_FAN_SLOT_ANGLE_DEG, 0.0F);
    }

    public ItemStack getDisplayStack() {
        return this.entityData.get(DATA_DISPLAY_STACK);
    }

    public int getOwnerEntityId() {
        return this.entityData.get(DATA_OWNER_ENTITY_ID);
    }

    public int getSlotIndex() {
        return this.entityData.get(DATA_SLOT_INDEX);
    }

    public int getSlotTotal() {
        return Math.max(1, this.entityData.get(DATA_SLOT_TOTAL));
    }

    public int getBladeState() {
        return this.entityData.get(DATA_BLADE_STATE);
    }

    public float getFanBodyYaw() {
        return this.entityData.get(DATA_FAN_BODY_YAW);
    }

    public float getFanSlotAngleDegrees() {
        return this.entityData.get(DATA_FAN_SLOT_ANGLE_DEG);
    }

    public boolean isReadyForSortie() {
        return this.getBladeState() == STATE_ORBITING && this.restTicks <= 0;
    }

    @Nullable
    public UUID getTargetUuid() {
        return this.targetUuid;
    }

    private void setBladeState(int newState) {
        this.entityData.set(DATA_BLADE_STATE, newState);
        this.stateTicks = 0;
    }

    /**
     * 由主控随机抽签唤醒：清零本波命中计数并记录随机目标命中上限，进入 LAUNCHING 阶段蓄势出鞘。
     */
    public void beginLaunch(UUID targetUuid, int approachPattern, int targetHitsThisSortie) {
        this.targetUuid = targetUuid;
        this.approachPattern = approachPattern;
        this.hitsThisSortie = 0;
        this.targetHitsThisSortie = Math.max(1, targetHitsThisSortie);
        this.reattackCooldown = 0;
        this.strikeChaseTicks = 0;
        this.loopingOutAfterHit = false;
        this.fastReturn = false;
        this.setBladeState(STATE_LAUNCHING);

        this.level().playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.TRIDENT_THROW.value(), SoundSource.PLAYERS, 0.55F, 1.65F);
    }

    /**
     * 剑阵自然计时结束时的强制快速归位演出。
     */
    public void forceFastReturn() {
        this.fastReturn = true;
        this.targetUuid = null;
        this.loopingOutAfterHit = false;
        this.strikeChaseTicks = 0;
        if (this.getBladeState() != STATE_ORBITING) {
            this.setBladeState(STATE_RETURNING);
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

        ServerLevel serverLevel = (ServerLevel) this.level();
        ImmortalSwordControllerEntity controller = resolveController(serverLevel);
        if (controller == null || !controller.isAlive() || controller.isTerminated()) {
            this.discard();
            return;
        }

        Player owner = controller.getOwnerInSameLevel();
        if (owner == null || !owner.isAlive()) {
            this.discard();
            return;
        }
        if (this.getOwnerEntityId() != owner.getId()) {
            this.entityData.set(DATA_OWNER_ENTITY_ID, owner.getId());
        }

        switch (this.getBladeState()) {
            case STATE_ORBITING -> tickOrbiting(controller);
            case STATE_LAUNCHING -> tickLaunching(serverLevel, controller, owner);
            case STATE_STRIKING -> tickStriking(serverLevel, controller, owner);
            case STATE_RETURNING -> tickReturning(controller);
            default -> this.setBladeState(STATE_RETURNING);
        }
    }

    private void tickClientVisuals() {
        Entity ownerEntity = this.getOwnerEntityId() >= 0 ? this.level().getEntity(this.getOwnerEntityId()) : null;
        float targetYaw = ownerEntity instanceof Player ownerPlayer ? ownerPlayer.getYRot() : this.getFanBodyYaw();
        if (!this.clientYawInitialized) {
            this.prevClientFanBodyYaw = targetYaw;
            this.clientFanBodyYaw = targetYaw;
            this.clientYawInitialized = true;
        } else {
            this.prevClientFanBodyYaw = this.clientFanBodyYaw;
            this.clientFanBodyYaw = Mth.rotLerp(0.45F, this.clientFanBodyYaw, targetYaw);
        }
        Vec3 vel = this.getDeltaMovement();
        int state = this.getBladeState();
        if (state != STATE_ORBITING && vel.lengthSqr() > 1.0E-5D) {
            this.setPos(this.position().add(vel));
            this.updateFacingFromVelocity(vel);
        }

        int maxTrail = LiziEnchantmentsConfig.SWORD_IMMORTAL_TRAIL_LENGTH.get();
        if (maxTrail > 0 && state != STATE_ORBITING) {
            this.clientTrailPositions.addFirst(this.position().add(0.0D, 0.25D, 0.0D));
            while (this.clientTrailPositions.size() > maxTrail) {
                this.clientTrailPositions.removeLast();
            }
        } else {
            if (!this.clientTrailPositions.isEmpty()) {
                this.clientTrailPositions.removeLast();
            }
        }
    }

    // ==================== 阶段 0：ORBITING（玩家后脑勺竖直扇形放射阵） ====================

    private void tickOrbiting(ImmortalSwordControllerEntity controller) {
        if (this.restTicks > 0) {
            this.restTicks--;
        }

        int slotIndex = this.entityData.get(DATA_SLOT_INDEX);
        int totalSlots = this.entityData.get(DATA_SLOT_TOTAL);

        this.entityData.set(DATA_FAN_BODY_YAW, controller.getFanBodyYaw());
        this.entityData.set(DATA_FAN_SLOT_ANGLE_DEG,
                ImmortalSwordControllerEntity.computeFanSlotAngleDegrees(slotIndex, totalSlots));

        Vec3 slotPos = controller.computeFanSlotPosition(slotIndex, totalSlots);
        Vec3 delta = slotPos.subtract(this.position());
        if (delta.lengthSqr() > 64.0D) {
            this.setPos(slotPos);
            this.setDeltaMovement(Vec3.ZERO);
        } else {
            Vec3 move = delta.scale(0.75D);
            this.setDeltaMovement(move);
            this.setPos(this.position().add(move));
        }

        Vec3 radialOut = controller.computeFanRadialDirection(slotIndex, totalSlots);
        this.updateFacingFromVelocity(radialOut);
    }

    // ==================== 阶段 1：LAUNCHING（短暂蓄势出鞘） ====================

    private void tickLaunching(ServerLevel level, ImmortalSwordControllerEntity controller, Player owner) {
        LivingEntity target = resolveValidTarget(level, controller, owner);
        if (target == null) {
            enterReturning();
            return;
        }

        // 沿当前扇面径向干脆拔出蓄势（2 Tick），同时剑尖瞬间锁定目标
        int slotIndex = this.entityData.get(DATA_SLOT_INDEX);
        int totalSlots = this.entityData.get(DATA_SLOT_TOTAL);
        Vec3 radialOut = controller.computeFanRadialDirection(slotIndex, totalSlots);
        Vec3 pullback = radialOut.scale(0.28D);
        this.setDeltaMovement(pullback);
        this.setPos(this.position().add(pullback));

        Vec3 toTarget = target.getBoundingBox().getCenter().subtract(this.position());
        if (toTarget.lengthSqr() > 1.0E-5D) {
            this.updateFacingFromVelocity(toTarget);
        }

        if (this.stateTicks >= LAUNCH_PREP_TICKS) {
            Vec3 baseDir = toTarget.lengthSqr() > 1.0E-5D ? toTarget.normalize() : new Vec3(0.0D, 0.0D, 1.0D);
            Vec3 arcDir = computeApproachBias(baseDir, this.approachPattern);
            this.setDeltaMovement(arcDir.scale(STRIKE_SPEED));
            this.setBladeState(STATE_STRIKING);
        }
    }

    // ==================== 阶段 2：STRIKING（多角度弧线冲锋与追击） ====================

    private void tickStriking(ServerLevel level, ImmortalSwordControllerEntity controller, Player owner) {
        LivingEntity target = resolveValidTarget(level, controller, owner);
        if (target == null) {
            enterReturning();
            return;
        }

        Vec3 targetCenter = target.getBoundingBox().getCenter();
        Vec3 toTarget = targetCenter.subtract(this.position());
        double dist = toTarget.length();

        // 命中后拉出弧线冷却再折返追击
        if (this.loopingOutAfterHit) {
            this.reattackCooldown--;
            Vec3 currentVel = this.getDeltaMovement();
            Vec3 steer = toTarget.lengthSqr() > 1.0E-5D ? toTarget.normalize() : currentVel.normalize();
            // 冷却前半段向外拉弧，后半段开始回折对准目标
            Vec3 desired;
            if (this.reattackCooldown > LiziEnchantmentsConfig.SWORD_IMMORTAL_ATTACK_COOLDOWN_TICKS.get() / 2) {
                Vec3 lateral = computeApproachBias(steer, this.approachPattern + 1);
                desired = currentVel.normalize().scale(0.65D).add(lateral.scale(0.35D)).normalize().scale(0.95D);
            } else {
                desired = currentVel.normalize().scale(0.55D).add(steer.scale(0.45D)).normalize().scale(1.05D);
            }
            this.setDeltaMovement(desired);
            this.setPos(this.position().add(desired));
            this.updateFacingFromVelocity(desired);

            if (this.reattackCooldown <= 0) {
                this.loopingOutAfterHit = false;
                this.strikeChaseTicks = 0;
                this.approachPattern++;
            }
            return;
        }

        // 冲锋阶段：前 3 Tick 保留轻盈出鞘弧线，随后按与剑阵一致的 1.35 格/刻高速直刺目标
        this.strikeChaseTicks++;
        if (this.strikeChaseTicks > MAX_STRIKE_CHASE_TICKS) {
            enterReturning();
            return;
        }

        Vec3 directDir = dist > 1.0E-4D ? toTarget.scale(1.0D / dist) : new Vec3(0.0D, 0.0D, 1.0D);
        Vec3 desiredDir;
        if (this.strikeChaseTicks <= 3 && dist > 2.0D) {
            double arcWeight = (4 - this.strikeChaseTicks) * 0.08D;
            Vec3 bias = computeApproachBias(directDir, this.approachPattern);
            desiredDir = directDir.scale(1.0D - arcWeight).add(bias.scale(arcWeight)).normalize();
        } else {
            desiredDir = directDir;
        }

        Vec3 prevVel = this.getDeltaMovement();
        Vec3 blendedDir = prevVel.lengthSqr() > 1.0E-4D
                ? prevVel.normalize().scale(0.20D).add(desiredDir.scale(0.80D)).normalize()
                : desiredDir;
        Vec3 newVel = blendedDir.scale(STRIKE_SPEED);

        this.setDeltaMovement(newVel);
        this.setPos(this.position().add(newVel));
        this.updateFacingFromVelocity(newVel);

        // 命中判定（与剑阵保持一致的命中盒与穿刺前冲手感）
        if (dist < 1.25D || this.getBoundingBox().inflate(0.45D).intersects(target.getBoundingBox())) {
            controller.onBladeHit(level, target, newVel);
            if (controller.isTerminated() || this.isRemoved()) {
                return;
            }

            this.hitsThisSortie++;

            level.sendParticles(ParticleTypes.ENCHANTED_HIT,
                    targetCenter.x, targetCenter.y, targetCenter.z,
                    8, 0.25D, 0.25D, 0.25D, 0.12D);
            level.playSound(null, targetCenter.x, targetCenter.y, targetCenter.z,
                    SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.5F, 1.55F);

            // 穿刺后统一前冲一段再折返或收剑，复刻剑阵飞梭穿刺手感
            this.setPos(this.position().add(newVel.scale(0.85D)));

            // 若本波命中次数已达本轮随机上限、或目标已死亡/脱离 1.4 倍索敌范围，立即结束追击收回背后扇面
            double chaseRange = LiziEnchantmentsConfig.SWORD_IMMORTAL_SEARCH_RADIUS.get() * 1.4D;
            if (this.hitsThisSortie < this.targetHitsThisSortie
                    && target.isAlive()
                    && target.distanceToSqr(owner) <= chaseRange * chaseRange) {
                this.loopingOutAfterHit = true;
                this.reattackCooldown = LiziEnchantmentsConfig.SWORD_IMMORTAL_ATTACK_COOLDOWN_TICKS.get();
            } else {
                enterReturning();
            }
        }
    }

    // ==================== 阶段 3：RETURNING（平滑弧线归位至背后扇面） ====================

    private void tickReturning(ImmortalSwordControllerEntity controller) {
        int slotIndex = this.entityData.get(DATA_SLOT_INDEX);
        int totalSlots = this.entityData.get(DATA_SLOT_TOTAL);
        Vec3 slotPos = controller.computeFanSlotPosition(slotIndex, totalSlots);

        Vec3 toSlot = slotPos.subtract(this.position());
        double dist = toSlot.length();

        double arriveThreshold = this.fastReturn ? 0.85D : 0.5D;
        if (dist < arriveThreshold || this.stateTicks > (this.fastReturn ? 35 : 60)) {
            this.setPos(slotPos);
            this.setDeltaMovement(Vec3.ZERO);
            this.targetUuid = null;
            this.fastReturn = false;
            this.restTicks = ImmortalSwordControllerEntity.nextRandomInRange(
                    this.random,
                    LiziEnchantmentsConfig.SWORD_IMMORTAL_MIN_SORTIE_REST_TICKS.get(),
                    LiziEnchantmentsConfig.SWORD_IMMORTAL_MAX_SORTIE_REST_TICKS.get()
            );
            this.entityData.set(DATA_FAN_BODY_YAW, controller.getFanBodyYaw());
            this.entityData.set(DATA_FAN_SLOT_ANGLE_DEG,
                    ImmortalSwordControllerEntity.computeFanSlotAngleDegrees(slotIndex, totalSlots));
            this.setBladeState(STATE_ORBITING);
            return;
        }

        // 与剑阵环绕回位一致的平滑速度（常态最高 1.15 格/刻，终局收剑适当提速至 1.85 格/刻）
        double maxSpeed = this.fastReturn ? 1.85D : 1.15D;
        double minSpeed = this.fastReturn ? 0.95D : 0.55D;
        double speed = Math.min(maxSpeed, Math.max(minSpeed, dist * (this.fastReturn ? 0.45D : 0.32D)));
        Vec3 desiredDir = toSlot.scale(1.0D / dist);
        Vec3 prevVel = this.getDeltaMovement();
        Vec3 smoothDir = prevVel.lengthSqr() > 1.0E-4D
                ? prevVel.normalize().scale(this.fastReturn ? 0.15D : 0.25D).add(desiredDir.scale(this.fastReturn ? 0.85D : 0.75D)).normalize()
                : desiredDir;
        Vec3 vel = smoothDir.scale(speed);

        this.setDeltaMovement(vel);
        this.setPos(this.position().add(vel));
        this.updateFacingFromVelocity(vel);
    }

    private void enterReturning() {
        this.targetUuid = null;
        this.loopingOutAfterHit = false;
        this.strikeChaseTicks = 0;
        this.setBladeState(STATE_RETURNING);
    }

    /**
     * 计算多角度弧线切入偏转方向（左翼、右翼、高空俯冲、反侧弧线交替）。
     */
    private static Vec3 computeApproachBias(Vec3 forward, int pattern) {
        Vec3 up = new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 right = forward.cross(up);
        if (right.lengthSqr() < 1.0E-5D) {
            right = new Vec3(1.0D, 0.0D, 0.0D);
        } else {
            right = right.normalize();
        }
        return switch (Math.floorMod(pattern, 4)) {
            case 0 -> forward.add(right.scale(-0.85D)).add(0.0D, 0.35D, 0.0D).normalize(); // 左翼弧线
            case 1 -> forward.add(right.scale(0.85D)).add(0.0D, 0.35D, 0.0D).normalize();  // 右翼弧线
            case 2 -> forward.add(0.0D, 0.95D, 0.0D).normalize();                          // 高空俯冲
            default -> forward.add(right.scale(0.65D)).add(0.0D, -0.2D, 0.0D).normalize(); // 侧低掠切入
        };
    }

    @Nullable
    private LivingEntity resolveValidTarget(ServerLevel level, ImmortalSwordControllerEntity controller, Player owner) {
        if (this.targetUuid == null) {
            return null;
        }
        Entity entity = level.getEntity(this.targetUuid);
        if (entity instanceof LivingEntity living && ImmortalSwordControllerEntity.isValidTarget(owner, living)) {
            double maxRange = LiziEnchantmentsConfig.SWORD_IMMORTAL_SEARCH_RADIUS.get() * 1.4D;
            if (living.distanceToSqr(owner) <= maxRange * maxRange) {
                return living;
            }
        }
        return null;
    }

    @Nullable
    private ImmortalSwordControllerEntity resolveController(ServerLevel level) {
        if (this.controllerUuid == null) {
            return null;
        }
        Entity entity = level.getEntity(this.controllerUuid);
        return entity instanceof ImmortalSwordControllerEntity controller ? controller : null;
    }

    private void updateFacingFromVelocity(Vec3 vel) {
        double horiz = vel.horizontalDistance();
        if (horiz > 1.0E-5D || Math.abs(vel.y) > 1.0E-5D) {
            this.setYRot((float) (Mth.atan2(vel.x, vel.z) * Mth.RAD_TO_DEG));
            this.setXRot((float) (Mth.atan2(vel.y, horiz) * Mth.RAD_TO_DEG));
        }
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean shouldRender(double x, double y, double z) {
        return true;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag compound) {
        if (compound.hasUUID("ControllerUuid")) {
            this.controllerUuid = compound.getUUID("ControllerUuid");
        }
        if (compound.hasUUID("TargetUuid")) {
            this.targetUuid = compound.getUUID("TargetUuid");
        }
        if (compound.contains("DisplayStack")) {
            ItemStack parsed = ItemStack.parse(this.registryAccess(), compound.getCompound("DisplayStack"))
                    .orElse(new ItemStack(Items.IRON_SWORD));
            this.entityData.set(DATA_DISPLAY_STACK, parsed);
        }
        this.entityData.set(DATA_SLOT_INDEX, compound.getInt("SlotIndex"));
        this.entityData.set(DATA_SLOT_TOTAL, Math.max(1, compound.getInt("SlotTotal")));
        this.entityData.set(DATA_BLADE_STATE, compound.getInt("BladeState"));
        this.entityData.set(DATA_FAN_BODY_YAW, compound.getFloat("FanBodyYaw"));
        this.entityData.set(DATA_FAN_SLOT_ANGLE_DEG, compound.getFloat("FanSlotAngleDeg"));
        this.approachPattern = compound.getInt("ApproachPattern");
        this.reattackCooldown = compound.getInt("ReattackCooldown");
        this.strikeChaseTicks = compound.getInt("StrikeChaseTicks");
        this.loopingOutAfterHit = compound.getBoolean("LoopingOut");
        this.hitsThisSortie = compound.getInt("HitsThisSortie");
        this.targetHitsThisSortie = Math.max(1, compound.contains("TargetHitsThisSortie") ? compound.getInt("TargetHitsThisSortie") : 1);
        this.restTicks = compound.getInt("RestTicks");
        this.fastReturn = compound.getBoolean("FastReturn");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag compound) {
        if (this.controllerUuid != null) {
            compound.putUUID("ControllerUuid", this.controllerUuid);
        }
        if (this.targetUuid != null) {
            compound.putUUID("TargetUuid", this.targetUuid);
        }
        ItemStack display = this.getDisplayStack();
        if (!display.isEmpty()) {
            compound.put("DisplayStack", display.save(this.registryAccess()));
        }
        compound.putInt("SlotIndex", this.entityData.get(DATA_SLOT_INDEX));
        compound.putInt("SlotTotal", this.entityData.get(DATA_SLOT_TOTAL));
        compound.putInt("BladeState", this.getBladeState());
        compound.putFloat("FanBodyYaw", this.getFanBodyYaw());
        compound.putFloat("FanSlotAngleDeg", this.getFanSlotAngleDegrees());
        compound.putInt("ApproachPattern", this.approachPattern);
        compound.putInt("ReattackCooldown", this.reattackCooldown);
        compound.putInt("StrikeChaseTicks", this.strikeChaseTicks);
        compound.putBoolean("LoopingOut", this.loopingOutAfterHit);
        compound.putInt("HitsThisSortie", this.hitsThisSortie);
        compound.putInt("TargetHitsThisSortie", this.targetHitsThisSortie);
        compound.putInt("RestTicks", this.restTicks);
        compound.putBoolean("FastReturn", this.fastReturn);
    }
}
