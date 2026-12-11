package com.lizi.enchantments.entity;

import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.registry.ModEntities;
import com.lizi.enchantments.util.LiziEntityHelper;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.MinecraftServer;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 奇点漩涡实体（lizi_enchantments:gravity_well）。
 * - 轻量无碰撞、无重力、不可被攻击，同步半径与剩余刻数至客户端用于螺旋聚拢粒子渲染；
 * - 服务端每 Tick 将半径内合法目标向心平滑牵引，距中心 <= 0.8 格时施加 0.65 速度阻尼稳定聚团，防止穿心弹飞；
 * - 通过每玩家活跃队列执行 maxActivePerPlayer 上限保护，超限时顶掉最早生成的漩涡。
 */
public class GravityWellEntity extends Entity {
    private static final double CORE_DAMPING_RADIUS = 0.8D;
    private static final double CORE_DAMPING_FACTOR = 0.65D;
    private static final double MAX_PULL_TOTAL_SPEED = 1.15D;

    private static final EntityDataAccessor<Float> DATA_RADIUS =
            SynchedEntityData.defineId(GravityWellEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> DATA_REMAINING_TICKS =
            SynchedEntityData.defineId(GravityWellEntity.class, EntityDataSerializers.INT);

    /** 每名玩家当前活跃漩涡 UUID 队列（按创建顺序），用于执行 maxActivePerPlayer 限流 */
    private static final Map<UUID, Deque<UUID>> ACTIVE_WELLS_BY_OWNER = new ConcurrentHashMap<>();

    @Nullable
    private UUID ownerUuid;

    public GravityWellEntity(EntityType<? extends GravityWellEntity> entityType, Level level) {
        super(entityType, level);
        this.noPhysics = true;
        this.setNoGravity(true);
    }

    public GravityWellEntity(
            ServerLevel level,
            Vec3 centerPos,
            @Nullable UUID ownerUuid,
            float radius,
            int durationTicks
    ) {
        this(ModEntities.GRAVITY_WELL.get(), level);
        this.ownerUuid = ownerUuid;
        this.setPos(centerPos);
        this.entityData.set(DATA_RADIUS, Math.max(1.0F, radius));
        this.entityData.set(DATA_REMAINING_TICKS, Math.max(1, durationTicks));
    }

    public static void clearServerCache() {
        ACTIVE_WELLS_BY_OWNER.clear();
    }

    /**
     * 为玩家注册新生成的漩涡并执行 maxActivePerPlayer 队列上限保护：超限时顶掉最早生成的漩涡。
     */
    public static void registerAndEnforceLimit(ServerLevel level, GravityWellEntity well) {
        UUID ownerId = well.ownerUuid;
        if (ownerId == null) {
            return;
        }
        int maxActive = Math.max(1, LiziEnchantmentsConfig.GRAVITY_WELL_MAX_ACTIVE_PER_PLAYER.get());
        Deque<UUID> queue = ACTIVE_WELLS_BY_OWNER.computeIfAbsent(ownerId, id -> new ArrayDeque<>());

        synchronized (queue) {
            MinecraftServer server = level.getServer();
            // 先清理已失效条目
            queue.removeIf(id -> {
                Entity e = findEntityAcrossLevels(server, id);
                return !(e instanceof GravityWellEntity w && w.isAlive());
            });
            // 超限时依次移除最早生成的漩涡
            while (queue.size() >= maxActive) {
                UUID oldestId = queue.pollFirst();
                if (oldestId != null) {
                    Entity oldest = findEntityAcrossLevels(server, oldestId);
                    if (oldest instanceof GravityWellEntity oldWell && oldWell.isAlive()) {
                        oldWell.dissipateSilently();
                    }
                }
            }
            queue.addLast(well.getUUID());
        }
    }

    @Nullable
    private static Entity findEntityAcrossLevels(@Nullable MinecraftServer server, UUID uuid) {
        if (server == null) {
            return null;
        }
        for (ServerLevel lvl : server.getAllLevels()) {
            Entity e = lvl.getEntity(uuid);
            if (e != null) {
                return e;
            }
        }
        return null;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_RADIUS, 5.0F);
        builder.define(DATA_REMAINING_TICKS, 40);
    }

