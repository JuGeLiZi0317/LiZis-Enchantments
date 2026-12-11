package com.lizi.enchantments.attachment;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * 附加到被「缴械 (disarm)」怪物上的拾取锁定附件。
 * 在剩余刻数内临时禁用 Mob#canPickUpLoot()，到期后自动恢复怪物原有的拾取能力（支持持久化）。
 */
public final class DisarmedAttachment {
    public static final Codec<DisarmedAttachment> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.optionalFieldOf("remaining_ticks", 0).forGetter(DisarmedAttachment::getRemainingTicks),
            Codec.BOOL.optionalFieldOf("original_can_pick_up", false).forGetter(DisarmedAttachment::wasOriginalCanPickUpLoot)
    ).apply(instance, DisarmedAttachment::new));

    private int remainingTicks;
    private boolean originalCanPickUpLoot;

    public DisarmedAttachment() {
        this(0, false);
    }

    public DisarmedAttachment(int remainingTicks, boolean originalCanPickUpLoot) {
        this.remainingTicks = Math.max(0, remainingTicks);
        this.originalCanPickUpLoot = originalCanPickUpLoot;
    }

    public int getRemainingTicks() {
        return this.remainingTicks;
    }

    public int decrementRemainingTicks() {
        return --this.remainingTicks;
    }

    public boolean wasOriginalCanPickUpLoot() {
        return this.originalCanPickUpLoot;
    }
}
