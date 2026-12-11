package com.lizi.enchantments.entity;

import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.registry.ModEntities;
import com.lizi.enchantments.util.HomingHelper;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.DirectionalPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;

/**
 * 方块投射实体（lizi_enchantments:thrown_block）。
 * - 同步 BlockState 到客户端渲染飞行中旋转的真实方块。
 * - 支持铁砧重击、岩浆/营火点燃、粘液块大幅击退、细雪/冰块冻结缓慢、蜘蛛网脚下生成、0 引信 TNT 撞击即爆。
 * - 支持多重射击防刷保护：canPlaceBlock == false 的次级弹道仅造成伤害并碎裂为粒子，绝不放置或掉落方块。
 */
public class ThrownBlockEntity extends Projectile {
    private static final EntityDataAccessor<BlockState> DATA_BLOCK_STATE =
            SynchedEntityData.defineId(ThrownBlockEntity.class, EntityDataSerializers.BLOCK_STATE);
    private static final EntityDataAccessor<Boolean> DATA_WEIGHTLESS =
            SynchedEntityData.defineId(ThrownBlockEntity.class, EntityDataSerializers.BOOLEAN);

    private static final int MAX_FLIGHT_TICKS = 400;

    private boolean canPlaceBlock = true;
    private boolean impactExplodeTnt = false;
    private float damageMultiplier = 1.0F;
    private ItemStack sourceStack = ItemStack.EMPTY;
    private int flightTicks = 0;
    private int maxNoGravityTicks = 120;
    private boolean gravityRestored = false;
    private int homingLevel = 0;

    public ThrownBlockEntity(EntityType<? extends ThrownBlockEntity> entityType, Level level) {
        super(entityType, level);
    }

    public ThrownBlockEntity(
            Level level,
            LivingEntity shooter,
            BlockState blockState,
            ItemStack sourceStack,
            boolean canPlaceBlock,
            boolean weightless,
            float damageMultiplier,
            boolean impactExplodeTnt,
            int homingLevel
    ) {
        this(ModEntities.THROWN_BLOCK.get(), level);
        this.setOwner(shooter);
        this.setBlockState(blockState);
        this.sourceStack = sourceStack.isEmpty() ? new ItemStack(blockState.getBlock()) : sourceStack.copyWithCount(1);
        this.canPlaceBlock = canPlaceBlock;
        this.damageMultiplier = damageMultiplier;
        this.impactExplodeTnt = impactExplodeTnt;
        this.homingLevel = Math.max(0, homingLevel);
        this.entityData.set(DATA_WEIGHTLESS, weightless);
        if (weightless) {
            this.setNoGravity(true);
            this.maxNoGravityTicks = LiziEnchantmentsConfig.WEIGHTLESS_MAX_NO_GRAVITY_TICKS.get();
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_BLOCK_STATE, Blocks.COBBLESTONE.defaultBlockState());
        builder.define(DATA_WEIGHTLESS, false);
    }

    public BlockState getBlockState() {
        return this.entityData.get(DATA_BLOCK_STATE);
    }

    public void setBlockState(BlockState state) {
        this.entityData.set(DATA_BLOCK_STATE, state);
    }

    public boolean isWeightlessFlight() {
        return this.entityData.get(DATA_WEIGHTLESS);
    }

