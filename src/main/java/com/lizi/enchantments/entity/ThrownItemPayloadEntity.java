package com.lizi.enchantments.entity;

import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.payload.PayloadBehaviorRegistry;
import com.lizi.enchantments.payload.PayloadItemBehavior;
import com.lizi.enchantments.registry.ModEntities;
import com.lizi.enchantments.util.HomingHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.EventHooks;

/**
 * 通用物品投射实体（lizi_enchantments:thrown_item_payload）。
 * 物理驱动与网络同步由本实体统一负责，具体命中与飞行特化逻辑完全委托给 {@link PayloadBehaviorRegistry} 策略注册表。
 */
public class ThrownItemPayloadEntity extends Projectile {
    private static final EntityDataAccessor<ItemStack> DATA_ITEM_STACK =
            SynchedEntityData.defineId(ThrownItemPayloadEntity.class, EntityDataSerializers.ITEM_STACK);
    private static final EntityDataAccessor<Boolean> DATA_PRIMARY =
            SynchedEntityData.defineId(ThrownItemPayloadEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Integer> DATA_REMAINING_BOUNCES =
            SynchedEntityData.defineId(ThrownItemPayloadEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Integer> DATA_HOMING_LEVEL =
            SynchedEntityData.defineId(ThrownItemPayloadEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Boolean> DATA_WEIGHTLESS =
            SynchedEntityData.defineId(ThrownItemPayloadEntity.class, EntityDataSerializers.BOOLEAN);

    private static final int MAX_FLIGHT_TICKS = 400;
    private static final double DEFAULT_GRAVITY = 0.05D;

    private boolean creativeCopy = false;
    private float damageMultiplier = 1.0F;
    private float maxDamageMultiplier = 1.0F;
    private float chargeFactor = 1.0F;
    private double launchY = 0.0D;
    private int flightTicks = 0;
    private int maxNoGravityTicks = 120;
    private boolean gravityRestored = false;
    private boolean bouncedThisTick = false;

    public ThrownItemPayloadEntity(EntityType<? extends ThrownItemPayloadEntity> entityType, Level level) {
        super(entityType, level);
    }

    public ThrownItemPayloadEntity(
            Level level,
            LivingEntity shooter,
            ItemStack itemStack,
            boolean primary,
            boolean creativeCopy,
            boolean weightless,
            float damageMultiplier,
            float chargeFactor,
            int homingLevel
    ) {
        this(ModEntities.THROWN_ITEM_PAYLOAD.get(), level);
        this.setOwner(shooter);
        ItemStack copy = itemStack.isEmpty() ? ItemStack.EMPTY : itemStack.copyWithCount(1);
        this.setItemStack(copy);
        this.setPrimary(primary);
        this.creativeCopy = creativeCopy;
        this.damageMultiplier = damageMultiplier;
        this.chargeFactor = Mth.clamp(chargeFactor, 0.35F, 1.35F);
        this.setHomingLevel(Math.max(0, homingLevel));
        this.entityData.set(DATA_WEIGHTLESS, weightless);

        PayloadItemBehavior behavior = PayloadBehaviorRegistry.resolve(copy);
        int initBounces = behavior.initialBounces(copy);
        if (initBounces > 0) {
            this.setRemainingBounces(initBounces);
        }
        if (weightless) {
            this.setNoGravity(true);
            this.maxNoGravityTicks = LiziEnchantmentsConfig.WEIGHTLESS_MAX_NO_GRAVITY_TICKS.get();
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_ITEM_STACK, ItemStack.EMPTY);
        builder.define(DATA_PRIMARY, true);
        builder.define(DATA_REMAINING_BOUNCES, 0);
        builder.define(DATA_HOMING_LEVEL, 0);
        builder.define(DATA_WEIGHTLESS, false);
    }

    public ItemStack getItemStack() {
        return this.entityData.get(DATA_ITEM_STACK);
    }

    public void setItemStack(ItemStack stack) {
        this.entityData.set(DATA_ITEM_STACK, stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1));
    }

    public boolean isPrimary() {
        return this.entityData.get(DATA_PRIMARY);
    }

    public void setPrimary(boolean primary) {
        this.entityData.set(DATA_PRIMARY, primary);
    }

    public boolean isCreativeCopy() {
        return this.creativeCopy;
    }

    public double getLaunchY() {
        return this.launchY;
    }

    public void setLaunchY(double launchY) {
        this.launchY = launchY;
    }

    public int getRemainingBounces() {
        return this.entityData.get(DATA_REMAINING_BOUNCES);
    }

    public void setRemainingBounces(int bounces) {
        this.entityData.set(DATA_REMAINING_BOUNCES, Math.max(0, bounces));
    }

    public void markBouncedThisTick() {
        this.bouncedThisTick = true;
        this.updateRotation();
    }

    public int getHomingLevel() {
        return this.entityData.get(DATA_HOMING_LEVEL);
    }

    public void setHomingLevel(int level) {
        this.entityData.set(DATA_HOMING_LEVEL, Math.max(0, level));
    }

    public boolean isWeightlessFlight() {
        return this.entityData.get(DATA_WEIGHTLESS);
    }

    public void setMaxDamageMultiplier(float multiplier) {
        this.maxDamageMultiplier = Math.max(0.1F, multiplier);
    }

    public float scaleAndClampDamage(float baseDamage) {
        float configScale = (float) LiziEnchantmentsConfig.PAYLOAD_SHOT_ITEM_DAMAGE_SCALE.get().doubleValue();
        float maxDamage = (float) LiziEnchantmentsConfig.PAYLOAD_SHOT_MAX_ITEM_IMPACT_DAMAGE.get().doubleValue()
                * this.maxDamageMultiplier;
        float scaled = baseDamage * this.chargeFactor * this.damageMultiplier * configScale;
        return Mth.clamp(scaled, 0.0F, maxDamage);
    }

    // ==================== 共用物品分类判定辅助（渲染器与策略共享） ====================

    public static boolean isGearWeaponOrTool(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        if (stack.isDamageableItem()) {
            return true;
        }
        boolean[] hasAttackModifier = {false};
        stack.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
            if (attribute.equals(Attributes.ATTACK_DAMAGE) && Math.abs(modifier.amount()) > 1.0E-5D) {
                hasAttackModifier[0] = true;
            }
        });
        return hasAttackModifier[0];
    }

