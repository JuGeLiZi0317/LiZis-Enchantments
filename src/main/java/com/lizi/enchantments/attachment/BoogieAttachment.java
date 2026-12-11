package com.lizi.enchantments.attachment;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * 附加到受「强制蹦迪 (boogie)」影响目标上的状态附件，记录剩余蹦迪刻数与节拍计数器。
 */
public final class BoogieAttachment {
    public static final Codec<BoogieAttachment> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.optionalFieldOf("remaining_ticks", 0).forGetter(BoogieAttachment::getRemainingTicks),
            Codec.INT.optionalFieldOf("elapsed_ticks", 0).forGetter(BoogieAttachment::getElapsedTicks)
    ).apply(instance, BoogieAttachment::new));

    private int remainingTicks;
    private int elapsedTicks;

    public BoogieAttachment() {
        this(0, 0);
    }

    public BoogieAttachment(int remainingTicks, int elapsedTicks) {
        this.remainingTicks = Math.max(0, remainingTicks);
        this.elapsedTicks = Math.max(0, elapsedTicks);
    }

    public int getRemainingTicks() {
        return this.remainingTicks;
    }

    public int getElapsedTicks() {
        return this.elapsedTicks;
    }

    public int tickAndDecrement() {
        this.elapsedTicks++;
        return --this.remainingTicks;
    }

    public boolean isActive() {
        return this.remainingTicks > 0;
    }
}
