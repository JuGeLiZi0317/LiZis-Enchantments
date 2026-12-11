package com.lizi.enchantments.entity;

import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.registry.ModEnchantments;
import com.lizi.enchantments.registry.ModEntities;
import com.lizi.enchantments.util.WeaponDamageHelper;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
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
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;

/**
 * 投掷镐实体（lizi_enchantments:thrown_pickaxe）。
 * - 命中实体：按镐真实面板攻击力 + 原附魔结算伤害并消耗 1 点耐久后返还。
 * - 命中方块：执行“阶段一四周扩散 -> 阶段二沿投掷方向向前穿孔”的两阶段合法挖掘，
 *   严格校验破坏硬度、挖掘等级（isCorrectToolForDrops）、领地权限（mayInteract + BreakEvent），
 *   通过 Block.dropResources 完整兼容时运、精准采集与自动冶炼，每破坏一格扣除 1 点耐久。
 * - 全套防丢返还逻辑（命中/挖完/不可破坏/掉虚空/离线/死亡/跨维度/满背包安全兜底）。
 */
public class ThrownPickaxeEntity extends AbstractArrow {
    private static final EntityDataAccessor<ItemStack> DATA_PICKAXE_STACK =
            SynchedEntityData.defineId(ThrownPickaxeEntity.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<Byte> DATA_THROW_LEVEL =
            SynchedEntityData.defineId(ThrownPickaxeEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> DATA_RETURNING =
            SynchedEntityData.defineId(ThrownPickaxeEntity.class, EntityDataSerializers.BOOLEAN);

    private static final int MAX_OUTBOUND_FLIGHT_TICKS = 160;

    private boolean dealtDamage;
    private boolean minedBlocks;
    private boolean broken;
    private int originalSlot = -1;
    @Nullable
    private UUID throwerUuid;
    private Vec3 launchDirection = new Vec3(0.0D, 0.0D, 1.0D);
    public int clientReturnTickCount;

    public ThrownPickaxeEntity(EntityType<? extends ThrownPickaxeEntity> entityType, Level level) {
        super(entityType, level);
    }

    public ThrownPickaxeEntity(Level level, LivingEntity shooter, ItemStack pickaxeStack, int throwLevel, int originalSlot) {
        super(ModEntities.THROWN_PICKAXE.get(), shooter, level, pickaxeStack, null);
        this.throwerUuid = shooter.getUUID();
        this.originalSlot = originalSlot;
        this.launchDirection = shooter.getLookAngle().normalize();
        this.entityData.set(DATA_PICKAXE_STACK, pickaxeStack.copy());
        this.entityData.set(DATA_THROW_LEVEL, (byte) Mth.clamp(throwLevel, 1, 127));
        this.entityData.set(DATA_RETURNING, false);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_PICKAXE_STACK, new ItemStack(Items.IRON_PICKAXE));
        builder.define(DATA_THROW_LEVEL, (byte) 1);
        builder.define(DATA_RETURNING, false);
    }

    @Override
    public void setOwner(@Nullable Entity entity) {
        super.setOwner(entity);
        if (entity != null) {
            this.throwerUuid = entity.getUUID();
        }
    }

    public ItemStack getPickaxeStack() {
        return this.entityData.get(DATA_PICKAXE_STACK);
    }

    public int getThrowLevel() {
        return Math.max(1, this.entityData.get(DATA_THROW_LEVEL));
    }

    public boolean isReturning() {
        return this.entityData.get(DATA_RETURNING);
    }

    public void setLaunchDirection(Vec3 direction) {
        if (direction.lengthSqr() > 1.0E-5D) {
            this.launchDirection = direction.normalize();
        }
    }

    private void startReturning() {
        if (!this.isReturning()) {
            this.entityData.set(DATA_RETURNING, true);
        }
        this.setNoPhysics(true);
        this.inGround = false;
    }

    @Override
    public void tick() {
        if (!this.level().isClientSide() && this.broken) {
            this.discard();
            return;
        }

        if (!this.isReturning()) {
            if (this.inGround
                    || this.inGroundTime > 0
                    || this.dealtDamage
                    || this.minedBlocks
                    || this.getY() < this.level().getMinBuildHeight() + 1.0D
                    || this.tickCount > MAX_OUTBOUND_FLIGHT_TICKS) {
                this.startReturning();
            }
        }

        if (this.isReturning()) {
            this.setNoPhysics(true);
            this.inGround = false;
            if (!this.level().isClientSide()) {
                if (handleServerReturnTick()) {
                    return;
                }
            } else {
                handleClientReturnTick();
            }
        }

        super.tick();
    }

    private boolean handleServerReturnTick() {
        Entity owner = this.getOwner();
        if (owner != null) {
            if (!owner.isAlive() || (owner instanceof Player player && player.isSpectator())) {
                dropPickaxeSafelyAndDiscard();
                return true;
            }
            applyReturnVelocity(owner);
            if (owner instanceof Player player && this.distanceToSqr(owner.getEyePosition()) < 2.25D) {
                deliverPickaxeToPlayer(player);
                return true;
            }
            return false;
        }

        MinecraftServer server = this.level().getServer();
        if (this.throwerUuid != null && server != null) {
            ServerPlayer onlineOwner = server.getPlayerList().getPlayer(this.throwerUuid);
            if (onlineOwner != null) {
                if (onlineOwner.isAlive() && !onlineOwner.isSpectator()) {
                    deliverPickaxeToPlayer(onlineOwner);
                } else {
                    dropPickaxeSafelyAndDiscard();
                }
                return true;
            }

            if (this.pickup != Pickup.ALLOWED) {
                this.discard();
                return true;
            }
            this.setNoGravity(true);
            this.setDeltaMovement(Vec3.ZERO);
            if (this.getY() < this.level().getMinBuildHeight() + 1.0D) {
                this.setPos(this.getX(), this.level().getMinBuildHeight() + 1.0D, this.getZ());
            }
            return true;
        }

        dropPickaxeSafelyAndDiscard();
        return true;
    }

    private void handleClientReturnTick() {
        Entity owner = this.getOwner();
        if (owner != null && owner.isAlive()) {
            applyReturnVelocity(owner);
            if (this.clientReturnTickCount == 0) {
                this.playSound(SoundEvents.TRIDENT_RETURN, 2.0F, 1.05F);
            }
            this.clientReturnTickCount++;
        }
    }

    private void applyReturnVelocity(Entity owner) {
        int level = this.getThrowLevel();
        double returnAccel = LiziEnchantmentsConfig.PICKAXE_THROW_RETURN_SPEED_BASE.get()
                + Math.max(0, level - 1) * LiziEnchantmentsConfig.PICKAXE_THROW_RETURN_SPEED_PER_LEVEL.get();
        Vec3 toOwner = owner.getEyePosition().subtract(this.position());
        double dist = toOwner.length();
        if (dist > 1.0E-4D) {
            this.setPosRaw(this.getX(), this.getY() + toOwner.y * 0.015D * level, this.getZ());
            if (this.level().isClientSide()) {
                this.yOld = this.getY();
            }
            Vec3 newVel = this.getDeltaMovement().scale(0.92D).add(toOwner.scale(returnAccel / dist));
            double maxReturnSpeed = 2.5D + level * 0.45D;
            if (newVel.lengthSqr() > maxReturnSpeed * maxReturnSpeed) {
                newVel = newVel.normalize().scale(maxReturnSpeed);
            }
            this.setDeltaMovement(newVel);
        }
    }

    @Override
    protected void onBelowWorld() {
        if (this.pickup != Pickup.ALLOWED) {
            this.discard();
            return;
        }
        this.setPos(this.getX(), this.level().getMinBuildHeight() + 1.0D, this.getZ());
        this.setDeltaMovement(0.0D, 0.4D, 0.0D);
        this.startReturning();
    }

    @Nullable
    @Override
    protected EntityHitResult findHitEntity(Vec3 startVec, Vec3 endVec) {
        return (this.dealtDamage || this.minedBlocks || this.isReturning()) ? null : super.findHitEntity(startVec, endVec);
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        if (this.dealtDamage || this.isReturning() || this.broken) {
            return;
        }

        Entity target = result.getEntity();
        Entity owner = this.getOwner();
        ItemStack pickaxeStack = this.getPickupItemStackOrigin();
        DamageSource damageSource = this.damageSources().trident(this, owner != null ? owner : this);

        float damage = WeaponDamageHelper.computeBaseAttackDamage(pickaxeStack);
        if (this.level() instanceof ServerLevel serverLevel) {
            damage = EnchantmentHelper.modifyDamage(serverLevel, pickaxeStack, target, damageSource, damage);
        }
        damage *= (float) LiziEnchantmentsConfig.PICKAXE_THROW_DAMAGE_MULTIPLIER.get().doubleValue();

        this.dealtDamage = true;

        if (target.hurt(damageSource, damage)) {
            if (target.getType() != EntityType.ENDERMAN) {
                if (this.level() instanceof ServerLevel serverLevel) {
                    EnchantmentHelper.doPostAttackEffectsWithItemSource(serverLevel, target, damageSource, pickaxeStack);
                }
                if (target instanceof LivingEntity livingTarget) {
                    this.doKnockback(livingTarget, damageSource);
                    this.doPostHurtEffects(livingTarget);
                }
            }

            if (this.level() instanceof ServerLevel serverLevel && consumeOneDurabilityAndCheckBreak(serverLevel, pickaxeStack, owner)) {
                return;
            }
        }

        this.setDeltaMovement(this.getDeltaMovement().multiply(-0.08D, -0.1D, -0.08D));
        this.playSound(SoundEvents.TRIDENT_HIT, 1.0F, 0.95F);
        this.startReturning();
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        if (this.minedBlocks || this.isReturning() || this.broken) {
            this.startReturning();
            return;
        }

        this.minedBlocks = true;

        if (this.level() instanceof ServerLevel serverLevel) {
            executeTwoPhaseMining(serverLevel, result.getBlockPos());
            if (this.broken || this.isRemoved()) {
                return;
            }
        }

        this.playSound(SoundEvents.TRIDENT_HIT_GROUND, 0.85F, 1.0F);
        this.setDeltaMovement(this.getDeltaMovement().scale(-0.1D));
        this.startReturning();
    }

    /**
     * 命中方块时的两阶段挖掘事务：
     * - 阶段一（四周扩散）：以 hitPos 为中心，按欧氏距离升序挖掘切比雪夫半径 <= spreadRadius 内的合法方块。
     * - 阶段二（向前穿孔）：若仍有剩余额度，沿投掷方向向量体素步进继续挖掘前方合法方块，遇不可破坏方块或权限阻挡停止。
     */
    private void executeTwoPhaseMining(ServerLevel level, BlockPos hitPos) {
        Player ownerPlayer = this.getOwner() instanceof Player p ? p : null;
        if (ownerPlayer == null) {
            return;
        }

        ItemStack pickaxeStack = this.getPickupItemStackOrigin();
        if (pickaxeStack.isEmpty()) {
            return;
        }

        int efficiencyLevel = ModEnchantments.getEnchantmentLevel(pickaxeStack, Enchantments.EFFICIENCY);
        int budget = LiziEnchantmentsConfig.PICKAXE_THROW_BASE_BLOCKS.get()
                + efficiencyLevel * LiziEnchantmentsConfig.PICKAXE_THROW_BLOCKS_PER_EFFICIENCY_LEVEL.get();
        if (budget <= 0) {
            return;
        }

        // 先校验撞击点本身：若命中点不可破坏、挖掘等级不足或无权交互，则直接停止并返还
        Set<BlockPos> visited = new HashSet<>();
        visited.add(hitPos.immutable());
        BreakOutcome firstOutcome = tryBreakSingleBlock(level, hitPos, ownerPlayer, pickaxeStack);
        if (firstOutcome == BreakOutcome.BROKE_TOOL || firstOutcome == BreakOutcome.INVALID) {
            return;
        }
        budget--;
        if (budget <= 0) {
            return;
        }

        // ==================== 阶段一：四周扩散 ====================
        int spreadRadius = LiziEnchantmentsConfig.PICKAXE_THROW_SPREAD_RADIUS.get();
        if (spreadRadius > 0) {
            List<BlockPos> candidates = new ArrayList<>();
            for (int dx = -spreadRadius; dx <= spreadRadius; dx++) {
                for (int dy = -spreadRadius; dy <= spreadRadius; dy++) {
                    for (int dz = -spreadRadius; dz <= spreadRadius; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) {
                            continue;
                        }
                        candidates.add(hitPos.offset(dx, dy, dz));
                    }
                }
            }
            candidates.sort(Comparator.comparingDouble(pos -> pos.distSqr(hitPos)));

            for (BlockPos candidate : candidates) {
                if (budget <= 0 || this.broken) {
                    return;
                }
                visited.add(candidate.immutable());
                BreakOutcome outcome = tryBreakSingleBlock(level, candidate, ownerPlayer, pickaxeStack);
                if (outcome == BreakOutcome.BROKE_TOOL) {
                    return;
                }
                if (outcome == BreakOutcome.BROKEN) {
                    budget--;
                }
            }
        }

        // ==================== 阶段二：向前穿孔 ====================
        if (budget > 0 && !this.broken) {
            int maxDrillLength = LiziEnchantmentsConfig.PICKAXE_THROW_MAX_DRILL_LENGTH.get();
            Vec3 dir = this.launchDirection.lengthSqr() > 1.0E-5D
                    ? this.launchDirection.normalize()
                    : this.getDeltaMovement().normalize();
            if (dir.lengthSqr() <= 1.0E-5D) {
                return;
            }

            Vec3 origin = Vec3.atCenterOf(hitPos);
            double stepSize = 0.35D;
            int maxSteps = (int) Math.ceil(maxDrillLength / stepSize);

            for (int step = 1; step <= maxSteps && budget > 0 && !this.broken; step++) {
                Vec3 sample = origin.add(dir.scale(step * stepSize));
                BlockPos drillPos = BlockPos.containing(sample);
                if (!visited.add(drillPos.immutable())) {
                    continue;
                }

                BlockState state = level.getBlockState(drillPos);
                if (state.isAir() || !state.getFluidState().isEmpty()) {
                    continue;
                }
                // 遇到基岩等不可破坏方块立即终止向前穿孔
                if (state.getDestroySpeed(level, drillPos) < 0.0F) {
                    break;
                }

                BreakOutcome outcome = tryBreakSingleBlock(level, drillPos, ownerPlayer, pickaxeStack);
                if (outcome == BreakOutcome.BROKE_TOOL) {
                    return;
                }
                if (outcome == BreakOutcome.INVALID) {
                    // 遇挖掘等级不足或领地保护阻挡时停止穿孔
                    break;
                }
                if (outcome == BreakOutcome.BROKEN) {
                    budget--;
                }
            }
        }
    }