    @Override
    public void tick() {
        super.tick();
        this.flightTicks++;

        // 碰撞检测（优先使用速度射线扫描，防止高速穿透）
        HitResult hitResult = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
        if (hitResult.getType() != HitResult.Type.MISS && !EventHooks.onProjectileImpact(this, hitResult)) {
            this.hitTargetOrDeflectSelf(hitResult);
        }
        if (this.isRemoved()) {
            return;
        }

        // 失重超时恢复重力
        if (!this.level().isClientSide() && this.isWeightlessFlight() && !this.gravityRestored) {
            if (this.flightTicks >= this.maxNoGravityTicks) {
                this.setNoGravity(false);
                this.gravityRestored = true;
            }
        }

        // 万象投射 + 寻踪适配：飞行中平滑转向追踪前方目标
        if (!this.level().isClientSide()
                && this.homingLevel > 0
                && LiziEnchantmentsConfig.PAYLOAD_SHOT_ALLOW_HOMING_PAYLOAD.get()) {
            HomingHelper.applyHomingSteering(this, this.getOwner(), null, this.homingLevel, false);
        }

        Vec3 vel = this.getDeltaMovement();
        this.setPos(this.getX() + vel.x, this.getY() + vel.y, this.getZ() + vel.z);
        this.updateRotation();

        // 轻微空气阻力与重力加速度
        double drag = this.isInWater() ? 0.85D : 0.99D;
        double nextY = this.isNoGravity() ? vel.y * drag : vel.y * drag - 0.05D;
        this.setDeltaMovement(vel.x * drag, nextY, vel.z * drag);

        if (!this.level().isClientSide()
                && (this.flightTicks > MAX_FLIGHT_TICKS || this.getY() < this.level().getMinBuildHeight() - 64)) {
            this.discard();
        }
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        super.onHitEntity(result);
        if (this.level().isClientSide()) {
            return;
        }

        ServerLevel serverLevel = (ServerLevel) this.level();
        BlockState state = this.getBlockState();

        // 0 引信 TNT 撞击实体瞬间起爆
        if (this.impactExplodeTnt) {
            explodeOnImpact(serverLevel, result.getLocation());
            this.discard();
            return;
        }

        Entity target = result.getEntity();
        Entity owner = this.getOwner();
        Vec3 vel = this.getDeltaMovement();
        float speed = (float) vel.length();
        float configScale = (float) LiziEnchantmentsConfig.PAYLOAD_SHOT_BLOCK_DAMAGE_SCALE.get().doubleValue();

        // 计算方块硬度（钳制防基岩类 -1 或超高硬度异常）
        float rawHardness = state.getDestroySpeed(serverLevel, this.blockPosition());
        float hardness = Mth.clamp(rawHardness < 0.0F ? 0.0F : rawHardness, 0.0F, 50.0F);

        float damage;
        boolean isAnvil = state.is(BlockTags.ANVIL);
        if (isAnvil) {
            damage = Math.max(10.0F, speed * 8.5F) * configScale * this.damageMultiplier;
            serverLevel.playSound(null, target.getX(), target.getY(), target.getZ(),
                    SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 1.0F, 0.95F);
        } else {
            damage = (2.0F + Mth.sqrt(hardness) * 2.2F) * Mth.clamp(speed, 0.5F, 3.5F)
                    * configScale * this.damageMultiplier;
        }

        float maxImpactDamage = (float) LiziEnchantmentsConfig.PAYLOAD_SHOT_MAX_BLOCK_IMPACT_DAMAGE.get().doubleValue();
        damage = Math.min(damage, maxImpactDamage);

        DamageSource damageSource = isAnvil
                ? this.damageSources().anvil(owner != null ? owner : this)
                : this.damageSources().thrown(this, owner != null ? owner : this);

        target.hurt(damageSource, damage);

        // 特化功能方块命中效果（命中实体不再放置方块）
        applySpecialBlockEffects(serverLevel, state, target, vel);

        // 命中实体后默认直接碎裂消耗（播放方块碎裂音效与粒子），不再以 ItemEntity 形式返还
        if (this.canPlaceBlock && LiziEnchantmentsConfig.PAYLOAD_SHOT_DROP_ON_ENTITY_HIT.get()) {
            dropSourceItem(serverLevel, result.getLocation());
        } else {
            spawnShatterParticles(serverLevel, state, result.getLocation());
            SoundType soundType = state.getSoundType(serverLevel, this.blockPosition(), this);
            serverLevel.playSound(null, target.getX(), target.getY(), target.getZ(),
                    soundType.getBreakSound(), SoundSource.BLOCKS, 0.85F, 1.0F);
        }
        this.discard();
    }