    public float getWellRadius() {
        return this.entityData.get(DATA_RADIUS);
    }

    public int getRemainingTicks() {
        return this.entityData.get(DATA_REMAINING_TICKS);
    }

    @Override
    public void onRemovedFromLevel() {
        super.onRemovedFromLevel();
        if (!this.level().isClientSide() && this.ownerUuid != null) {
            Deque<UUID> queue = ACTIVE_WELLS_BY_OWNER.get(this.ownerUuid);
            if (queue != null) {
                synchronized (queue) {
                    queue.remove(this.getUUID());
                    if (queue.isEmpty()) {
                        ACTIVE_WELLS_BY_OWNER.remove(this.ownerUuid, queue);
                    }
                }
            }
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            tickClientParticles();
            return;
        }

        ServerLevel serverLevel = (ServerLevel) this.level();
        if (!LiziEnchantmentsConfig.GRAVITY_WELL.isEnabled()) {
            dissipateWithSound(serverLevel);
            return;
        }

        int left = this.getRemainingTicks() - 1;
        if (left <= 0) {
            dissipateWithSound(serverLevel);
            return;
        }
        this.entityData.set(DATA_REMAINING_TICKS, left);

        pullNearbyEntities(serverLevel);
    }

    private void pullNearbyEntities(ServerLevel level) {
        double radius = this.getWellRadius();
        double radiusSqr = radius * radius;
        double pullStrength = LiziEnchantmentsConfig.GRAVITY_WELL_PULL_STRENGTH.get();
        Vec3 center = this.position();
        Entity owner = this.ownerUuid != null ? level.getEntity(this.ownerUuid) : null;

        AABB box = this.getBoundingBox().inflate(radius);
        List<LivingEntity> targets = level.getEntitiesOfClass(
                LivingEntity.class,
                box,
                candidate -> candidate.distanceToSqr(center) <= radiusSqr && isValidPullTarget(owner, candidate)
        );

        for (LivingEntity target : targets) {
            Vec3 toCenter = center.subtract(target.getBoundingBox().getCenter());
            double dist = toCenter.length();

            if (dist > CORE_DAMPING_RADIUS) {
                double norm = Mth.clamp(dist / Math.max(0.5D, radius), 0.0D, 1.0D);
                double falloff = 1.0D - 0.50D * norm;
                Vec3 accel = toCenter.scale((pullStrength * falloff) / dist);
                Vec3 nextVel = target.getDeltaMovement().add(accel);
                double speed = nextVel.length();
                if (speed > MAX_PULL_TOTAL_SPEED) {
                    nextVel = nextVel.scale(MAX_PULL_TOTAL_SPEED / speed);
                }
                target.setDeltaMovement(nextVel);
            } else {
                // 核心阻尼：让目标稳稳聚团于奇点中心，避免穿心飞出
                target.setDeltaMovement(target.getDeltaMovement().scale(CORE_DAMPING_FACTOR));
            }

            // 防止目标在悬空漩涡内长时间积攒异常坠落高度
            if (target.fallDistance > 2.0F) {
                target.fallDistance = 2.0F;
            }
            if (target instanceof Player) {
                target.hurtMarked = true;
            }
        }
    }

    private boolean isValidPullTarget(@Nullable Entity owner, LivingEntity candidate) {
        if (!candidate.isAlive() || candidate.isRemoved()) {
            return false;
        }
        if (candidate.isSpectator() || candidate.isInvulnerable() || !candidate.isAttackable()) {
            return false;
        }
        if (candidate instanceof Player player && (player.isCreative() || player.isSpectator())) {
            return false;
        }
        if (this.ownerUuid != null && this.ownerUuid.equals(candidate.getUUID())) {
            return false;
        }
        if (owner != null) {
            if (owner.isAlliedTo(candidate) || candidate.isAlliedTo(owner)) {
                return false;
            }
            if (owner instanceof Player ownerPlayer && candidate instanceof Player targetPlayer
                    && !ownerPlayer.canHarmPlayer(targetPlayer)) {
                return false;
            }
        }
        if (candidate instanceof OwnableEntity ownable && ownable.getOwnerUUID() != null) {
            return false;
        }
        if (LiziEntityHelper.isBossOrProtected(candidate) && !LiziEnchantmentsConfig.GRAVITY_WELL_ALLOW_BOSSES.get()) {
            return false;
        }
        if (LiziEnchantmentsConfig.GRAVITY_WELL_HOSTILE_ONLY.get() && !(candidate instanceof Enemy)) {
            return false;
        }
        return true;
    }

