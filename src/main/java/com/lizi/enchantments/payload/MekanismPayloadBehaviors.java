package com.lizi.enchantments.payload;

import com.lizi.enchantments.compat.MekanismCompat;
import com.lizi.enchantments.config.LiziCompatConfig;
import com.lizi.enchantments.config.LiziCompatConfig.EntityErasureTier;
import com.lizi.enchantments.config.LiziCompatConfig.TerrainEraseTier;
import com.lizi.enchantments.entity.ThrownItemPayloadEntity;
import com.lizi.enchantments.network.AntimatterEraseVfxPayload;
import com.lizi.enchantments.network.MekanismPelletVfxPayload;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 通用机械（Mekanism）终局核素球联动策略：
 * 1. 钚球（mekanism:pellet_plutonium）：恶魔核心切伦科夫临界闪光 + 官方辐射剂量注入 + 中子链式裂变弹射。
 * 2. 钋球（mekanism:pellet_polonium）：极速低重力 α 射线弹道 + 高剂量急性辐射 + 5 秒自发高热衰变领域。
 * 3. 反物质球（mekanism:pellet_antimatter）：磁约束悬浮弹道 + 两段式奇点引力坍缩（1.2s）→ E=mc^2 γ 射线湮灭大爆发。
 *
 * 全程零硬依赖，脱离 Mekanism 运行时不加载任何 mekanism.* 类。
 */
public final class MekanismPayloadBehaviors {
    private static final int MAX_ACTIVE_EFFECTS = 32;
    /**
     * 反物质后段时长：2 刻打击帧留白 + 32 刻纯能几何爆发 + 40 刻洁净余波 = 74 刻。
     */
    private static final int ANTIMATTER_POST_COLLAPSE_VFX_TICKS = 74;

    private static final List<PoloniumDecayZone> ACTIVE_POLONIUM_ZONES = new ArrayList<>();
    private static final List<AntimatterSingularityTask> ACTIVE_ANTIMATTER_TASKS = new ArrayList<>();

    private MekanismPayloadBehaviors() {
    }

    public static List<PayloadItemBehavior> createAll() {
        return List.of(
                new PlutoniumPelletBehavior(),
                new PoloniumPelletBehavior(),
                new AntimatterPelletBehavior()
        );
    }

    public static void onServerStopping(ServerStoppingEvent event) {
        ACTIVE_POLONIUM_ZONES.clear();
        ACTIVE_ANTIMATTER_TASKS.clear();
    }

    /**
     * 服务端 Tick 驱动：推进钋-210 高热衰变领域与反物质两段式奇点坍缩/湮灭任务。
     */
    public static void onServerTickPost(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();

        // 1. 推进钋-210 高热辐射衰变领域
        if (!ACTIVE_POLONIUM_ZONES.isEmpty()) {
            Iterator<PoloniumDecayZone> it = ACTIVE_POLONIUM_ZONES.iterator();
            while (it.hasNext()) {
                PoloniumDecayZone zone = it.next();
                ServerLevel level = server.getLevel(zone.dimension);
                if (level == null || zone.remainingTicks <= 0) {
                    it.remove();
                    continue;
                }
                zone.tick(level);
                if (zone.remainingTicks <= 0) {
                    it.remove();
                }
            }
        }

        // 2. 推进反物质奇点坍缩与质能湮灭爆发
        if (!ACTIVE_ANTIMATTER_TASKS.isEmpty()) {
            Iterator<AntimatterSingularityTask> it = ACTIVE_ANTIMATTER_TASKS.iterator();
            while (it.hasNext()) {
                AntimatterSingularityTask task = it.next();
                ServerLevel level = server.getLevel(task.dimension);
                if (level == null || task.done) {
                    it.remove();
                    continue;
                }
                task.tick(level);
                if (task.done) {
                    it.remove();
                }
            }
        }
    }

    private static boolean isCompatEnabled() {
        return LiziCompatConfig.isMekanismCompatEnabled();
    }

    @Nullable
    private static Entity resolveOwner(ServerLevel level, @Nullable UUID ownerUuid) {
        if (ownerUuid == null) {
            return null;
        }
        Entity entity = level.getEntity(ownerUuid);
        return entity != null ? entity : level.getPlayerByUUID(ownerUuid);
    }

    // ==================== 1. 钚球：恶魔核心 · 切伦科夫临界闪光 + 中子链式裂变 ====================
    private static final class PlutoniumPelletBehavior implements PayloadItemBehavior {
        @Override
        public boolean matches(ItemStack stack) {
            return isCompatEnabled() && MekanismCompat.isPlutoniumPellet(stack);
        }

        @Override
        public double gravityOverride(ItemStack stack) {
            return 0.06D;
        }

        @Override
        public boolean primaryOnlyMultishot(ItemStack stack) {
            return true;
        }

