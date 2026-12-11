package com.lizi.enchantments.attachment;

import net.minecraft.world.phys.Vec3;

/**
 * 附加到受「木头人 (medusa_gaze)」凝视石化 Mob 上的短周期自动过期附件。
 * 刻意不持久化且绝不调用 setNoAi(true)，即便异常停服/崩服也不会留下永久僵死怪物。
 */
public final class PetrifiedAttachment {
    private int remainingTicks;
    private Vec3 lockedPos;
    private float lockedYRot;
    private float lockedYHeadRot;
    private float lockedYBodyRot;
    private float lockedXRot;

    public PetrifiedAttachment() {
        this(0, Vec3.ZERO, 0.0F, 0.0F, 0.0F, 0.0F);
    }

    public PetrifiedAttachment(
            int remainingTicks,
            Vec3 lockedPos,
            float lockedYRot,
            float lockedYHeadRot,
            float lockedYBodyRot,
            float lockedXRot
    ) {
        this.remainingTicks = Math.max(0, remainingTicks);
        this.lockedPos = lockedPos;
        this.lockedYRot = lockedYRot;
        this.lockedYHeadRot = lockedYHeadRot;
        this.lockedYBodyRot = lockedYBodyRot;
        this.lockedXRot = lockedXRot;
    }

    public void refresh(int ticks) {
        this.remainingTicks = Math.max(this.remainingTicks, ticks);
    }

    public int decrementRemainingTicks() {
        return --this.remainingTicks;
    }

    public boolean isActive() {
        return this.remainingTicks > 0;
    }

    public Vec3 getLockedPos() {
        return this.lockedPos;
    }

    public float getLockedYRot() {
        return this.lockedYRot;
    }

    public float getLockedYHeadRot() {
        return this.lockedYHeadRot;
    }

    public float getLockedYBodyRot() {
        return this.lockedYBodyRot;
    }

    public float getLockedXRot() {
        return this.lockedXRot;
    }
}
