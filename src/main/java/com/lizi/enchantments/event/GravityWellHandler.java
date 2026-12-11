package com.lizi.enchantments.event;

import com.lizi.enchantments.attachment.ArrowFlightData;
import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.entity.GravityWellEntity;
import com.lizi.enchantments.entity.ThrownPickaxeEntity;
import com.lizi.enchantments.entity.ThrownSwordEntity;
import com.lizi.enchantments.registry.ModAttachments;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/**
 * 「奇点漩涡 (lizi_enchantments:gravity_well)」运行时事件处理器。
 * 在 ProjectileImpactEvent（LOW 优先级，位于跳弹判定之后）监听未被取消的箭矢撞击：
 * 当带奇点附魔的箭矢命中生物或跳弹次数耗尽落地时，在撞击点上方 0.5 格生成 GravityWellEntity。
 */
public final class GravityWellHandler {
    private GravityWellHandler() {
    }

    public static void onServerStopping(ServerStoppingEvent event) {
        GravityWellEntity.clearServerCache();
    }

    public static void onProjectileImpact(ProjectileImpactEvent event) {
        if (!(event.getProjectile() instanceof AbstractArrow arrow)
                || arrow instanceof ThrownSwordEntity
                || arrow instanceof ThrownPickaxeEntity) {
            return;
        }
        if (arrow.level().isClientSide() || !(arrow.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (!LiziEnchantmentsConfig.GRAVITY_WELL.isEnabled() || !arrow.hasData(ModAttachments.ARROW_FLIGHT_DATA)) {
            return;
        }

        HitResult hit = event.getRayTraceResult();
        if (hit.getType() == HitResult.Type.MISS) {
            return;
        }

        ArrowFlightData data = arrow.getData(ModAttachments.ARROW_FLIGHT_DATA);
        int level = data.getGravityWellLevel();
        if (level <= 0 || data.isGravityWellSpawned()) {
            return;
        }

        data.setGravityWellSpawned(true);

        int durationTicks = LiziEnchantmentsConfig.GRAVITY_WELL_DURATION_BASE_TICKS.get()
                + (level - 1) * LiziEnchantmentsConfig.GRAVITY_WELL_DURATION_PER_LEVEL_TICKS.get();
        float radius = (float) (LiziEnchantmentsConfig.GRAVITY_WELL_RADIUS_BASE.get()
                + (level - 1) * LiziEnchantmentsConfig.GRAVITY_WELL_RADIUS_PER_LEVEL.get());

        Vec3 spawnPos = hit.getLocation().add(0.0D, 0.5D, 0.0D);
        Entity owner = arrow.getOwner();
        UUID ownerUuid = owner != null ? owner.getUUID() : null;

        GravityWellEntity well = new GravityWellEntity(serverLevel, spawnPos, ownerUuid, radius, durationTicks);
        GravityWellEntity.registerAndEnforceLimit(serverLevel, well);
        if (serverLevel.addFreshEntity(well)) {
            serverLevel.playSound(null, spawnPos.x, spawnPos.y, spawnPos.z,
                    SoundEvents.ENDER_EYE_DEATH, SoundSource.PLAYERS, 0.9F, 0.65F);
            serverLevel.sendParticles(ParticleTypes.REVERSE_PORTAL, spawnPos.x, spawnPos.y, spawnPos.z,
                    24, 0.5D, 0.5D, 0.5D, 0.15D);
        }
    }
}
