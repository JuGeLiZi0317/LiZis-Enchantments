package com.lizi.enchantments.attachment;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.UUIDUtil;

/**
 * 附加到被「万象投射 (payload_shot)」发射出的生物上的飞行与碰撞数据附件。
 */
public final class LaunchedMobAttachment {
    public static final Codec<LaunchedMobAttachment> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.optionalFieldOf("shooter_uuid").forGetter(a -> Optional.ofNullable(a.shooterUuid)),
            Codec.INT.optionalFieldOf("flight_ticks", 0).forGetter(LaunchedMobAttachment::getFlightTicks),
            Codec.BOOL.optionalFieldOf("has_impacted", false).forGetter(LaunchedMobAttachment::hasImpacted),
            Codec.INT.optionalFieldOf("no_gravity_ticks", 0).forGetter(LaunchedMobAttachment::getNoGravityTicks),
            Codec.FLOAT.optionalFieldOf("damage_multiplier", 1.0F).forGetter(LaunchedMobAttachment::getDamageMultiplier),
            Codec.BOOL.optionalFieldOf("ignite_creeper", true).forGetter(LaunchedMobAttachment::shouldIgniteCreeper),
            Codec.INT.optionalFieldOf("homing_level", 0).forGetter(LaunchedMobAttachment::getHomingLevel)
    ).apply(instance, (uuidOpt, ticks, impacted, noGrav, dmgMult, ignite, homing) ->
            new LaunchedMobAttachment(uuidOpt.orElse(null), ticks, impacted, noGrav, dmgMult, ignite, homing)));

    @Nullable
    private final UUID shooterUuid;
    private int flightTicks;
    private boolean hasImpacted;
    private int noGravityTicks;
    private final float damageMultiplier;
    private final boolean igniteCreeper;
    private final int homingLevel;

    public LaunchedMobAttachment() {
        this(null, 0, false, 0, 1.0F, true, 0);
    }

    public LaunchedMobAttachment(
            @Nullable UUID shooterUuid,
            int flightTicks,
            boolean hasImpacted,
            int noGravityTicks,
            float damageMultiplier,
            boolean igniteCreeper,
            int homingLevel
    ) {
        this.shooterUuid = shooterUuid;
        this.flightTicks = flightTicks;
        this.hasImpacted = hasImpacted;
        this.noGravityTicks = noGravityTicks;
        this.damageMultiplier = damageMultiplier;
        this.igniteCreeper = igniteCreeper;
        this.homingLevel = homingLevel;
    }

    @Nullable
    public UUID getShooterUuid() {
        return this.shooterUuid;
    }

    public int getFlightTicks() {
        return this.flightTicks;
    }

    public int incrementFlightTicks() {
        return ++this.flightTicks;
    }

    public boolean hasImpacted() {
        return this.hasImpacted;
    }

    public void setHasImpacted(boolean hasImpacted) {
        this.hasImpacted = hasImpacted;
    }

    public int getNoGravityTicks() {
        return this.noGravityTicks;
    }

    public int decrementNoGravityTicks() {
        if (this.noGravityTicks > 0) {
            this.noGravityTicks--;
        }
        return this.noGravityTicks;
    }

    public float getDamageMultiplier() {
        return this.damageMultiplier;
    }

    public boolean shouldIgniteCreeper() {
        return this.igniteCreeper;
    }

    public int getHomingLevel() {
        return this.homingLevel;
    }
}
