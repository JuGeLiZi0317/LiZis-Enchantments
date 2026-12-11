package com.lizi.enchantments.attachment;

import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

/**
 * 附加到「立体机动钓竿 (grappling)」鱼钩上的锚定状态附件。
 * 记录附魔等级、是否已锚定实心方块、被锚定方块坐标及精准撞击锚点位置。
 */
public final class GrappleHookAttachment {
    private int level;
    private boolean stuck;
    @Nullable
    private BlockPos stuckPos;
    private Vec3 stuckHitPos;

    public GrappleHookAttachment() {
        this(0, false, null, Vec3.ZERO);
    }

    public GrappleHookAttachment(int level, boolean stuck, @Nullable BlockPos stuckPos, Vec3 stuckHitPos) {
        this.level = Math.max(0, level);
        this.stuck = stuck;
        this.stuckPos = stuckPos;
        this.stuckHitPos = stuckHitPos;
    }

    public int getLevel() {
        return this.level;
    }

    public boolean isStuck() {
        return this.stuck;
    }

    @Nullable
    public BlockPos getStuckPos() {
        return this.stuckPos;
    }

    public Vec3 getStuckHitPos() {
        return this.stuckHitPos;
    }

    public void anchorAt(BlockPos blockPos, Vec3 hitPos) {
        this.stuck = true;
        this.stuckPos = blockPos.immutable();
        this.stuckHitPos = hitPos;
    }

    public void clearAnchor() {
        this.stuck = false;
        this.stuckPos = null;
    }
}