    public static boolean isIngotOrGem(ItemStack stack) {
        return stack.is(Tags.Items.INGOTS) || stack.is(Tags.Items.GEMS);
    }

    public static boolean isNugget(ItemStack stack) {
        return stack.is(Tags.Items.NUGGETS);
    }

    // ==================== 飞行驱动与策略分发 ====================

    @Override
    public void tick() {
        super.tick();
        if (this.flightTicks == 0 && this.launchY == 0.0D) {
            this.launchY = this.getY();
        }
        this.flightTicks++;
        this.bouncedThisTick = false;

        HitResult hitResult = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
        if (hitResult.getType() != HitResult.Type.MISS && !EventHooks.onProjectileImpact(this, hitResult)) {
            this.hitTargetOrDeflectSelf(hitResult);
        }
        if (this.isRemoved() || this.bouncedThisTick) {
            return;
        }

        ItemStack stack = this.getItemStack();
        PayloadItemBehavior behavior = PayloadBehaviorRegistry.resolve(stack);

        if (!this.level().isClientSide()) {
            // 失重超时恢复重力
            if (this.isWeightlessFlight() && !this.gravityRestored && this.flightTicks >= this.maxNoGravityTicks) {
                this.setNoGravity(false);
                this.gravityRestored = true;
            }

            // 寻踪转向
            int homing = this.getHomingLevel();
            if (homing > 0
                    && LiziEnchantmentsConfig.HOMING.isEnabled()
                    && LiziEnchantmentsConfig.PAYLOAD_SHOT_ALLOW_HOMING_PAYLOAD.get()) {
                HomingHelper.applyHomingSteering(this, this.getOwner(), null, homing, false);
            }

            // 策略专属飞行尾迹
            behavior.onFlightTick(this, (ServerLevel) this.level(), stack);
        }

        Vec3 vel = this.getDeltaMovement();
        this.setPos(this.getX() + vel.x, this.getY() + vel.y, this.getZ() + vel.z);
        this.updateRotation();

        double drag = this.isInWater() ? 0.85D : 0.99D;
        double customGravity = behavior.gravityOverride(stack);
        double gravity = customGravity >= 0.0D ? customGravity : DEFAULT_GRAVITY;
        double nextY = this.isNoGravity() ? vel.y * drag : vel.y * drag - gravity;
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
        ItemStack stack = this.getItemStack();
        PayloadBehaviorRegistry.resolve(stack).onHitEntity(this, (ServerLevel) this.level(), result, stack);
    }