    private BreakOutcome tryBreakSingleBlock(
            ServerLevel level,
            BlockPos pos,
            Player ownerPlayer,
            ItemStack pickaxeStack
    ) {
        if (!level.isInWorldBounds(pos)) {
            return BreakOutcome.INVALID;
        }

        BlockState state = level.getBlockState(pos);
        // 1. 排除空气、流体与不可破坏方块（如基岩）
        if (state.isAir() || state.getDestroySpeed(level, pos) < 0.0F || !state.getFluidState().isEmpty()) {
            return BreakOutcome.INVALID;
        }

        // 2. 严格校验挖掘等级，防止低级镐远程破坏高阶矿石/黑曜石
        if (!pickaxeStack.isCorrectToolForDrops(state)) {
            return BreakOutcome.INVALID;
        }

        // 3. 校验原版交互权限与 NeoForge BreakEvent（兼容各类领地保护模组）
        if (!level.mayInteract(ownerPlayer, pos)) {
            return BreakOutcome.INVALID;
        }
        BlockEvent.BreakEvent breakEvent = new BlockEvent.BreakEvent(level, pos, state, ownerPlayer);
        NeoForge.EVENT_BUS.post(breakEvent);
        if (breakEvent.isCanceled()) {
            return BreakOutcome.INVALID;
        }

        // 4. 先取出 BlockEntity，再用真实 pickaxeStack 结算掉落物（自动兼容时运、精准采集、自动冶炼 GLM）
        BlockEntity blockEntity = level.getBlockEntity(pos);
        Block.dropResources(state, level, pos, blockEntity, ownerPlayer, pickaxeStack);

        level.removeBlock(pos, false);
        level.levelEvent(2001, pos, Block.getId(state));

        // 5. 每破坏一格消耗 1 点耐久（创造模式不扣耐久）
        if (consumeOneDurabilityAndCheckBreak(level, pickaxeStack, ownerPlayer)) {
            return BreakOutcome.BROKE_TOOL;
        }
        return BreakOutcome.BROKEN;
    }

