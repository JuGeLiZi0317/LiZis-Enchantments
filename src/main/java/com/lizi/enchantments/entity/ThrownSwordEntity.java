package com.lizi.enchantments.entity;

import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.registry.ModEntities;
import java.util.UUID;
import javax.annotation.Nullable;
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
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 飞剑实体（lizi_enchantments:thrown_sword）。
 * - 使用 EntityDataAccessor<ItemStack> 同步真实剑物品到客户端以支持原版与模组剑渲染。
 * - 命中实体时按真实剑的基础攻击力 + 原附魔（锋利/节肢/亡灵/火焰附加/击退等）* damageMultiplier 结算，并消耗 1 点耐久。
 * - 命中实体、撞击方块、掉出建筑最低高度或超时后自动无碰撞返还发射者，并做断线/死亡/跨维度防丢兜底。
 */
public class ThrownSwordEntity extends AbstractArrow {
    private static final EntityDataAccessor<ItemStack> DATA_SWORD_STACK =
            SynchedEntityData.defineId(ThrownSwordEntity.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<Byte> DATA_BLADE_LEVEL =
            SynchedEntityData.defineId(ThrownSwordEntity.class, EntityDataSerializers.BYTE);
    private static final EntityDataAccessor<Boolean> DATA_RETURNING =
            SynchedEntityData.defineId(ThrownSwordEntity.class, EntityDataSerializers.BOOLEAN);

    private static final int MAX_OUTBOUND_FLIGHT_TICKS = 160;

    private boolean dealtDamage;
    private boolean broken;
    private int originalSlot = -1;
    @Nullable
    private UUID throwerUuid;
    public int clientReturnTickCount;

    public ThrownSwordEntity(EntityType<? extends ThrownSwordEntity> entityType, Level level) {
        super(entityType, level);
    }

    public ThrownSwordEntity(Level level, LivingEntity shooter, ItemStack swordStack, int bladeLevel, int originalSlot) {
        super(ModEntities.THROWN_SWORD.get(), shooter, level, swordStack, null);
        this.throwerUuid = shooter.getUUID();
        this.originalSlot = originalSlot;
        this.entityData.set(DATA_SWORD_STACK, swordStack.copy());
        this.entityData.set(DATA_BLADE_LEVEL, (byte) Mth.clamp(bladeLevel, 1, 127));
        this.entityData.set(DATA_RETURNING, false);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(DATA_SWORD_STACK, new ItemStack(Items.IRON_SWORD));
        builder.define(DATA_BLADE_LEVEL, (byte) 1);
        builder.define(DATA_RETURNING, false);
    }

    @Override
    public void setOwner(@Nullable Entity entity) {
        super.setOwner(entity);
        if (entity != null) {
            this.throwerUuid = entity.getUUID();
        }
    }

    public ItemStack getSwordStack() {
        return this.entityData.get(DATA_SWORD_STACK);
    }

    public int getBladeLevel() {
        return Math.max(1, this.entityData.get(DATA_BLADE_LEVEL));
    }

    public boolean isReturning() {
        return this.entityData.get(DATA_RETURNING);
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

        // 防掉虚空、撞击落地或长时间未命中自动进入返还状态
        if (!this.isReturning()) {
            if (this.inGround
                    || this.inGroundTime > 0
                    || this.dealtDamage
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

    /**
     * 服务端返还状态机：
     * - 发射者在同维度且存活：高速无碰撞飞向发射者，到达后优先归还原槽位/背包/脚下无延迟掉落。
     * - 发射者切换维度且存活：直接安全归还至其新维度背包或脚下掉落，避免跨维吞剑。
     * - 发射者死亡或旁观者：在安全位置掉落为无拾取延迟的 ItemEntity。
     * - 发射者离线：若为真实物品则原地悬停保留，待玩家重连后自动飞回；创造副本直接销毁。
     *
     * @return true 表示本 Tick 已结束处理（实体已销毁或处于离线悬停保护），无需再调用 super.tick()
     */
    private boolean handleServerReturnTick() {
        Entity owner = this.getOwner();
        if (owner != null) {
            if (!owner.isAlive() || (owner instanceof Player player && player.isSpectator())) {
                dropSwordSafelyAndDiscard();
                return true;
            }
            applyReturnVelocity(owner);
            if (owner instanceof Player player && this.distanceToSqr(owner.getEyePosition()) < 2.25D) {
                deliverSwordToPlayer(player);
                return true;
            }
            return false;
        }

        // 同维度未找到发射者，检查全服在线玩家（区分跨维度与已下线）
        MinecraftServer server = this.level().getServer();
        if (this.throwerUuid != null && server != null) {
            ServerPlayer onlineOwner = server.getPlayerList().getPlayer(this.throwerUuid);
            if (onlineOwner != null) {
                if (onlineOwner.isAlive() && !onlineOwner.isSpectator()) {
                    deliverSwordToPlayer(onlineOwner);
                } else {
                    dropSwordSafelyAndDiscard();
                }
                return true;
            }

            // 发射者已离线：创造副本直接清理，生存真实物品安全悬停保留防止静默销毁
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

        // 无发射者 UUID（例如指令生成），安全掉落后销毁
        dropSwordSafelyAndDiscard();
        return true;
    }

    private void handleClientReturnTick() {
        Entity owner = this.getOwner();
        if (owner != null && owner.isAlive()) {
            applyReturnVelocity(owner);
            if (this.clientReturnTickCount == 0) {
                this.playSound(SoundEvents.TRIDENT_RETURN, 2.0F, 1.15F);
            }
            this.clientReturnTickCount++;
        }
    }

    private void applyReturnVelocity(Entity owner) {
        int bladeLevel = this.getBladeLevel();
        double returnAccel = LiziEnchantmentsConfig.BLADE_THROW_RETURN_SPEED_BASE.get()
                + Math.max(0, bladeLevel - 1) * LiziEnchantmentsConfig.BLADE_THROW_RETURN_SPEED_PER_LEVEL.get();
        Vec3 toOwner = owner.getEyePosition().subtract(this.position());
        double dist = toOwner.length();
        if (dist > 1.0E-4D) {
            this.setPosRaw(this.getX(), this.getY() + toOwner.y * 0.015D * bladeLevel, this.getZ());
            if (this.level().isClientSide()) {
                this.yOld = this.getY();
            }
            Vec3 newVel = this.getDeltaMovement().scale(0.92D).add(toOwner.scale(returnAccel / dist));
            // 防止极远距离返还速度失控，保持高速但可控
            double maxReturnSpeed = 2.5D + bladeLevel * 0.45D;
            if (newVel.lengthSqr() > maxReturnSpeed * maxReturnSpeed) {
                newVel = newVel.normalize().scale(maxReturnSpeed);
            }
            this.setDeltaMovement(newVel);
        }
    }

    /**
     * 防止掉出世界下界被原版 Entity#onBelowWorld 直接销毁。
     */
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
        return (this.dealtDamage || this.isReturning()) ? null : super.findHitEntity(startVec, endVec);
    }

    @Override
    protected void onHitEntity(EntityHitResult result) {
        if (this.dealtDamage || this.isReturning() || this.broken) {
            return;
        }

        Entity target = result.getEntity();
        Entity owner = this.getOwner();
        ItemStack swordStack = this.getPickupItemStackOrigin();
        DamageSource damageSource = this.damageSources().trident(this, owner != null ? owner : this);

        float damage = computeBaseSwordDamage(swordStack);
        if (this.level() instanceof ServerLevel serverLevel) {
            damage = EnchantmentHelper.modifyDamage(serverLevel, swordStack, target, damageSource, damage);
        }
        damage *= (float) LiziEnchantmentsConfig.BLADE_THROW_DAMAGE_MULTIPLIER.get().doubleValue();

        this.dealtDamage = true;

        if (target.hurt(damageSource, damage)) {
            if (target.getType() != EntityType.ENDERMAN) {
                if (this.level() instanceof ServerLevel serverLevel) {
                    EnchantmentHelper.doPostAttackEffectsWithItemSource(serverLevel, target, damageSource, swordStack);
                }
                if (target instanceof LivingEntity livingTarget) {
                    this.doKnockback(livingTarget, damageSource);
                    this.doPostHurtEffects(livingTarget);
                }
            }

            // 命中实体后消耗 1 点耐久（自动兼容耐久附魔与创造模式免疫），耐久归零则触发碎裂音效并销毁
            if (this.level() instanceof ServerLevel serverLevel && this.pickup == Pickup.ALLOWED && !swordStack.isEmpty()) {
                boolean[] didBreak = {false};
                LivingEntity holder = owner instanceof LivingEntity livingOwner ? livingOwner : null;
                swordStack.hurtAndBreak(1, serverLevel, holder, brokenItem -> didBreak[0] = true);
                if (didBreak[0] || swordStack.isEmpty()) {
                    this.broken = true;
                    this.level().playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, 1.0F, 1.0F);
                    this.discard();
                    return;
                }
                this.entityData.set(DATA_SWORD_STACK, swordStack.copy());
            }
        }

        this.setDeltaMovement(this.getDeltaMovement().multiply(-0.08D, -0.1D, -0.08D));
        this.playSound(SoundEvents.TRIDENT_HIT, 1.0F, 1.05F);
        this.startReturning();
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        this.startReturning();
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

    /**
     * 依据剑物品主手属性修饰符计算真实基础攻击伤害（同时兼容原版剑与各类模组剑）。
     */
    private static float computeBaseSwordDamage(ItemStack swordStack) {
        double addBase = 1.0D; // 玩家空手基础攻击力为 1.0
        double addMultipliedBase = 0.0D;
        double multiplyTotal = 1.0D;

        if (!swordStack.isEmpty()) {
            double[] accum = new double[]{addBase, addMultipliedBase, multiplyTotal};
            swordStack.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
                if (attribute.equals(Attributes.ATTACK_DAMAGE)) {
                    AttributeModifier.Operation op = modifier.operation();
                    if (op == AttributeModifier.Operation.ADD_VALUE) {
                        accum[0] += modifier.amount();
                    } else if (op == AttributeModifier.Operation.ADD_MULTIPLIED_BASE) {
                        accum[1] += modifier.amount();
                    } else if (op == AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL) {
                        accum[2] *= (1.0D + modifier.amount());
                    }
                }
            });
            addBase = accum[0];
            addMultipliedBase = accum[1];
            multiplyTotal = accum[2];
        }

        double result = (addBase + addBase * addMultipliedBase) * multiplyTotal;
        return (float) Math.max(1.0D, result);
    }

    private void deliverSwordToPlayer(Player player) {
        if (this.broken) {
            this.discard();
            return;
        }
        if (this.pickup == Pickup.CREATIVE_ONLY) {
            this.discard();
            return;
        }
        if (this.pickup != Pickup.ALLOWED) {
            this.discard();
            return;
        }

        ItemStack swordCopy = this.getPickupItem();
        if (!swordCopy.isEmpty()) {
            boolean placed = false;
            if (this.originalSlot >= 0 && this.originalSlot < 36 && player.getInventory().getItem(this.originalSlot).isEmpty()) {
                player.getInventory().setItem(this.originalSlot, swordCopy);
                placed = true;
            } else if (player.getInventory().add(swordCopy)) {
                placed = true;
            }

            if (!placed) {
                // 背包已满：在玩家脚下生成无拾取延迟的物品实体
                ItemEntity dropped = new ItemEntity(player.level(), player.getX(), player.getY(), player.getZ(), swordCopy);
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

    private void dropSwordSafelyAndDiscard() {
        if (!this.level().isClientSide() && !this.broken && this.pickup == Pickup.ALLOWED) {
            ItemStack swordCopy = this.getPickupItem();
            if (!swordCopy.isEmpty()) {
                double safeY = Math.max(this.getY(), this.level().getMinBuildHeight() + 1.0D);
                ItemEntity dropped = new ItemEntity(this.level(), this.getX(), safeY, this.getZ(), swordCopy);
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
            deliverSwordToPlayer(player);
        }
    }

    @Override
    protected boolean tryPickup(Player player) {
        if (this.ownedBy(player)) {
            deliverSwordToPlayer(player);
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
        return new ItemStack(Items.IRON_SWORD);
    }

    @Override
    protected SoundEvent getDefaultHitGroundSoundEvent() {
        return SoundEvents.TRIDENT_HIT_GROUND;
    }

    @Override
    protected void tickDespawn() {
        // 真实物品（ALLOWED）绝不自然消失，防止丢剑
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
        compound.putBoolean("Broken", this.broken);
        compound.putBoolean("Returning", this.isReturning());
        compound.putByte("BladeLevel", this.entityData.get(DATA_BLADE_LEVEL));
        compound.putInt("OriginalSlot", this.originalSlot);
        if (this.throwerUuid != null) {
            compound.putUUID("ThrowerUuid", this.throwerUuid);
        }
    }

    @Override
    public void readAdditionalSaveData(CompoundTag compound) {
        super.readAdditionalSaveData(compound);
        this.dealtDamage = compound.getBoolean("DealtDamage");
        this.broken = compound.getBoolean("Broken");
        this.entityData.set(DATA_RETURNING, compound.getBoolean("Returning"));
        this.entityData.set(DATA_BLADE_LEVEL, (byte) Math.max(1, compound.getByte("BladeLevel")));
        this.originalSlot = compound.contains("OriginalSlot") ? compound.getInt("OriginalSlot") : -1;
        if (compound.hasUUID("ThrowerUuid")) {
            this.throwerUuid = compound.getUUID("ThrowerUuid");
        }
        ItemStack origin = this.getPickupItemStackOrigin();
        if (!origin.isEmpty()) {
            this.entityData.set(DATA_SWORD_STACK, origin.copy());
        }
    }
}