    private void applySpecialBlockEffects(
            ServerLevel level,
            BlockState state,
            Entity target,
            Vec3 vel
    ) {
        // 岩浆块 / 营火：点燃目标
        if (state.is(Blocks.MAGMA_BLOCK) || state.is(BlockTags.CAMPFIRES)) {
            target.igniteForSeconds(5.0F);
        }

        // 粘液块：大幅击退
        if (state.is(Blocks.SLIME_BLOCK)) {
            Vec3 horiz = new Vec3(vel.x, 0.0D, vel.z);
            Vec3 pushDir = horiz.lengthSqr() > 1.0E-5D ? horiz.normalize() : new Vec3(0.0D, 0.0D, 0.0D);
            target.push(pushDir.x * 1.8D, 0.55D, pushDir.z * 1.8D);
            target.hurtMarked = true;
            level.playSound(null, target.getX(), target.getY(), target.getZ(),
                    SoundEvents.SLIME_BLOCK_HIT, SoundSource.BLOCKS, 1.0F, 1.1F);
        }

        // 细雪 / 冰块：冻结与缓慢
        if (state.is(Blocks.POWDER_SNOW) || state.is(BlockTags.ICE)) {
            int required = target.getTicksRequiredToFreeze();
            target.setTicksFrozen(Math.min(required + 100, target.getTicksFrozen() + 140));
            if (target instanceof LivingEntity livingTarget) {
                livingTarget.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 80, 1));
            }
        }

        // 蜘蛛网：命中实体时不放置方块，改为施加短暂强力缓慢模拟缠绕
        if (state.is(Blocks.COBWEB) && target instanceof LivingEntity livingTarget) {
            livingTarget.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 2));
        }
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        if (this.level().isClientSide()) {
            return;
        }

        ServerLevel serverLevel = (ServerLevel) this.level();
        BlockState state = this.getBlockState();

        // 0 引信 TNT 撞击方块瞬间起爆
        if (this.impactExplodeTnt) {
            explodeOnImpact(serverLevel, result.getLocation());
            this.discard();
            return;
        }

        // 多重射击次级弹道：仅碎裂为粒子，绝不放置或掉落方块
        if (!this.canPlaceBlock) {
            spawnShatterParticles(serverLevel, state, result.getLocation());
            SoundType soundType = state.getSoundType(serverLevel, result.getBlockPos(), this);
            serverLevel.playSound(null, result.getBlockPos(), soundType.getBreakSound(), SoundSource.BLOCKS, 0.7F, 1.0F);
            this.discard();
            return;
        }

        boolean placed = false;
        if (LiziEnchantmentsConfig.PAYLOAD_SHOT_ALLOW_PLACE_BLOCKS.get()) {
            placed = tryPlaceBlockOnHit(serverLevel, result, state);
        }

        if (!placed) {
            dropSourceItem(serverLevel, result.getLocation());
        }
        this.discard();
    }

    private boolean tryPlaceBlockOnHit(ServerLevel level, BlockHitResult result, BlockState baseState) {
        BlockPos hitPos = result.getBlockPos();
        Direction face = result.getDirection();
        BlockPos placePos = level.getBlockState(hitPos).canBeReplaced() ? hitPos : hitPos.relative(face);
        Entity owner = this.getOwner();

        BlockState resolvedState = resolvePlacementState(level, placePos, face, baseState);
        if (resolvedState == null || !canPlaceAt(level, placePos, resolvedState, owner)) {
            return false;
        }

        if (!level.setBlock(placePos, resolvedState, Block.UPDATE_ALL)) {
            return false;
        }

        if (resolvedState.is(BlockTags.ANVIL)) {
            level.playSound(null, placePos, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 1.0F, 1.0F);
        } else {
            SoundType soundType = resolvedState.getSoundType(level, placePos, this);
            level.playSound(null, placePos, soundType.getPlaceSound(), SoundSource.BLOCKS,
                    (soundType.getVolume() + 1.0F) / 2.0F, soundType.getPitch() * 0.8F);
        }
        return true;
    }

    @Nullable
    private BlockState resolvePlacementState(ServerLevel level, BlockPos placePos, Direction hitFace, BlockState baseState) {
        // 特化处理火把类墙面附着朝向
        if (hitFace.getAxis().isHorizontal()) {
            Block wallVariant = resolveWallTorchVariant(baseState.getBlock());
            if (wallVariant != null) {
                BlockState wallState = wallVariant.defaultBlockState();
                if (wallState.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
                    wallState = wallState.setValue(BlockStateProperties.HORIZONTAL_FACING, hitFace);
                }
                if (wallState.canSurvive(level, placePos)) {
                    return wallState;
                }
            }
        }

        // 通用方块放置上下文（自动适配朝向、楼梯、原木轴向等）
        DirectionalPlaceContext placeContext = new DirectionalPlaceContext(
                level,
                placePos,
                hitFace.getOpposite(),
                this.sourceStack.isEmpty() ? new ItemStack(baseState.getBlock()) : this.sourceStack,
                hitFace
        );
        BlockState candidate = baseState.getBlock().getStateForPlacement(placeContext);
        if (candidate == null) {
            candidate = baseState;
        }
        return candidate.canSurvive(level, placePos) ? candidate : null;
    }

    @Nullable
    private static Block resolveWallTorchVariant(Block standingBlock) {
        if (standingBlock == Blocks.TORCH) {
            return Blocks.WALL_TORCH;
        }
        if (standingBlock == Blocks.SOUL_TORCH) {
            return Blocks.SOUL_WALL_TORCH;
        }
        if (standingBlock == Blocks.REDSTONE_TORCH) {
            return Blocks.REDSTONE_WALL_TORCH;
        }
        return null;
    }

    private static boolean canPlaceAt(ServerLevel level, BlockPos pos, BlockState state, @Nullable Entity owner) {
        if (!level.isInWorldBounds(pos)) {
            return false;
        }
        if (state.hasBlockEntity() && !LiziEnchantmentsConfig.PAYLOAD_SHOT_ALLOW_BLOCK_ENTITIES.get()) {
            return false;
        }
        if (owner instanceof Player player && !level.mayInteract(player, pos)) {
            return false;
        }
        return level.getBlockState(pos).canBeReplaced();
    }

    private void explodeOnImpact(ServerLevel level, Vec3 pos) {
        level.explode(this, pos.x, pos.y, pos.z, 4.0F, Level.ExplosionInteraction.TNT);
    }

    private void dropSourceItem(ServerLevel level, Vec3 pos) {
        ItemStack drop = this.sourceStack.isEmpty()
                ? new ItemStack(this.getBlockState().getBlock())
                : this.sourceStack.copyWithCount(1);
        if (!drop.isEmpty()) {
            ItemEntity itemEntity = new ItemEntity(level, pos.x, pos.y, pos.z, drop);
            itemEntity.setDefaultPickUpDelay();
            level.addFreshEntity(itemEntity);
        }
    }

    private void spawnShatterParticles(ServerLevel level, BlockState state, Vec3 pos) {
        level.sendParticles(
                new BlockParticleOption(ParticleTypes.BLOCK, state),
                pos.x,
                pos.y,
                pos.z,
                16,
                0.25D,
                0.25D,
                0.25D,
                0.15D
        );
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag compound) {
        super.addAdditionalSaveData(compound);
        compound.put("BlockState", NbtUtils.writeBlockState(this.getBlockState()));
        compound.putBoolean("CanPlaceBlock", this.canPlaceBlock);
        compound.putBoolean("ImpactExplodeTnt", this.impactExplodeTnt);
        compound.putFloat("DamageMultiplier", this.damageMultiplier);
        compound.putBoolean("Weightless", this.isWeightlessFlight());
        compound.putInt("FlightTicks", this.flightTicks);
        compound.putInt("MaxNoGravityTicks", this.maxNoGravityTicks);
        compound.putBoolean("GravityRestored", this.gravityRestored);
        compound.putInt("HomingLevel", this.homingLevel);
        if (!this.sourceStack.isEmpty()) {
            compound.put("SourceStack", this.sourceStack.save(this.registryAccess()));
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag compound) {
        super.readAdditionalSaveData(compound);
        if (compound.contains("BlockState")) {
            this.setBlockState(NbtUtils.readBlockState(this.level().holderLookup(Registries.BLOCK), compound.getCompound("BlockState")));
        }
        this.canPlaceBlock = !compound.contains("CanPlaceBlock") || compound.getBoolean("CanPlaceBlock");
        this.impactExplodeTnt = compound.getBoolean("ImpactExplodeTnt");
        this.damageMultiplier = compound.contains("DamageMultiplier") ? compound.getFloat("DamageMultiplier") : 1.0F;
        boolean weightless = compound.getBoolean("Weightless");
        this.entityData.set(DATA_WEIGHTLESS, weightless);
        this.flightTicks = compound.getInt("FlightTicks");
        this.maxNoGravityTicks = compound.contains("MaxNoGravityTicks") ? compound.getInt("MaxNoGravityTicks") : 120;
        this.gravityRestored = compound.getBoolean("GravityRestored");
        this.homingLevel = compound.getInt("HomingLevel");
        if (compound.contains("SourceStack")) {
            this.sourceStack = ItemStack.parse(this.registryAccess(), compound.getCompound("SourceStack")).orElse(ItemStack.EMPTY);
        } else {
            this.sourceStack = new ItemStack(this.getBlockState().getBlock());
        }
        if (weightless && !this.gravityRestored) {
            this.setNoGravity(true);
        }
    }
}