    private boolean consumeOneDurabilityAndCheckBreak(ServerLevel level, ItemStack pickaxeStack, @Nullable Entity owner) {
        if (this.pickup != Pickup.ALLOWED || pickaxeStack.isEmpty()) {
            return false;
        }
        boolean[] didBreak = {false};
        LivingEntity holder = owner instanceof LivingEntity living ? living : null;
        pickaxeStack.hurtAndBreak(1, level, holder, brokenItem -> didBreak[0] = true);
        if (didBreak[0] || pickaxeStack.isEmpty()) {
            this.broken = true;
            level.playSound(null, this.getX(), this.getY(), this.getZ(),
                    SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, 1.0F, 1.0F);
            this.discard();
            return true;
        }
        this.entityData.set(DATA_PICKAXE_STACK, pickaxeStack.copy());
        return false;
    }

    @Override
    protected void doKnockback(LivingEntity entity, DamageSource damageSource) {
        ItemStack weapon = this.getWeaponItem();
        double knockback = (weapon != null && !weapon.isEmpty() && this.level() instanceof ServerLevel serverLevel)
                ? EnchantmentHelper.modifyKnockback(serverLevel, weapon, entity, damageSource, 0.0F)
                : 0.0D;
        if (knockback > 0.0D) {
            double resistance = Math.max(0.0D, 1.0D - entity.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
            Vec3 horizontal = this.getDeltaMovement().multiply(1.0D, 0.0D, 1.0D);
            if (horizontal.lengthSqr() > 1.0E-6D) {
                Vec3 impulse = horizontal.normalize().scale(knockback * 0.6D * resistance);
                entity.push(impulse.x, 0.1D, impulse.z);
            }
        }
    }

    private void deliverPickaxeToPlayer(Player player) {
        if (this.broken || this.pickup != Pickup.ALLOWED) {
            this.discard();
            return;
        }

        ItemStack copy = this.getPickupItem();
        if (!copy.isEmpty()) {
            boolean placed = false;
            if (this.originalSlot >= 0 && this.originalSlot < 36 && player.getInventory().getItem(this.originalSlot).isEmpty()) {
                player.getInventory().setItem(this.originalSlot, copy);
                placed = true;
            } else if (player.getInventory().add(copy)) {
                placed = true;
            }

            if (!placed) {
                ItemEntity dropped = new ItemEntity(player.level(), player.getX(), player.getY(), player.getZ(), copy);
                dropped.setNoPickUpDelay();
                dropped.setDeltaMovement(Vec3.ZERO);
                player.level().addFreshEntity(dropped);
            } else {
                player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.4F, 1.4F);
            }
        }
        this.discard();
    }