    @Override
    protected void onHitBlock(BlockHitResult result) {
        super.onHitBlock(result);
        if (this.level().isClientSide()) {
            return;
        }
        ItemStack stack = this.getItemStack();
        PayloadBehaviorRegistry.resolve(stack).onHitBlock(this, (ServerLevel) this.level(), result, stack);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag compound) {
        super.addAdditionalSaveData(compound);
        ItemStack stack = this.getItemStack();
        if (!stack.isEmpty()) {
            compound.put("Item", stack.save(this.registryAccess()));
        }
        compound.putBoolean("Primary", this.isPrimary());
        compound.putBoolean("CreativeCopy", this.creativeCopy);
        compound.putInt("RemainingBounces", this.getRemainingBounces());
        compound.putInt("HomingLevel", this.getHomingLevel());
        compound.putBoolean("Weightless", this.isWeightlessFlight());
        compound.putFloat("DamageMultiplier", this.damageMultiplier);
        compound.putFloat("MaxDamageMultiplier", this.maxDamageMultiplier);
        compound.putFloat("ChargeFactor", this.chargeFactor);
        compound.putDouble("LaunchY", this.launchY);
        compound.putInt("FlightTicks", this.flightTicks);
        compound.putInt("MaxNoGravityTicks", this.maxNoGravityTicks);
        compound.putBoolean("GravityRestored", this.gravityRestored);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag compound) {
        super.readAdditionalSaveData(compound);
        if (compound.contains("Item")) {
            this.setItemStack(ItemStack.parse(this.registryAccess(), compound.getCompound("Item")).orElse(ItemStack.EMPTY));
        }
        this.setPrimary(!compound.contains("Primary") || compound.getBoolean("Primary"));
        this.creativeCopy = compound.getBoolean("CreativeCopy");
        this.setRemainingBounces(compound.getInt("RemainingBounces"));
        this.setHomingLevel(compound.getInt("HomingLevel"));
        boolean weightless = compound.getBoolean("Weightless");
        this.entityData.set(DATA_WEIGHTLESS, weightless);
        this.damageMultiplier = compound.contains("DamageMultiplier") ? compound.getFloat("DamageMultiplier") : 1.0F;
        this.maxDamageMultiplier = compound.contains("MaxDamageMultiplier") ? compound.getFloat("MaxDamageMultiplier") : 1.0F;
        this.chargeFactor = compound.contains("ChargeFactor") ? compound.getFloat("ChargeFactor") : 1.0F;
        this.launchY = compound.contains("LaunchY") ? compound.getDouble("LaunchY") : this.getY();
        this.flightTicks = compound.getInt("FlightTicks");
        this.maxNoGravityTicks = compound.contains("MaxNoGravityTicks") ? compound.getInt("MaxNoGravityTicks") : 120;
        this.gravityRestored = compound.getBoolean("GravityRestored");
        if (weightless && !this.gravityRestored) {
            this.setNoGravity(true);
        }
    }
}