    private void tickClientParticles() {
        Level level = this.level();
        double radius = this.getWellRadius();
        double cx = this.getX();
        double cy = this.getY();
        double cz = this.getZ();

        // 球面边缘向奇点中心螺旋汇聚的虚空粒子
        int rimCount = Mth.clamp((int) Math.round(radius * 2.0D), 6, 18);
        double baseSpin = this.tickCount * 0.28D;
        for (int i = 0; i < rimCount; i++) {
            double theta = baseSpin + (Math.PI * 2.0D * i) / rimCount + (this.random.nextDouble() - 0.5D) * 0.25D;
            double phi = (this.random.nextDouble() - 0.5D) * Math.PI * 0.85D;
            double r = radius * (0.65D + this.random.nextDouble() * 0.35D);

            double cosPhi = Math.cos(phi);
            double px = cx + Math.cos(theta) * cosPhi * r;
            double py = cy + Math.sin(phi) * r;
            double pz = cz + Math.sin(theta) * cosPhi * r;

            // 速度方向朝中心偏切向，呈现明显旋涡吸入视觉
            double dx = cx - px;
            double dy = cy - py;
            double dz = cz - pz;
            double len = Math.max(0.01D, Math.sqrt(dx * dx + dy * dy + dz * dz));
            double pullSpd = 0.22D;
            double tx = -Math.sin(theta) * 0.08D;
            double tz = Math.cos(theta) * 0.08D;

            level.addParticle(
                    (i & 1) == 0 ? ParticleTypes.REVERSE_PORTAL : ParticleTypes.PORTAL,
                    px, py, pz,
                    (dx / len) * pullSpd + tx,
                    (dy / len) * pullSpd,
                    (dz / len) * pullSpd + tz
            );
        }

        // 核心深色虚空粒子
        level.addParticle(ParticleTypes.DRAGON_BREATH,
                cx + (this.random.nextDouble() - 0.5D) * 0.35D,
                cy + (this.random.nextDouble() - 0.5D) * 0.35D,
                cz + (this.random.nextDouble() - 0.5D) * 0.35D,
                0.0D, 0.01D, 0.0D);
        if (this.tickCount % 2 == 0) {
            level.addParticle(ParticleTypes.SQUID_INK,
                    cx + (this.random.nextDouble() - 0.5D) * 0.2D,
                    cy + (this.random.nextDouble() - 0.5D) * 0.2D,
                    cz + (this.random.nextDouble() - 0.5D) * 0.2D,
                    0.0D, 0.0D, 0.0D);
        }
    }

    private void dissipateWithSound(ServerLevel level) {
        level.playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.65F, 1.35F);
        level.sendParticles(ParticleTypes.REVERSE_PORTAL, this.getX(), this.getY(), this.getZ(),
                18, 0.4D, 0.4D, 0.4D, 0.12D);
        this.discard();
    }

    private void dissipateSilently() {
        this.discard();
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
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag compound) {
        if (compound.hasUUID("OwnerUuid")) {
            this.ownerUuid = compound.getUUID("OwnerUuid");
        }
        this.entityData.set(DATA_RADIUS, compound.contains("Radius") ? compound.getFloat("Radius") : 5.0F);
        this.entityData.set(DATA_REMAINING_TICKS, compound.getInt("RemainingTicks"));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag compound) {
        if (this.ownerUuid != null) {
            compound.putUUID("OwnerUuid", this.ownerUuid);
        }
        compound.putFloat("Radius", this.getWellRadius());
        compound.putInt("RemainingTicks", this.getRemainingTicks());
    }
}