    private void dropPickaxeSafelyAndDiscard() {
        if (!this.level().isClientSide() && !this.broken && this.pickup == Pickup.ALLOWED) {
            ItemStack copy = this.getPickupItem();
            if (!copy.isEmpty()) {
                double safeY = Math.max(this.getY(), this.level().getMinBuildHeight() + 1.0D);
                ItemEntity dropped = new ItemEntity(this.level(), this.getX(), safeY, this.getZ(), copy);
                dropped.setNoPickUpDelay();
                dropped.setDeltaMovement(Vec3.ZERO);
                this.level().addFreshEntity(dropped);
            }
        }
        this.discard();
    }

    @Override
    public void playerTouch(Player player) {
        if (!this.level().isClientSide() && this.isReturning() && this.ownedBy(player)) {
            deliverPickaxeToPlayer(player);
        }
    }

    @Override
    protected boolean tryPickup(Player player) {
        if (this.ownedBy(player)) {
            deliverPickaxeToPlayer(player);
            return true;
        }
        return false;
    }

    @Override
    public ItemStack getWeaponItem() {
        return this.getPickupItemStackOrigin();
    }

    @Override
    protected ItemStack getDefaultPickupItem() {
        return new ItemStack(Items.IRON_PICKAXE);
    }

    @Override
    protected SoundEvent getDefaultHitGroundSoundEvent() {
        return SoundEvents.TRIDENT_HIT_GROUND;
    }

