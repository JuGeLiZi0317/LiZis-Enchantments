package com.lizi.enchantments.attachment;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * 附加到 AbstractArrow 上的飞行数据附件，供「失重箭」、「寻踪箭」、「破隙」、「移形换影」、「离间计」、「跳弹」与「奇点漩涡」复用。
 * 支持 Codec 持久化，防止区块卸载重载后丢失附魔状态。
 */
public final class ArrowFlightData {
    public static final Codec<ArrowFlightData> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.BOOL.optionalFieldOf("weightless", false).forGetter(ArrowFlightData::isWeightless),
            Codec.INT.optionalFieldOf("flight_ticks", 0).forGetter(ArrowFlightData::getFlightTicks),
            Codec.BOOL.optionalFieldOf("gravity_restored", false).forGetter(ArrowFlightData::isGravityRestored),
            Codec.BOOL.optionalFieldOf("landed", false).forGetter(ArrowFlightData::isLanded),
            Codec.INT.optionalFieldOf("homing_level", 0).forGetter(ArrowFlightData::getHomingLevel),
            Codec.INT.optionalFieldOf("rapid_breach_level", 0).forGetter(ArrowFlightData::getRapidBreachLevel),
            Codec.INT.optionalFieldOf("transposition_level", 0).forGetter(ArrowFlightData::getTranspositionLevel),
            Codec.INT.optionalFieldOf("discord_level", 0).forGetter(ArrowFlightData::getDiscordLevel),
            Codec.INT.optionalFieldOf("remaining_bounces", 0).forGetter(ArrowFlightData::getRemainingBounces),
            Codec.INT.optionalFieldOf("bounces_done", 0).forGetter(ArrowFlightData::getBouncesDone),
            Codec.INT.optionalFieldOf("gravity_well_level", 0).forGetter(ArrowFlightData::getGravityWellLevel),
            Codec.BOOL.optionalFieldOf("gravity_well_spawned", false).forGetter(ArrowFlightData::isGravityWellSpawned),
            Codec.INT.optionalFieldOf("boogie_level", 0).forGetter(ArrowFlightData::getBoogieLevel)
    ).apply(instance, ArrowFlightData::new));

    private boolean weightless;
    private int flightTicks;
    private boolean gravityRestored;
    private boolean landed;
    private int homingLevel;
    private int rapidBreachLevel;
    private int transpositionLevel;
    private int discordLevel;
    private int remainingBounces;
    private int bouncesDone;
    private int gravityWellLevel;
    private boolean gravityWellSpawned;
    private int boogieLevel;

    public ArrowFlightData() {
        this(false, 0, false, false, 0, 0, 0, 0, 0, 0, 0, false, 0);
    }

    public ArrowFlightData(
            boolean weightless,
            int flightTicks,
            boolean gravityRestored,
            boolean landed,
            int homingLevel,
            int rapidBreachLevel,
            int transpositionLevel,
            int discordLevel,
            int remainingBounces,
            int bouncesDone,
            int gravityWellLevel,
            boolean gravityWellSpawned,
            int boogieLevel
    ) {
        this.weightless = weightless;
        this.flightTicks = flightTicks;
        this.gravityRestored = gravityRestored;
        this.landed = landed;
        this.homingLevel = homingLevel;
        this.rapidBreachLevel = rapidBreachLevel;
        this.transpositionLevel = transpositionLevel;
        this.discordLevel = discordLevel;
        this.remainingBounces = remainingBounces;
        this.bouncesDone = bouncesDone;
        this.gravityWellLevel = gravityWellLevel;
        this.gravityWellSpawned = gravityWellSpawned;
        this.boogieLevel = boogieLevel;
    }

    public boolean isWeightless() {
        return this.weightless;
    }

    public void setWeightless(boolean weightless) {
        this.weightless = weightless;
    }

    public int getFlightTicks() {
        return this.flightTicks;
    }

    public int incrementFlightTicks() {
        return ++this.flightTicks;
    }

    public boolean isGravityRestored() {
        return this.gravityRestored;
    }

    public void setGravityRestored(boolean gravityRestored) {
        this.gravityRestored = gravityRestored;
    }

    public boolean isLanded() {
        return this.landed;
    }

    public void setLanded(boolean landed) {
        this.landed = landed;
    }

    public int getHomingLevel() {
        return this.homingLevel;
    }

    public void setHomingLevel(int homingLevel) {
        this.homingLevel = homingLevel;
    }

    public int getRapidBreachLevel() {
        return this.rapidBreachLevel;
    }

    public void setRapidBreachLevel(int rapidBreachLevel) {
        this.rapidBreachLevel = rapidBreachLevel;
    }

    public int getTranspositionLevel() {
        return this.transpositionLevel;
    }

    public void setTranspositionLevel(int transpositionLevel) {
        this.transpositionLevel = transpositionLevel;
    }

    public int getDiscordLevel() {
        return this.discordLevel;
    }

    public void setDiscordLevel(int discordLevel) {
        this.discordLevel = discordLevel;
    }

    public int getRemainingBounces() {
        return this.remainingBounces;
    }

    public int getBouncesDone() {
        return this.bouncesDone;
    }

    public void consumeBounce() {
        if (this.remainingBounces > 0) {
            this.remainingBounces--;
        }
        this.bouncesDone++;
    }

    public int getGravityWellLevel() {
        return this.gravityWellLevel;
    }

    public boolean isGravityWellSpawned() {
        return this.gravityWellSpawned;
    }

    public void setGravityWellSpawned(boolean spawned) {
        this.gravityWellSpawned = spawned;
    }

    public int getBoogieLevel() {
        return this.boogieLevel;
    }

    public boolean hasAnyEffect() {
        return this.weightless || this.homingLevel > 0;
    }
}
