package com.lizi.enchantments.attachment;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.UUIDUtil;

/**
 * 通用寻踪投射物附件（目前用于 PrimedTnt 等非 AbstractArrow/非 ThrownBlock 的发射实体）。
 */
public final class HomingProjectileAttachment {
    public static final Codec<HomingProjectileAttachment> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            UUIDUtil.CODEC.optionalFieldOf("shooter_uuid").forGetter(a -> Optional.ofNullable(a.shooterUuid)),
            Codec.INT.optionalFieldOf("homing_level", 0).forGetter(HomingProjectileAttachment::getHomingLevel),
            Codec.INT.optionalFieldOf("weightless_ticks", 0).forGetter(HomingProjectileAttachment::getWeightlessTicks)
    ).apply(instance, (uuidOpt, level, weightlessTicks) ->
            new HomingProjectileAttachment(uuidOpt.orElse(null), level, weightlessTicks)));

    @Nullable
    private final UUID shooterUuid;
    private final int homingLevel;
    private int weightlessTicks;

    public HomingProjectileAttachment() {
        this(null, 0, 0);
    }

    public HomingProjectileAttachment(@Nullable UUID shooterUuid, int homingLevel) {
        this(shooterUuid, homingLevel, 0);
    }

    public HomingProjectileAttachment(@Nullable UUID shooterUuid, int homingLevel, int weightlessTicks) {
        this.shooterUuid = shooterUuid;
        this.homingLevel = Math.max(0, homingLevel);
        this.weightlessTicks = Math.max(0, weightlessTicks);
    }

    @Nullable
    public UUID getShooterUuid() {
        return this.shooterUuid;
    }

    public int getHomingLevel() {
        return this.homingLevel;
    }

    public int getWeightlessTicks() {
        return this.weightlessTicks;
    }

    public int decrementWeightlessTicks() {
        if (this.weightlessTicks > 0) {
            this.weightlessTicks--;
        }
        return this.weightlessTicks;
    }
}