    @Override
    protected void tickDespawn() {
        if (this.pickup != Pickup.ALLOWED) {
            super.tickDespawn();
        }
    }

    @Override
    protected float getWaterInertia() {
        return 0.99F;
    }

    @Override
    public boolean shouldRender(double x, double y, double z) {
        return true;
    }

    @Override
    public void addAdditionalSaveData(CompoundTag compound) {
        super.addAdditionalSaveData(compound);
        compound.putBoolean("DealtDamage", this.dealtDamage);
        compound.putBoolean("MinedBlocks", this.minedBlocks);
        compound.putBoolean("Broken", this.broken);
        compound.putBoolean("Returning", this.isReturning());
        compound.putByte("ThrowLevel", this.entityData.get(DATA_THROW_LEVEL));
        compound.putInt("OriginalSlot", this.originalSlot);
        compound.putDouble("LaunchDirX", this.launchDirection.x);
        compound.putDouble("LaunchDirY", this.launchDirection.y);
        compound.putDouble("LaunchDirZ", this.launchDirection.z);
        if (this.throwerUuid != null) {
            compound.putUUID("ThrowerUuid", this.throwerUuid);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag compound) {
        super.readAdditionalSaveData(compound);
        this.dealtDamage = compound.getBoolean("DealtDamage");
        this.minedBlocks = compound.getBoolean("MinedBlocks");
        this.broken = compound.getBoolean("Broken");
        this.entityData.set(DATA_RETURNING, compound.getBoolean("Returning"));
        this.entityData.set(DATA_THROW_LEVEL, (byte) Math.max(1, compound.getByte("ThrowLevel")));
        this.originalSlot = compound.contains("OriginalSlot") ? compound.getInt("OriginalSlot") : -1;
        if (compound.contains("LaunchDirX")) {
            this.setLaunchDirection(new Vec3(
                    compound.getDouble("LaunchDirX"),
                    compound.getDouble("LaunchDirY"),
                    compound.getDouble("LaunchDirZ")
            ));
        }
        if (compound.hasUUID("ThrowerUuid")) {
            this.throwerUuid = compound.getUUID("ThrowerUuid");
        }
        ItemStack origin = this.getPickupItemStackOrigin();
        if (!origin.isEmpty()) {
            this.entityData.set(DATA_PICKAXE_STACK, origin.copy());
        }
    }

    private enum BreakOutcome {
        BROKEN,
        INVALID,
        BROKE_TOOL
    }
}
