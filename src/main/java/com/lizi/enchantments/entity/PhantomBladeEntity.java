package com.lizi.enchantments.entity;

import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.registry.ModEntities;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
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
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 剑阵飞剑虚影实体（lizi_enchantments:phantom_blade）。
 * - 不持有真实物品归属，绝不掉落或被拾取；若主控实体失效则立刻销毁。
 * - ACTIVE 阶段无目标时环绕主控悬浮待机，发现合法目标时高速突刺并回调主控结算伤害与耐久。
 * - MERGING 阶段先展环指心、再螺旋加速向心收拢，呈现“万剑归一”演出。
 * - 客户端记录轨迹点供渲染器绘制剑纹理主题色拖影。
 */
public class PhantomBladeEntity extends Entity {
    private static final EntityDataAccessor<ItemStack> DATA_DISPLAY_STACK =
            SynchedEntityData.defineId(PhantomBladeEntity.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<Integer> DATA_CONTROLLER_ID =
            SynchedEntityData.defineId(PhantomBladeEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_ORBIT_INDEX =
            SynchedEntityData.defineId(PhantomBladeEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_ORBIT_TOTAL =
            SynchedEntityData.defineId(PhantomBladeEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_STRIKING =
            SynchedEntityData.defineId(PhantomBladeEntity.class, EntityDataSerializers.BOOLEAN);

    private static final int MAX_STRIKE_TICKS = 24;

    // 客户端拖尾位置队列（供 PhantomBladeRenderer 绘制主题色拖影）
    public final Deque<Vec3> clientTrailPositions = new ArrayDeque<>();

    @Nullable
    private UUID controllerUuid;
    @Nullable
    private UUID currentTargetUuid;
    private int attackCooldown = 0;
    private int strikeTicks = 0;

    public PhantomBladeEntity(EntityType<? extends PhantomBladeEntity> entityType, Level level) {
        super(entityType, level);
        this.noPhysics = true;
    }

    public PhantomBladeEntity(
            Level level,
            SwordArrayControllerEntity controller,
            ItemStack displayStack,
            int orbitIndex,
            int orbitTotal
    ) {
        this(ModEntities.PHANTOM_BLADE.get(), level);
        this.controllerUuid = controller.getUUID();
        this.entityData.set(DATA_DISPLAY_STACK, displayStack.copy());
        this.entityData.set(DATA_CONTROLLER_ID, controller.getId());
        this.entityData.set(DATA_ORBIT_INDEX, orbitIndex);
        this.entityData.set(DATA_ORBIT_TOTAL, Math.max(1, orbitTotal));
        this.entityData.set(DATA_STRIKING, false);
        // 错开初始攻击冷却，形成连绵剑雨节奏
        this.attackCooldown = 4 + (orbitIndex * 3);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_DISPLAY_STACK, new ItemStack(Items.IRON_SWORD));
        builder.define(DATA_CONTROLLER_ID, -1);
        builder.define(DATA_ORBIT_INDEX, 0);
        builder.define(DATA_ORBIT_TOTAL, 1);
        builder.define(DATA_STRIKING, false);
    }

    public ItemStack getDisplayStack() {
        return this.entityData.get(DATA_DISPLAY_STACK);
    }

    public boolean isStriking() {
        return this.entityData.get(DATA_STRIKING);
    }

    @Override
    public void tick() {
        super.tick();

        if (this.level().isClientSide()) {
            tickClientVisuals();
            return;
        }

        ServerLevel serverLevel = (ServerLevel) this.level();
        SwordArrayControllerEntity controller = resolveController(serverLevel);
        if (controller == null || !controller.isAlive() || controller.isBroken()) {
            this.discard();
            return;
        }

        int arrayState = controller.getArrayState();
        if (arrayState == SwordArrayControllerEntity.STATE_MERGING) {
            tickMergeTowardController(controller);
            return;
        }
        if (arrayState != SwordArrayControllerEntity.STATE_ACTIVE) {
            this.discard();
            return;
        }

        if (this.attackCooldown > 0) {
            this.attackCooldown--;
        }

        tickActiveCombat(serverLevel, controller);
    }

    private void tickClientVisuals() {
        Vec3 vel = this.getDeltaMovement();
        if (vel.lengthSqr() > 1.0E-5D) {
            this.setPos(this.position().add(vel));
        }

        // 万剑归一第一阶段（展环指心）保持剑锋朝向主控核心，其余阶段顺着飞行速度朝向
        Entity controllerEntity = this.level().getEntity(this.entityData.get(DATA_CONTROLLER_ID));
        if (controllerEntity instanceof SwordArrayControllerEntity controller
                && controller.getArrayState() == SwordArrayControllerEntity.STATE_MERGING
                && !this.isStriking()) {
            Vec3 toCore = controller.position().add(0.0D, 0.45D, 0.0D).subtract(this.position());
            if (toCore.lengthSqr() > 1.0E-4D) {
                this.updateFacingFromVelocity(toCore);
            }
        } else if (vel.lengthSqr() > 1.0E-5D) {
            this.updateFacingFromVelocity(vel);
        }

        int maxTrail = LiziEnchantmentsConfig.SWORD_ARRAY_TRAIL_LENGTH.get();
        if (maxTrail > 0) {
            this.clientTrailPositions.addFirst(this.position().add(0.0D, 0.25D, 0.0D));
            while (this.clientTrailPositions.size() > maxTrail) {
                this.clientTrailPositions.removeLast();
            }
        } else {
            this.clientTrailPositions.clear();
        }
    }

    /**
     * 万剑归一两段式收剑动画：
     * 1. 展环蓄势（0..MERGE_GATHER_TICKS）：各虚影舒展至外环并剑锋指心；
     * 2. 螺旋归心（MERGE_GATHER_TICKS..）：沿不断收紧的螺旋轨迹由缓入急聚拢至主控核心。
     */
    private void tickMergeTowardController(SwordArrayControllerEntity controller) {
        int mergeTicks = controller.getStateTicks();
        int index = this.entityData.get(DATA_ORBIT_INDEX);
        int total = Math.max(1, this.entityData.get(DATA_ORBIT_TOTAL));
        double basePhase = (Math.PI * 2.0D * index) / total;
        Vec3 corePos = controller.position().add(0.0D, 0.45D, 0.0D);

        if (mergeTicks <= SwordArrayControllerEntity.MERGE_GATHER_TICKS) {
            double gatherT = Mth.clamp(
                    (double) mergeTicks / (double) SwordArrayControllerEntity.MERGE_GATHER_TICKS, 0.0D, 1.0D);
            double radius = Mth.lerp(gatherT, 2.2D, 2.9D);
            double yOffset = Mth.lerp(gatherT, 0.35D, 0.75D);
            double angle = basePhase + mergeTicks * 0.09D;

            Vec3 desired = corePos.add(Math.cos(angle) * radius, yOffset, Math.sin(angle) * radius);
            Vec3 delta = desired.subtract(this.position());
            double dist = delta.length();
            double maxSpeed = dist > 3.5D ? 1.25D : 0.55D;
            Vec3 vel = dist > 1.0E-4D
                    ? delta.scale(Math.min(maxSpeed, Math.max(0.08D, dist * 0.32D)) / dist)
                    : Vec3.ZERO;

            this.entityData.set(DATA_STRIKING, false);
            this.setDeltaMovement(vel);
            this.setPos(this.position().add(vel));

            // 临近外环后剑锋直接转向主控核心，呈现“万剑齐指核心”的仪式感
            Vec3 toCore = corePos.subtract(this.position());
            if (dist < 1.5D && toCore.lengthSqr() > 1.0E-4D) {
                this.updateFacingFromVelocity(toCore);
            } else if (vel.lengthSqr() > 1.0E-4D) {
                this.updateFacingFromVelocity(vel);
            }
            return;
        }

        double convergeT = Mth.clamp(
                (double) (mergeTicks - SwordArrayControllerEntity.MERGE_GATHER_TICKS)
                        / (double) SwordArrayControllerEntity.MERGE_CONVERGE_TICKS,
                0.0D,
                1.0D
        );
        // 缓入加速曲线：前段清晰可见全环收缩，末段加速旋入核心
        double eased = Math.pow(convergeT, 1.65D);
        double radius = 2.9D * (1.0D - eased);
        double yOffset = 0.75D * (1.0D - eased);
        double angle = basePhase
                + SwordArrayControllerEntity.MERGE_GATHER_TICKS * 0.09D
                + convergeT * 1.15D
                + eased * 2.65D;

        Vec3 desired = corePos.add(Math.cos(angle) * radius, yOffset, Math.sin(angle) * radius);
        Vec3 delta = desired.subtract(this.position());
        double dist = delta.length();

        this.entityData.set(DATA_STRIKING, convergeT > 0.15D);
        if (dist > 0.03D) {
            double stepSpeed = Math.min(0.85D, dist > 1.2D ? dist * 0.55D : dist * 0.65D);
            Vec3 vel = delta.scale(stepSpeed / dist);
            this.setDeltaMovement(vel);
            this.setPos(this.position().add(vel));
            this.updateFacingFromVelocity(vel);
        } else {
            this.setPos(corePos);
            this.setDeltaMovement(Vec3.ZERO);
        }
    }

    private void tickActiveCombat(ServerLevel level, SwordArrayControllerEntity controller) {
        LivingEntity activeTarget = resolveActiveTarget(level, controller);

        if (activeTarget != null && this.strikeTicks < MAX_STRIKE_TICKS) {
            this.entityData.set(DATA_STRIKING, true);
            this.strikeTicks++;

            Vec3 targetCenter = activeTarget.getBoundingBox().getCenter();
            Vec3 toTarget = targetCenter.subtract(this.position());
            double dist = toTarget.length();
            Vec3 vel = dist > 1.0E-4D ? toTarget.scale(1.35D / dist) : Vec3.ZERO;

            this.setDeltaMovement(vel);
            this.setPos(this.position().add(vel));
            this.updateFacingFromVelocity(vel);

            if (dist < 1.25D || this.getBoundingBox().inflate(0.45D).intersects(activeTarget.getBoundingBox())) {
                controller.applyPhantomHit(level, activeTarget, vel);
                level.sendParticles(ParticleTypes.ENCHANTED_HIT,
                        targetCenter.x, targetCenter.y, targetCenter.z,
                        8, 0.25D, 0.25D, 0.25D, 0.12D);
                level.playSound(null, targetCenter.x, targetCenter.y, targetCenter.z,
                        SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.55F, 1.45F);

                // 穿刺后小幅前冲再返回环绕，增强剑雨飞梭手感
                this.setPos(this.position().add(vel.scale(0.85D)));
                this.currentTargetUuid = null;
                this.strikeTicks = 0;
                this.attackCooldown = LiziEnchantmentsConfig.SWORD_ARRAY_ATTACK_COOLDOWN_TICKS.get();
                this.entityData.set(DATA_STRIKING, false);
            }
            return;
        }

        // 若当前无目标且冷却完毕，在主控 searchRadius 内搜寻新目标
        this.currentTargetUuid = null;
        this.strikeTicks = 0;
        this.entityData.set(DATA_STRIKING, false);

        if (this.attackCooldown <= 0) {
            LivingEntity nextTarget = findNextTarget(level, controller);
            if (nextTarget != null) {
                this.currentTargetUuid = nextTarget.getUUID();
                this.strikeTicks = 0;
                this.entityData.set(DATA_STRIKING, true);
                return;
            }
        }

        // 无目标或冷却中：围绕主控锚点平滑环绕悬浮待机
        orbitAroundController(controller);
    }

    private void orbitAroundController(SwordArrayControllerEntity controller) {
        int index = this.entityData.get(DATA_ORBIT_INDEX);
        int total = Math.max(1, this.entityData.get(DATA_ORBIT_TOTAL));
        double phase = (Math.PI * 2.0D * index) / total;
        double angle = this.tickCount * 0.16D + phase;
        double radius = 2.1D + 0.25D * Math.sin(this.tickCount * 0.12D + phase);
        double bobY = 0.65D + 0.35D * Math.sin(this.tickCount * 0.14D + phase * 1.5D);

        Vec3 desired = controller.position().add(
                Math.cos(angle) * radius,
                bobY,
                Math.sin(angle) * radius
        );
        Vec3 delta = desired.subtract(this.position());
        Vec3 vel = delta.scale(0.32D);
        double maxOrbitSpeed = 1.15D;
        if (vel.lengthSqr() > maxOrbitSpeed * maxOrbitSpeed) {
            vel = vel.normalize().scale(maxOrbitSpeed);
        }

        this.setDeltaMovement(vel);
        this.setPos(this.position().add(vel));
        if (vel.lengthSqr() > 1.0E-4D) {
            this.updateFacingFromVelocity(vel);
        }
    }

    @Nullable
    private LivingEntity resolveActiveTarget(ServerLevel level, SwordArrayControllerEntity controller) {
        if (this.currentTargetUuid == null) {
            return null;
        }
        Entity entity = level.getEntity(this.currentTargetUuid);
        if (entity instanceof LivingEntity living && isValidTarget(controller, living)) {
            double maxRange = LiziEnchantmentsConfig.SWORD_ARRAY_SEARCH_RADIUS.get() * 1.35D;
            if (living.distanceToSqr(controller) <= maxRange * maxRange) {
                return living;
            }
        }
        return null;
    }

    @Nullable
    private LivingEntity findNextTarget(ServerLevel level, SwordArrayControllerEntity controller) {
        double radius = LiziEnchantmentsConfig.SWORD_ARRAY_SEARCH_RADIUS.get();
        double radiusSqr = radius * radius;
        AABB searchBox = controller.getBoundingBox().inflate(radius);

        List<LivingEntity> candidates = level.getEntitiesOfClass(
                LivingEntity.class,
                searchBox,
                candidate -> candidate.distanceToSqr(controller) <= radiusSqr && isValidTarget(controller, candidate)
        );
        if (candidates.isEmpty()) {
            return null;
        }

        // 按距离排序后结合虚影编号分散锁定，避免多把飞剑全部扎堆同一个目标
        candidates.sort((a, b) -> Double.compare(a.distanceToSqr(this), b.distanceToSqr(this)));
        int pickIdx = this.entityData.get(DATA_ORBIT_INDEX) % Math.min(candidates.size(), 3);
        return candidates.get(pickIdx);
    }

    private static boolean isValidTarget(SwordArrayControllerEntity controller, LivingEntity candidate) {
        if (!candidate.isAlive() || candidate.isRemoved()) {
            return false;
        }
        if (candidate.isSpectator() || candidate.isInvulnerable() || !candidate.isAttackable()) {
            return false;
        }
        if (candidate instanceof Player player && (player.isCreative() || player.isSpectator())) {
            return false;
        }

        UUID ownerUuid = controller.getOwnerUuid();
        if (ownerUuid != null && ownerUuid.equals(candidate.getUUID())) {
            return false;
        }

        Player owner = controller.getOwnerInSameLevel();
        if (owner != null) {
            if (owner.isAlliedTo(candidate) || candidate.isAlliedTo(owner)) {
                return false;
            }
            if (candidate instanceof Player targetPlayer && !owner.canHarmPlayer(targetPlayer)) {
                return false;
            }
        }

        if (candidate instanceof OwnableEntity ownable && ownable.getOwnerUUID() != null) {
            return false;
        }

        if (LiziEnchantmentsConfig.SWORD_ARRAY_HOSTILE_ONLY.get() && !(candidate instanceof Enemy)) {
            return false;
        }
        return true;
    }

    @Nullable
    private SwordArrayControllerEntity resolveController(ServerLevel level) {
        if (this.controllerUuid == null) {
            return null;
        }
        Entity entity = level.getEntity(this.controllerUuid);
        return entity instanceof SwordArrayControllerEntity controller ? controller : null;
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
        if (compound.hasUUID("ControllerUuid")) {
            this.controllerUuid = compound.getUUID("ControllerUuid");
        }
        if (compound.contains("DisplayStack")) {
            ItemStack parsed = ItemStack.parse(this.registryAccess(), compound.getCompound("DisplayStack"))
                    .orElse(new ItemStack(Items.IRON_SWORD));
            this.entityData.set(DATA_DISPLAY_STACK, parsed);
        }
        this.entityData.set(DATA_ORBIT_INDEX, compound.getInt("OrbitIndex"));
        this.entityData.set(DATA_ORBIT_TOTAL, Math.max(1, compound.getInt("OrbitTotal")));
        this.attackCooldown = compound.getInt("AttackCooldown");
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag compound) {
        if (this.controllerUuid != null) {
            compound.putUUID("ControllerUuid", this.controllerUuid);
        }
        ItemStack display = this.getDisplayStack();
        if (!display.isEmpty()) {
            compound.put("DisplayStack", display.save(this.registryAccess()));
        }
        compound.putInt("OrbitIndex", this.entityData.get(DATA_ORBIT_INDEX));
        compound.putInt("OrbitTotal", this.entityData.get(DATA_ORBIT_TOTAL));
        compound.putInt("AttackCooldown", this.attackCooldown);
    }
}