        @Override
        public void onFlightTick(ThrownItemPayloadEntity projectile, ServerLevel level, ItemStack stack) {
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, projectile.getX(), projectile.getY(), projectile.getZ(),
                    2, 0.06D, 0.06D, 0.06D, 0.01D);
            if (projectile.tickCount % 2 == 0) {
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, projectile.getX(), projectile.getY(), projectile.getZ(),
                        2, 0.12D, 0.12D, 0.12D, 0.04D);
            }
        }

        @Override
        public void onHitEntity(ThrownItemPayloadEntity projectile, ServerLevel level, EntityHitResult hit, ItemStack stack) {
            triggerCherenkovFlash(projectile, level, hit.getLocation(), hit.getEntity());
            projectile.discard();
        }

        @Override
        public void onHitBlock(ThrownItemPayloadEntity projectile, ServerLevel level, BlockHitResult hit, ItemStack stack) {
            Vec3 pos = hit.getLocation().add(Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(0.25D));
            triggerCherenkovFlash(projectile, level, pos, null);
            projectile.discard();
        }

        private static void triggerCherenkovFlash(
                ThrownItemPayloadEntity projectile,
                ServerLevel level,
                Vec3 pos,
                @Nullable Entity directTarget
        ) {
            Entity owner = projectile.getOwner();
            DamageSource fallback = projectile.damageSources().indirectMagic(projectile, owner != null ? owner : projectile);
            DamageSource radSource = MekanismCompat.getRadiationDamageSource(level, fallback);

            MekanismCompat.playMekanismSound(level, pos, "item.geiger_elevated", SoundEvents.BEACON_ACTIVATE, 1.2F, 1.15F);
            MekanismCompat.playMekanismSound(level, pos, "tile.machine.laser", SoundEvents.LIGHTNING_BOLT_IMPACT, 0.9F, 1.45F);
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, pos.x, pos.y + 0.3D, pos.z, 36, 1.4D, 1.0D, 1.4D, 0.16D);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, pos.x, pos.y + 0.3D, pos.z, 30, 1.6D, 1.1D, 1.6D, 0.22D);

            // 1) 核心临界闪光伤害与 Mekanism 真实辐射注入
            double coreRadius = LiziCompatConfig.MEKANISM_PLUTONIUM_CORE_RADIUS.get();
            float coreDamage = projectile.scaleAndClampDamage(LiziCompatConfig.MEKANISM_PLUTONIUM_CORE_DAMAGE.get().floatValue());
            double coreRadSv = LiziCompatConfig.MEKANISM_PLUTONIUM_CORE_RADIATION_SV.get();
            AABB coreBox = new AABB(pos, pos).inflate(coreRadius);
            List<LivingEntity> coreHits = new ArrayList<>();

            for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, coreBox, LivingEntity::isAlive)) {
                if (target.isSpectator() || PayloadHelper.isFriendlyTarget(owner, target)) {
                    continue;
                }
                double dist = target.position().distanceTo(pos);
                if (dist > coreRadius && target != directTarget) {
                    continue;
                }
                float falloff = (float) Mth.clamp(1.0D - (dist / coreRadius) * 0.4D, 0.55D, 1.0D);
                target.hurt(radSource, coreDamage * falloff);
                MekanismCompat.radiateEntity(target, coreRadSv);
                target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 140, 1));
                target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 140, 0));
                Vec3 away = target.position().subtract(pos);
                if (away.lengthSqr() > 1.0E-4D) {
                    Vec3 dir = away.normalize();
                    target.push(dir.x * 0.95D, 0.35D, dir.z * 0.95D);
                    target.hurtMarked = true;
                }
                coreHits.add(target);
            }

            // 2) 中子链式裂变：向周围 9 格内次级目标弹射青蓝电离弧光
            double chainRadius = Math.max(9.0D, coreRadius * 2.0D);
            AABB chainBox = new AABB(pos, pos).inflate(chainRadius);
            List<LivingEntity> candidates = level.getEntitiesOfClass(LivingEntity.class, chainBox, target ->
                    target.isAlive()
                            && !target.isSpectator()
                            && !coreHits.contains(target)
                            && !PayloadHelper.isFriendlyTarget(owner, target));
            candidates.sort(Comparator.comparingDouble(e -> e.position().distanceToSqr(pos)));

            int maxConfiguredChains = LiziCompatConfig.MEKANISM_PLUTONIUM_MAX_CHAIN_TARGETS.get();
            List<Vec3> chainTargets = new ArrayList<>(maxConfiguredChains);
            float chainDamage = projectile.scaleAndClampDamage(LiziCompatConfig.MEKANISM_PLUTONIUM_CHAIN_DAMAGE.get().floatValue());
            double chainRadSv = LiziCompatConfig.MEKANISM_PLUTONIUM_CHAIN_RADIATION_SV.get();
            int maxChains = Math.min(maxConfiguredChains, candidates.size());
            for (int i = 0; i < maxChains; i++) {
                LivingEntity secondary = candidates.get(i);
                secondary.hurt(radSource, chainDamage);
                MekanismCompat.radiateEntity(secondary, chainRadSv);
                secondary.addEffect(new MobEffectInstance(MobEffects.GLOWING, 120, 0));
                secondary.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 0));
                Vec3 targetCenter = secondary.position().add(0.0D, secondary.getBbHeight() * 0.55D, 0.0D);
                chainTargets.add(targetCenter);
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                        targetCenter.x, targetCenter.y, targetCenter.z, 14, 0.35D, 0.45D, 0.35D, 0.15D);
            }

            // 可选环境辐射残留（默认关闭，防止污染玩家家园）
            if (LiziCompatConfig.MEKANISM_ALLOW_ENVIRONMENTAL_FALLOUT.get()) {
                MekanismCompat.radiatePosition(level, BlockPos.containing(pos), 0.08D);
            }

            // 广播客户端 3D 切伦科夫临界闪光与链式弧光特效
            MekanismPelletVfxPayload vfx = new MekanismPelletVfxPayload(
                    MekanismPelletVfxPayload.TYPE_PLUTONIUM_FLASH,
                    pos.x, pos.y + 0.25D, pos.z,
                    (float) coreRadius,
                    24,
                    chainTargets
            );
            PacketDistributor.sendToPlayersNear(level, null, pos.x, pos.y, pos.z, 96.0D, vfx);
        }
    }

    // ==================== 2. 钋球：²¹⁰Po 极速 α 衰变射线 + 5 秒高热辐射场 ====================
    private static final class PoloniumPelletBehavior implements PayloadItemBehavior {
        @Override
        public boolean matches(ItemStack stack) {
            return isCompatEnabled() && MekanismCompat.isPoloniumPellet(stack);
        }

        @Override
        public double launchSpeedMultiplier(ItemStack stack) {
            return 1.35D;
        }

        @Override
        public double gravityOverride(ItemStack stack) {
            return 0.015D;
        }

        @Override
        public boolean primaryOnlyMultishot(ItemStack stack) {
            return true;
        }

        @Override
        public void onFlightTick(ThrownItemPayloadEntity projectile, ServerLevel level, ItemStack stack) {
            level.sendParticles(ParticleTypes.GLOW, projectile.getX(), projectile.getY(), projectile.getZ(),
                    2, 0.05D, 0.05D, 0.05D, 0.02D);
            if (projectile.tickCount % 2 == 0) {
                level.sendParticles(ParticleTypes.HAPPY_VILLAGER, projectile.getX(), projectile.getY(), projectile.getZ(),
                        1, 0.08D, 0.08D, 0.08D, 0.01D);
            }
        }

        @Override
        public void onHitEntity(ThrownItemPayloadEntity projectile, ServerLevel level, EntityHitResult hit, ItemStack stack) {
            triggerPoloniumDecay(projectile, level, hit.getLocation(), hit.getEntity());
            projectile.discard();
        }

        @Override
        public void onHitBlock(ThrownItemPayloadEntity projectile, ServerLevel level, BlockHitResult hit, ItemStack stack) {
            Vec3 pos = hit.getLocation().add(Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(0.15D));
            triggerPoloniumDecay(projectile, level, pos, null);
            projectile.discard();
        }

        private static void triggerPoloniumDecay(
                ThrownItemPayloadEntity projectile,
                ServerLevel level,
                Vec3 pos,
                @Nullable Entity directTarget
        ) {
            Entity owner = projectile.getOwner();
            DamageSource fallback = projectile.damageSources().indirectMagic(projectile, owner != null ? owner : projectile);
            DamageSource radSource = MekanismCompat.getRadiationDamageSource(level, fallback);

            MekanismCompat.playMekanismSound(level, pos, "item.geiger_fast", SoundEvents.BEACON_POWER_SELECT, 1.25F, 1.05F);
            level.sendParticles(ParticleTypes.GLOW, pos.x, pos.y + 0.4D, pos.z, 32, 1.3D, 0.7D, 1.3D, 0.14D);

            // 直接命中 / 近点急性 α 辐射毒理打击
            double burstRadius = 3.2D;
            float directDamage = projectile.scaleAndClampDamage(LiziCompatConfig.MEKANISM_POLONIUM_DIRECT_DAMAGE.get().floatValue());
            double directRadSv = LiziCompatConfig.MEKANISM_POLONIUM_DIRECT_RADIATION_SV.get();
            AABB burstBox = new AABB(pos, pos).inflate(burstRadius);
            for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, burstBox, LivingEntity::isAlive)) {
                if (target.isSpectator() || PayloadHelper.isFriendlyTarget(owner, target)) {
                    continue;
                }
                if (target != directTarget && target.position().distanceTo(pos) > burstRadius) {
                    continue;
                }
                target.hurt(radSource, directDamage);
                MekanismCompat.radiateEntity(target, directRadSv);
                target.addEffect(new MobEffectInstance(MobEffects.POISON, 140, 1));
                target.addEffect(new MobEffectInstance(MobEffects.WITHER, 80, 0));
                target.igniteForSeconds(3.0F);
            }

            if (LiziCompatConfig.MEKANISM_ALLOW_ENVIRONMENTAL_FALLOUT.get()) {
                MekanismCompat.radiatePosition(level, BlockPos.containing(pos), 0.12D);
            }

            // 创建服务端可控「钋-210 高热衰变领域」
            float zoneRadius = LiziCompatConfig.MEKANISM_POLONIUM_ZONE_RADIUS.get().floatValue();
            int zoneDuration = LiziCompatConfig.MEKANISM_POLONIUM_ZONE_DURATION_TICKS.get();
            float zoneTickDamage = projectile.scaleAndClampDamage(LiziCompatConfig.MEKANISM_POLONIUM_ZONE_TICK_DAMAGE.get().floatValue());
            double zoneTickRadSv = LiziCompatConfig.MEKANISM_POLONIUM_ZONE_TICK_RADIATION_SV.get();
            if (ACTIVE_POLONIUM_ZONES.size() >= MAX_ACTIVE_EFFECTS) {
                ACTIVE_POLONIUM_ZONES.remove(0);
            }
            ACTIVE_POLONIUM_ZONES.add(new PoloniumDecayZone(
                    level.dimension(),
                    pos,
                    zoneRadius,
                    zoneDuration,
                    owner != null ? owner.getUUID() : null,
                    zoneTickDamage,
                    zoneTickRadSv
            ));

            // 广播客户端 3D 三叶放射警示法阵与翠绿电离光柱特效
            MekanismPelletVfxPayload vfx = new MekanismPelletVfxPayload(
                    MekanismPelletVfxPayload.TYPE_POLONIUM_DECAY_ZONE,
                    pos.x, pos.y + 0.05D, pos.z,
                    zoneRadius,
                    zoneDuration,
                    List.of()
            );
            PacketDistributor.sendToPlayersNear(level, null, pos.x, pos.y, pos.z, 96.0D, vfx);
        }
    }

    // ==================== 3. 反物质球：磁约束悬浮 → 奇点坍缩 → E=mc² 湮灭 ====================
    private static final class AntimatterPelletBehavior implements PayloadItemBehavior {
        @Override
        public boolean matches(ItemStack stack) {
            return isCompatEnabled() && MekanismCompat.isAntimatterPellet(stack);
        }

        @Override
        public double gravityOverride(ItemStack stack) {
            // 电磁约束悬浮：完全零重力直线飞行
            return 0.0D;
        }

        @Override
        public boolean primaryOnlyMultishot(ItemStack stack) {
            return true;
        }

        @Override
        public void onFlightTick(ThrownItemPayloadEntity projectile, ServerLevel level, ItemStack stack) {
            level.sendParticles(ParticleTypes.DRAGON_BREATH, projectile.getX(), projectile.getY(), projectile.getZ(),
                    2, 0.07D, 0.07D, 0.07D, 0.01D);
            if (projectile.tickCount % 2 == 0) {
                level.sendParticles(ParticleTypes.REVERSE_PORTAL, projectile.getX(), projectile.getY(), projectile.getZ(),
                        2, 0.1D, 0.1D, 0.1D, 0.02D);
            }
        }

        @Override
        public void onHitEntity(ThrownItemPayloadEntity projectile, ServerLevel level, EntityHitResult hit, ItemStack stack) {
            initiateAntimatterCollapse(projectile, level, hit.getLocation());
            projectile.discard();
        }

        @Override
        public void onHitBlock(ThrownItemPayloadEntity projectile, ServerLevel level, BlockHitResult hit, ItemStack stack) {
            Vec3 pos = hit.getLocation().add(Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(0.45D));
            initiateAntimatterCollapse(projectile, level, pos);
            projectile.discard();
        }

        private static void initiateAntimatterCollapse(ThrownItemPayloadEntity projectile, ServerLevel level, Vec3 impactPos) {
            Vec3 singularityPos = impactPos.add(0.0D, 0.65D, 0.0D);
            Entity owner = projectile.getOwner();

            MekanismCompat.playMekanismSound(level, singularityPos, "tile.machine.sps",
                    SoundEvents.BEACON_DEACTIVATE, 1.5F, 0.75F);
            level.playSound(null, singularityPos.x, singularityPos.y, singularityPos.z,
                    SoundEvents.ENDER_EYE_DEATH, SoundSource.PLAYERS, 1.2F, 0.55F);

            if (ACTIVE_ANTIMATTER_TASKS.size() >= MAX_ACTIVE_EFFECTS) {
                ACTIVE_ANTIMATTER_TASKS.remove(0);
            }
            double yieldScale = LiziCompatConfig.MEKANISM_ANTIMATTER_YIELD_SCALE.get();
            int collapseTicks = LiziCompatConfig.MEKANISM_ANTIMATTER_COLLAPSE_TICKS.get();
            double pullRadius = LiziCompatConfig.MEKANISM_ANTIMATTER_PULL_RADIUS.get() * yieldScale;
            double blastRadius = LiziCompatConfig.MEKANISM_ANTIMATTER_BLAST_RADIUS.get() * yieldScale;
            float peakDamage = (float) (LiziCompatConfig.MEKANISM_ANTIMATTER_ANNIHILATION_DAMAGE.get() * yieldScale);
            float shearDamage = LiziCompatConfig.MEKANISM_ANTIMATTER_SHEAR_DAMAGE.get().floatValue();
            TerrainEraseTier terrainTier = LiziCompatConfig.MEKANISM_ANTIMATTER_TERRAIN_ERASE_TIER.get();
            double carveRadius = Mth.clamp(LiziCompatConfig.MEKANISM_ANTIMATTER_TERRAIN_ERASE_RADIUS.get() * yieldScale, 2.0D, 28.0D);
            EntityErasureTier erasureTier = LiziCompatConfig.MEKANISM_ANTIMATTER_ERASURE_TIER.get();
            int armorEnergyDrain = LiziCompatConfig.MEKANISM_ANTIMATTER_ARMOR_ENERGY_DRAIN.get();
            boolean vaporizeDrops = LiziCompatConfig.MEKANISM_ANTIMATTER_VAPORIZE_DROPS.get();
            boolean shooterSafe = LiziCompatConfig.MEKANISM_ANTIMATTER_SHOOTER_SAFE_VIEWING.get();

            ACTIVE_ANTIMATTER_TASKS.add(new AntimatterSingularityTask(
                    level.dimension(),
                    singularityPos,
                    owner != null ? owner.getUUID() : null,
                    collapseTicks,
                    pullRadius,
                    blastRadius,
                    peakDamage,
                    shearDamage,
                    terrainTier,
                    carveRadius,
                    erasureTier,
                    armorEnergyDrain,
                    vaporizeDrops,
                    shooterSafe
            ));

            // 视觉展示半径同时参考实体爆发半径与球形气化半径，保证大半径破坏时视觉规模匹配
            float visualRadius = (float) Math.max(blastRadius, terrainTier != TerrainEraseTier.NONE ? carveRadius * 1.15D : blastRadius);
            MekanismPelletVfxPayload vfx = new MekanismPelletVfxPayload(
                    MekanismPelletVfxPayload.TYPE_ANTIMATTER_ANNIHILATION,
                    singularityPos.x, singularityPos.y, singularityPos.z,
                    visualRadius,
                    collapseTicks + ANTIMATTER_POST_COLLAPSE_VFX_TICKS,
                    List.of()
            );
            PacketDistributor.sendToPlayersNear(level, null, singularityPos.x, singularityPos.y, singularityPos.z, 160.0D, vfx);
        }
    }

    // ==================== 服务端持续效果载体 ====================

    private static final class PoloniumDecayZone {
        final ResourceKey<Level> dimension;
        final Vec3 center;
        final float radius;
        @Nullable
        final UUID ownerUuid;
        final float tickDamage;
        final double tickRadiationSv;
        int remainingTicks;

        PoloniumDecayZone(
                ResourceKey<Level> dimension,
                Vec3 center,
                float radius,
                int durationTicks,
                @Nullable UUID ownerUuid,
                float tickDamage,
                double tickRadiationSv
        ) {
            this.dimension = dimension;
            this.center = center;
            this.radius = radius;
            this.remainingTicks = durationTicks;
            this.ownerUuid = ownerUuid;
            this.tickDamage = tickDamage;
            this.tickRadiationSv = tickRadiationSv;
        }

        void tick(ServerLevel level) {
            this.remainingTicks--;
            if (this.remainingTicks % 4 == 0) {
                level.sendParticles(ParticleTypes.GLOW,
                        this.center.x, this.center.y + 0.35D, this.center.z,
                        4, this.radius * 0.45D, 0.35D, this.radius * 0.45D, 0.03D);
            }
            // 每 10 Tick（0.5 秒）结算一次 ²¹⁰Po 高热衰变灼伤与辐射叠加
            if (this.remainingTicks % 10 != 0) {
                return;
            }
            Entity owner = resolveOwner(level, this.ownerUuid);
            DamageSource fallback = level.damageSources().magic();
            DamageSource radSource = MekanismCompat.getRadiationDamageSource(level, fallback);
            AABB area = new AABB(this.center, this.center).inflate(this.radius, 2.5D, this.radius);

            for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area, LivingEntity::isAlive)) {
                if (target.isSpectator() || PayloadHelper.isFriendlyTarget(owner, target)) {
                    continue;
                }
                double horizDistSq = Math.pow(target.getX() - this.center.x, 2) + Math.pow(target.getZ() - this.center.z, 2);
                if (horizDistSq > this.radius * this.radius) {
                    continue;
                }
                target.hurt(radSource, this.tickDamage);
                MekanismCompat.radiateEntity(target, this.tickRadiationSv);
                target.igniteForSeconds(2.0F);
                target.addEffect(new MobEffectInstance(MobEffects.POISON, 40, 0));
            }
            if (this.remainingTicks % 20 == 0) {
                MekanismCompat.playMekanismSound(level, this.center, "item.geiger_medium",
                        SoundEvents.AMETHYST_BLOCK_CHIME, 0.55F, 1.35F);
            }
        }
    }

    private static final class AntimatterSingularityTask {
        private static final double INSTANT_CARVE_THRESHOLD = 9.0D;
        private static final double PROGRESSIVE_SHELL_STEP = 3.0D;

        final ResourceKey<Level> dimension;
        final Vec3 center;
        @Nullable
        final UUID ownerUuid;
        final int collapseTicks;
        final double pullRadius;
        final double blastRadius;
        final float peakDamage;
        final float shearDamage;
        final TerrainEraseTier terrainTier;
        final double carveRadius;
        final EntityErasureTier erasureTier;
        final int armorEnergyDrain;
        final boolean vaporizeDrops;
        final boolean shooterSafe;

        int ageTicks = 0;
        double carvedSoFar = 0.0D;
        boolean carvingActive = false;
        boolean shellGlowBroadcasted = false;
        boolean done = false;

        AntimatterSingularityTask(
                ResourceKey<Level> dimension,
                Vec3 center,
                @Nullable UUID ownerUuid,
                int collapseTicks,
                double pullRadius,
                double blastRadius,
                float peakDamage,
                float shearDamage,
                TerrainEraseTier terrainTier,
                double carveRadius,
                EntityErasureTier erasureTier,
                int armorEnergyDrain,
                boolean vaporizeDrops,
                boolean shooterSafe
        ) {
            this.dimension = dimension;
            this.center = center;
            this.ownerUuid = ownerUuid;
            this.collapseTicks = collapseTicks;
            this.pullRadius = pullRadius;
            this.blastRadius = blastRadius;
            this.peakDamage = peakDamage;
            this.shearDamage = shearDamage;
            this.terrainTier = terrainTier;
            this.carveRadius = carveRadius;
            this.erasureTier = erasureTier;
            this.armorEnergyDrain = armorEnergyDrain;
            this.vaporizeDrops = vaporizeDrops;
            this.shooterSafe = shooterSafe;
        }

        private boolean shouldProtectEntity(@Nullable Entity owner, LivingEntity target) {
            if (target.isSpectator()) {
                return true;
            }
            if (target == owner) {
                return this.shooterSafe;
            }
            return PayloadHelper.isFriendlyTarget(owner, target);
        }

        void tick(ServerLevel level) {
            Entity owner = resolveOwner(level, this.ownerUuid);

            // 阶段 1：坍缩与内吸（冷色调向心牵引 + 临界前 0.25s 高频电流拉升）
            if (this.ageTicks < this.collapseTicks) {
                AABB pullBox = new AABB(this.center, this.center).inflate(this.pullRadius);
                DamageSource shearSource = owner != null
                        ? level.damageSources().indirectMagic(owner, owner)
                        : level.damageSources().magic();

                for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, pullBox, LivingEntity::isAlive)) {
                    if (shouldProtectEntity(owner, target)) {
                        continue;
                    }
                    Vec3 toCenter = this.center.subtract(target.position().add(0.0D, target.getBbHeight() * 0.45D, 0.0D));
                    double dist = toCenter.length();
                    if (dist > this.pullRadius) {
                        continue;
                    }
                    if (dist > 0.65D) {
                        Vec3 pullDir = toCenter.scale(1.0D / dist);
                        Vec3 swirl = new Vec3(-pullDir.z, 0.0D, pullDir.x).scale(0.08D);
                        double strength = 0.24D + (1.0D - dist / this.pullRadius) * 0.16D;
                        Vec3 nextVel = target.getDeltaMovement().scale(0.75D).add(pullDir.scale(strength)).add(swirl);
                        if (nextVel.lengthSqr() > 1.8D) {
                            nextVel = nextVel.normalize().scale(Math.sqrt(1.8D));
                        }
                        target.setDeltaMovement(nextVel);
                        target.hurtMarked = true;
                        target.fallDistance = 0.0F;
                    } else {
                        target.setDeltaMovement(target.getDeltaMovement().scale(0.45D));
                        target.hurtMarked = true;
                    }
                    if (this.shearDamage > 0.0F && this.ageTicks % 4 == 0) {
                        target.hurt(shearSource, this.shearDamage);
                    }
                }

                // 临界最后 5 Tick（0.25s 真空静音窗口）：仅播放尖锐高频拉升电流声
                if (this.ageTicks == Math.max(0, this.collapseTicks - 5)) {
                    MekanismCompat.playMekanismSound(level, this.center, "tile.machine.laser",
                            SoundEvents.BEACON_ACTIVATE, 1.35F, 1.95F);
                }

                // 干净冷色电离内吸微粒（无火药烟雾）
                level.sendParticles(ParticleTypes.REVERSE_PORTAL,
                        this.center.x, this.center.y, this.center.z, 8, 1.3D, 1.3D, 1.3D, 0.18D);
                if (this.ageTicks % 2 == 0) {
                    level.sendParticles(ParticleTypes.END_ROD,
                            this.center.x, this.center.y, this.center.z, 3, 1.8D, 1.4D, 1.8D, 0.02D);
                }
                this.ageTicks++;
                return;
            }

            // 阶段 2（第 collapseTicks 刻）：打击帧临界触发（实体分层抹除 + 启动球形气化）
            if (this.ageTicks == this.collapseTicks) {
                executeAnnihilationImpact(level, owner);
                this.ageTicks++;
                return;
            }

            // 大半径分帧同心球壳气化推进（每 Tick 推进 3 格球壳，兼顾 48 格直径极致破坏与 20 TPS 流畅）
            if (this.carvingActive) {
                advanceProgressiveSphericalCarve(level, owner);
            }

            // 阶段 3（打击帧结束瞬间，第 collapseTicks + 2 刻）：延迟低频重击 Sub-bass Drop + 高压电弧结晶碎裂音
            if (this.ageTicks == this.collapseTicks + 2) {
                level.playSound(null, this.center.x, this.center.y, this.center.z,
                        SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 2.4F, 0.48F);
                level.playSound(null, this.center.x, this.center.y, this.center.z,
                        SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), SoundSource.PLAYERS, 1.9F, 0.52F);
                level.playSound(null, this.center.x, this.center.y, this.center.z,
                        SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.3F, 1.65F);
                MekanismCompat.playMekanismSound(level, this.center, "tile.machine.sps",
                        SoundEvents.BEACON_DEACTIVATE, 1.5F, 1.45F);
            }

            // 阶段 4（余波期）：零浓烟，仅缓慢飘散少量洁净电离光尘
            if (this.ageTicks <= this.collapseTicks + 38 || this.carvingActive) {
                if (this.ageTicks % 3 == 0) {
                    double dustSpread = Math.max(this.blastRadius, this.carveRadius) * 0.48D;
                    level.sendParticles(ParticleTypes.END_ROD,
                            this.center.x, this.center.y + 0.4D, this.center.z,
                            6, dustSpread, 1.4D, dustSpread, 0.015D);
                }
                this.ageTicks++;
                return;
            }

            this.done = true;
        }

        private void executeAnnihilationImpact(ServerLevel level, @Nullable Entity owner) {
            // 1) 启动光滑球形气化（<= 9 格瞬间成型；> 9 格分帧同心球壳高速扩张）
            List<BlockPos> craterShell = new ArrayList<>();
            if (this.terrainTier != TerrainEraseTier.NONE) {
                if (this.carveRadius <= INSTANT_CARVE_THRESHOLD) {
                    carveSphericalBand(level, owner, 0.0D, this.carveRadius, true);
                    collectSampledShellGlow(level, craterShell);
                    this.shellGlowBroadcasted = true;
                } else {
                    this.carvedSoFar = 0.0D;
                    this.carvingActive = true;
                    advanceProgressiveSphericalCarve(level, owner);
                }
            }

            // 2) 干净高能电离粒子爆发（无火药浓烟）
            level.sendParticles(ParticleTypes.END_ROD, this.center.x, this.center.y, this.center.z,
                    60, 2.4D, 2.4D, 2.4D, 0.36D);
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK, this.center.x, this.center.y, this.center.z,
                    48, 2.6D, 2.2D, 2.6D, 0.3D);

            // 3) 气化湮灭范围内所有敌对投射物
            AABB blastBox = new AABB(this.center, this.center).inflate(this.blastRadius);
            for (Projectile proj : level.getEntitiesOfClass(Projectile.class, blastBox)) {
                if (owner != null && owner.equals(proj.getOwner())) {
                    continue;
                }
                if (proj.position().distanceTo(this.center) <= this.blastRadius) {
                    proj.discard();
                }
            }

            // 4) 按 erasureTier 执行分级实体抹除（含 FE 护甲过载抽能）
            List<AntimatterEraseVfxPayload.ErasedEntityBox> erasedEntities = new ArrayList<>();
            for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, blastBox, LivingEntity::isAlive)) {
                if (shouldProtectEntity(owner, target)) {
                    continue;
                }
                double dist = target.position().distanceTo(this.center);
                if (dist > this.blastRadius) {
                    continue;
                }

                // 清零无敌帧，确保不被连续打击或无敌帧弹开
                target.invulnerableTime = 0;

                // 物理过载：通过 NeoForge 标准 FE 能力瞬间抽取科技护甲（MekaSuit / 龙研盾等）巨额能量
                if (this.armorEnergyDrain > 0) {
                    drainTechArmorEnergy(level, target, this.armorEnergyDrain);
                }

                float falloff = (float) Mth.clamp(1.0D - (dist / this.blastRadius) * 0.5D, 0.5D, 1.0D);
                float targetDamage = this.peakDamage * falloff;

                applyTieredAnnihilationDamage(level, owner, target, dist, targetDamage);

                if (target.isDeadOrDying() && !(target instanceof Player)) {
                    recordErasedEntity(erasedEntities, target);
                    // die() 已在 hurt()/die() 内完成正常掉落、经验与归属，直接擦除跳过 20 Tick 歪倒白烟
                    target.discard();
                    continue;
                }

                // 幸存目标（例如极高血量 Boss 或规则级无敌套玩家）：施加 γ 射线致盲、发光与空间冲击
                target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 80, 0));
                target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 200, 0));
                Vec3 away = target.position().subtract(this.center);
                Vec3 dir = away.lengthSqr() > 1.0E-4D ? away.normalize() : new Vec3(0.0D, 1.0D, 0.0D);
                target.push(dir.x * 1.95D, 0.68D, dir.z * 1.95D);
                target.hurtMarked = true;
            }

            // 5) 可选 100% 质能转化：将范围内物品掉落物转化为纯净经验球与高能光尘
            if (this.vaporizeDrops) {
                vaporizeNearbyDropsToEnergy(level, blastBox);
            }

            // 6) 广播实体化光擦除与球形切面炽白发光特效
            if (!erasedEntities.isEmpty() || !craterShell.isEmpty()) {
                AntimatterEraseVfxPayload erasePayload = new AntimatterEraseVfxPayload(
                        this.center.x, this.center.y, this.center.z,
                        erasedEntities,
                        craterShell
                );
                PacketDistributor.sendToPlayersNear(level, null, this.center.x, this.center.y, this.center.z, 160.0D, erasePayload);
            }
        }

        /**
         * 三档实体抹除穿透结算：
         * - STANDARD：穿甲伤害 + FE 护甲过载抽能；
         * - MECHANISM_BREAKER：额外剥离抗性/吸收/再生 Buff；核心区遭遇锁伤/免伤拦截时直接通过 setHealth 剥离生命并正常触发 die()；
         * - ABSOLUTE_ERASURE：升级为 GENERIC_KILL（等同 /kill 权限级伤害源，玩家可正常重生不假死）；若非玩家机制怪仍被硬锁存活，安全移除连同多部件 PartEntity。
         */
        private void applyTieredAnnihilationDamage(
                ServerLevel level,
                @Nullable Entity owner,
                LivingEntity target,
                double dist,
                float targetDamage
        ) {
            DamageSource primarySource = (this.erasureTier == EntityErasureTier.ABSOLUTE_ERASURE)
                    ? level.damageSources().genericKill()
                    : (owner != null ? level.damageSources().sonicBoom(owner) : level.damageSources().magic());

            if (this.erasureTier != EntityErasureTier.STANDARD) {
                // 剥离常规防御 Buff 与吸收盾
                target.removeEffect(MobEffects.DAMAGE_RESISTANCE);
                target.removeEffect(MobEffects.ABSORPTION);
                target.removeEffect(MobEffects.REGENERATION);
                target.setAbsorptionAmount(0.0F);
            }

            float hpBefore = target.getHealth();
            target.hurt(primarySource, targetDamage);

            if (target.isDeadOrDying() || this.erasureTier == EntityErasureTier.STANDARD) {
                return;
            }

            // MECHANISM_BREAKER & ABSOLUTE_ERASURE：核心湮灭区击穿锁伤上限/免伤事件机制怪
            double coreRatio = (this.erasureTier == EntityErasureTier.ABSOLUTE_ERASURE) ? 0.65D : 0.55D;
            if (dist <= this.blastRadius * coreRatio) {
                float actualDealt = Math.max(0.0F, hpBefore - target.getHealth());
                if (actualDealt < targetDamage * 0.45F) {
                    float bypassDamage = targetDamage - actualDealt;
                    float nextHp = Math.max(0.0F, target.getHealth() - bypassDamage);
                    target.setHealth(nextHp);
                    if (nextHp <= 0.0F && !target.isDeadOrDying()) {
                        target.die(primarySource);
                    }
                }
            }

            // ABSOLUTE_ERASURE 终极兜底：对连 setHealth(0) 都硬锁存活的非玩家机制怪执行安全移除（绝不破坏玩家死亡状态机）
            if (this.erasureTier == EntityErasureTier.ABSOLUTE_ERASURE
                    && !(target instanceof Player)
                    && !target.isDeadOrDying()
                    && dist <= this.blastRadius * 0.5D) {
                if (target.isMultipartEntity()) {
                    PartEntity<?>[] parts = target.getParts();
                    if (parts != null) {
                        for (PartEntity<?> part : parts) {
                            if (part != null) {
                                part.remove(Entity.RemovalReason.DISCARDED);
                            }
                        }
                    }
                }
                target.remove(Entity.RemovalReason.DISCARDED);
            }
        }

        private static void drainTechArmorEnergy(ServerLevel level, LivingEntity target, int maxDrainPerPiece) {
            long totalDrained = 0L;
            for (ItemStack armor : target.getArmorSlots()) {
                totalDrained += extractItemEnergy(armor, maxDrainPerPiece);
            }
            totalDrained += extractItemEnergy(target.getOffhandItem(), maxDrainPerPiece);
            if (totalDrained > 0L) {
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                        target.getX(), target.getY() + target.getBbHeight() * 0.5D, target.getZ(),
                        24, 0.55D, 0.7D, 0.55D, 0.25D);
                level.playSound(null, target.getX(), target.getY(), target.getZ(),
                        SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 0.9F, 1.75F);
            }
        }

        private static int extractItemEnergy(ItemStack stack, int maxDrain) {
            if (stack.isEmpty() || maxDrain <= 0) {
                return 0;
            }
            IEnergyStorage storage = stack.getCapability(Capabilities.EnergyStorage.ITEM);
            if (storage == null || !storage.canExtract()) {
                return 0;
            }
            return storage.extractEnergy(maxDrain, false);
        }

        private static void recordErasedEntity(List<AntimatterEraseVfxPayload.ErasedEntityBox> list, LivingEntity target) {
            if (list.size() < 32) {
                list.add(new AntimatterEraseVfxPayload.ErasedEntityBox(
                        target.getX(), target.getY(), target.getZ(),
                        target.getBbWidth(), target.getBbHeight()
                ));
            }
        }

        private void vaporizeNearbyDropsToEnergy(ServerLevel level, AABB blastBox) {
            int xpOrbsSpawned = 0;
            for (ItemEntity itemEntity : level.getEntitiesOfClass(ItemEntity.class, blastBox)) {
                if (itemEntity.position().distanceTo(this.center) > this.blastRadius) {
                    continue;
                }
                int count = itemEntity.getItem().getCount();
                if (xpOrbsSpawned < 16) {
                    int xp = Math.min(20, 1 + count / 4);
                    ExperienceOrb.award(level, itemEntity.position(), xp);
                    xpOrbsSpawned++;
                }
                level.sendParticles(ParticleTypes.END_ROD,
                        itemEntity.getX(), itemEntity.getY() + 0.2D, itemEntity.getZ(),
                        3, 0.15D, 0.15D, 0.15D, 0.04D);
                itemEntity.discard();
            }
        }

        /**
         * 大半径（> 9 格）分帧同心球壳气化推进，兼顾最高 48 格直径光滑空洞与服务端 20 TPS 流畅性。
         */
        private void advanceProgressiveSphericalCarve(ServerLevel level, @Nullable Entity owner) {
            double innerR = this.carvedSoFar;
            double outerR = Math.min(this.carveRadius, innerR + PROGRESSIVE_SHELL_STEP);
            boolean isFinalShell = outerR >= this.carveRadius - 1.0E-4D;
            carveSphericalBand(level, owner, innerR, outerR, isFinalShell);
            this.carvedSoFar = outerR;

            if (isFinalShell) {
                this.carvingActive = false;
                if (!this.shellGlowBroadcasted) {
                    List<BlockPos> craterShell = new ArrayList<>();
                    collectSampledShellGlow(level, craterShell);
                    this.shellGlowBroadcasted = true;
                    if (!craterShell.isEmpty()) {
                        AntimatterEraseVfxPayload shellPayload = new AntimatterEraseVfxPayload(
                                this.center.x, this.center.y, this.center.z,
                                List.of(),
                                craterShell
                        );
                        PacketDistributor.sendToPlayersNear(level, null, this.center.x, this.center.y, this.center.z, 160.0D, shellPayload);
                    }
                }
            }
        }

        /**
         * 精确欧氏球壳气化：仅处理 [innerR, outerR] 范围内的方块。
         * 内层采用轻量客户端同步标志避免数万格级联邻格卡顿，最外层触发常规更新防止悬空流体凝固。
         */
        private void carveSphericalBand(
                ServerLevel level,
                @Nullable Entity owner,
                double innerR,
                double outerR,
                boolean notifyNeighborsOnEdge
        ) {
            int bound = Mth.ceil(outerR);
            BlockPos origin = BlockPos.containing(this.center);
            Player playerOwner = owner instanceof Player p ? p : null;

            double innerSq = innerR <= 0.0D ? -1.0D : innerR * innerR;
            double outerSq = outerR * outerR;
            double edgeUpdateSq = Math.max(0.0D, (outerR - 1.15D) * (outerR - 1.15D));
            int minSafeY = level.getMinBuildHeight() + 1;
            int vaporizedCount = 0;

            for (int dx = -bound; dx <= bound; dx++) {
                int dx2 = dx * dx;
                if (dx2 > outerSq) {
                    continue;
                }
                for (int dy = -bound; dy <= bound; dy++) {
                    int dxy2 = dx2 + dy * dy;
                    if (dxy2 > outerSq) {
                        continue;
                    }
                    int py = origin.getY() + dy;
                    if (py < level.getMinBuildHeight() || py >= level.getMaxBuildHeight()) {
                        continue;
                    }
                    if (this.terrainTier == TerrainEraseTier.ABSOLUTE && py < minSafeY) {
                        continue;
                    }
                    for (int dz = -bound; dz <= bound; dz++) {
                        double dSq = dxy2 + dz * dz;
                        if (dSq <= innerSq || dSq > outerSq) {
                            continue;
                        }
                        BlockPos pos = new BlockPos(origin.getX() + dx, py, origin.getZ() + dz);
                        if (playerOwner != null && !level.mayInteract(playerOwner, pos)) {
                            continue;
                        }
                        BlockState state = level.getBlockState(pos);
                        if (state.isAir()) {
                            continue;
                        }
                        if (!canEraseBlock(level, pos, state)) {
                            continue;
                        }
                        if (state.hasBlockEntity()) {
                            level.removeBlockEntity(pos);
                        }
                        int flags = (notifyNeighborsOnEdge && dSq >= edgeUpdateSq)
                                ? Block.UPDATE_ALL
                                : (Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), flags);
                        vaporizedCount++;
                    }
                }
            }

            if (vaporizedCount > 0) {
                level.sendParticles(ParticleTypes.END_ROD,
                        this.center.x, this.center.y, this.center.z,
                        Math.min(36, 8 + vaporizedCount / 40),
                        outerR * 0.55D, outerR * 0.45D, outerR * 0.55D, 0.04D);
            }
        }

        private boolean canEraseBlock(ServerLevel level, BlockPos pos, BlockState state) {
            float destroySpeed = state.getDestroySpeed(level, pos);
            return switch (this.terrainTier) {
                case NONE -> false;
                case STANDARD -> destroySpeed >= 0.0F && !state.hasBlockEntity() && state.getFluidState().isEmpty();
                case DEEP_VAPORIZE -> destroySpeed >= 0.0F;
                case ABSOLUTE -> true;
            };
        }

        /**
         * 均匀抽样光滑球形空洞边缘最多 256 个暴露方块，避免大半径时只照亮单侧角落。
         */
        private void collectSampledShellGlow(ServerLevel level, List<BlockPos> outShell) {
            int shellBound = Mth.ceil(this.carveRadius) + 1;
            BlockPos origin = BlockPos.containing(this.center);
            double shellInnerSq = Math.max(0.0D, (this.carveRadius - 0.15D) * (this.carveRadius - 0.15D));
            double shellOuterSq = (this.carveRadius + 1.1D) * (this.carveRadius + 1.1D);

            List<BlockPos> allCandidates = new ArrayList<>();
            for (int dx = -shellBound; dx <= shellBound; dx++) {
                int dx2 = dx * dx;
                if (dx2 > shellOuterSq) {
                    continue;
                }
                for (int dy = -shellBound; dy <= shellBound; dy++) {
                    int dxy2 = dx2 + dy * dy;
                    if (dxy2 > shellOuterSq) {
                        continue;
                    }
                    int py = origin.getY() + dy;
                    if (py < level.getMinBuildHeight() || py >= level.getMaxBuildHeight()) {
                        continue;
                    }
                    for (int dz = -shellBound; dz <= shellBound; dz++) {
                        double dSq = dxy2 + dz * dz;
                        if (dSq < shellInnerSq || dSq > shellOuterSq) {
                            continue;
                        }
                        BlockPos pos = new BlockPos(origin.getX() + dx, py, origin.getZ() + dz);
                        BlockState state = level.getBlockState(pos);
                        if (state.isAir() || !state.getFluidState().isEmpty()) {
                            continue;
                        }
                        for (Direction dir : Direction.values()) {
                            if (level.getBlockState(pos.relative(dir)).isAir()) {
                                allCandidates.add(pos.immutable());
                                break;
                            }
                        }
                    }
                }
            }

            if (allCandidates.size() <= 256) {
                outShell.addAll(allCandidates);
            } else {
                // 等步长均匀采样 256 个切面方块覆盖整个球壳
                double stride = (double) allCandidates.size() / 256.0D;
                for (int i = 0; i < 256; i++) {
                    outShell.add(allCandidates.get((int) Math.floor(i * stride)));
                }
            }
        }
    }
}
