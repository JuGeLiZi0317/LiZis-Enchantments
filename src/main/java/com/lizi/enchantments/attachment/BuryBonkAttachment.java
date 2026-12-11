package com.lizi.enchantments.attachment;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/**
 * 附加到被「打地鼠 (bury_bonk)」拍进土里的 Mob 上的埋地定身附件。
 * 支持 Codec 持久化，确保区块卸载重载后也能正常恢复至原地面高度。
 */
public final class BuryBonkAttachment {
    public static final Codec<BuryBonkAttachment> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Vec3.CODEC.optionalFieldOf("original_pos", Vec3.ZERO).forGetter(BuryBonkAttachment::getOriginalPos),
            Vec3.CODEC.optionalFieldOf("buried_pos", Vec3.ZERO).forGetter(BuryBonkAttachment::getBuriedPos),
            BlockPos.CODEC.optionalFieldOf("ground_pos", BlockPos.ZERO).forGetter(BuryBonkAttachment::getGroundPos),
            Codec.INT.optionalFieldOf("remaining_ticks", 0).forGetter(BuryBonkAttachment::getRemainingTicks)
    ).apply(instance, BuryBonkAttachment::new));

    private Vec3 originalPos;
    private Vec3 buriedPos;
    private BlockPos groundPos;
    private int remainingTicks;

    public BuryBonkAttachment() {
        this(Vec3.ZERO, Vec3.ZERO, BlockPos.ZERO, 0);
    }

    public BuryBonkAttachment(Vec3 originalPos, Vec3 buriedPos, BlockPos groundPos, int remainingTicks) {
        this.originalPos = originalPos;
        this.buriedPos = buriedPos;
        this.groundPos = groundPos.immutable();
        this.remainingTicks = Math.max(0, remainingTicks);
    }

    public Vec3 getOriginalPos() {
        return this.originalPos;
    }

    public Vec3 getBuriedPos() {
        return this.buriedPos;
    }

    public BlockPos getGroundPos() {
        return this.groundPos;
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
}
