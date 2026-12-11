package com.lizi.enchantments.attachment;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.UUIDUtil;

/**
 * 附加到受「离间计 (discord)」影响生物上的仇恨锁定附件。
 * 记录剩余持续刻数、强制攻击目标 UUID 及索敌半径，支持 Codec 持久化。
 */
public final class DiscordAttachment {
    public static final Codec<DiscordAttachment> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.optionalFieldOf("remaining_ticks", 0).forGetter(DiscordAttachment::getRemainingTicks),
            UUIDUtil.CODEC.optionalFieldOf("forced_target_uuid").forGetter(a -> Optional.ofNullable(a.forcedTargetUuid)),
            Codec.DOUBLE.optionalFieldOf("search_radius", 10.0D).forGetter(DiscordAttachment::getSearchRadius)
    ).apply(instance, (ticks, targetOpt, radius) -> new DiscordAttachment(ticks, targetOpt.orElse(null), radius)));

    private int remainingTicks;
    @Nullable
    private UUID forcedTargetUuid;
    private double searchRadius;

    public DiscordAttachment() {
        this(0, null, 10.0D);
    }

    public DiscordAttachment(int remainingTicks, @Nullable UUID forcedTargetUuid, double searchRadius) {
        this.remainingTicks = Math.max(0, remainingTicks);
        this.forcedTargetUuid = forcedTargetUuid;
        this.searchRadius = Math.max(4.0D, searchRadius);
    }

    public int getRemainingTicks() {
        return this.remainingTicks;
    }

    public int decrementRemainingTicks() {
        return --this.remainingTicks;
    }

    public boolean isActive() {
        return this.remainingTicks > 0;
    }

    @Nullable
    public UUID getForcedTargetUuid() {
        return this.forcedTargetUuid;
    }

    public void setForcedTargetUuid(@Nullable UUID forcedTargetUuid) {
        this.forcedTargetUuid = forcedTargetUuid;
    }

    public double getSearchRadius() {
        return this.searchRadius;
    }
}
