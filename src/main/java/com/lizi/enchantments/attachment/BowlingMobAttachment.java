package com.lizi.enchantments.attachment;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.world.phys.Vec3;

/**
 * 附加到被「怪物保龄球 (home_run)」击飞生物上的运行时飞行/撞击状态附件。
 * 属于瞬时物理状态（最长 30 Tick），不需要跨重进存档持久化。
 */
public final class BowlingMobAttachment {
    @Nullable
    private UUID attackerUuid;
    private int remainingTicks;
    private int level;
    private int chainDepth;
    private final Set<UUID> hitEntities;
    private Vec3 lastHorizontalVel;

    public BowlingMobAttachment() {
        this(null, 0, 1, 0, Vec3.ZERO);
    }

    public BowlingMobAttachment(
            @Nullable UUID attackerUuid,
            int remainingTicks,
            int level,
            int chainDepth,
            Vec3 initialHorizontalVel
    ) {
        this.attackerUuid = attackerUuid;
        this.remainingTicks = Math.max(0, remainingTicks);
        this.level = Math.max(1, level);
        this.chainDepth = Math.max(0, chainDepth);
        this.hitEntities = new HashSet<>();
        this.lastHorizontalVel = new Vec3(initialHorizontalVel.x, 0.0D, initialHorizontalVel.z);
    }

    @Nullable
    public UUID getAttackerUuid() {
        return this.attackerUuid;
    }

    public int getRemainingTicks() {
        return this.remainingTicks;
    }

    public int decrementRemainingTicks() {
        return --this.remainingTicks;
    }

    public int getLevel() {
        return this.level;
    }

    public int getChainDepth() {
        return this.chainDepth;
    }

    public Set<UUID> getHitEntities() {
        return this.hitEntities;
    }

    public Vec3 getLastHorizontalVel() {
        return this.lastHorizontalVel;
    }

    public void setLastHorizontalVel(Vec3 vel) {
        this.lastHorizontalVel = new Vec3(vel.x, 0.0D, vel.z);
    }
}
