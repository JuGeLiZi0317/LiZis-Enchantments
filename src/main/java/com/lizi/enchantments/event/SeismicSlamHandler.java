package com.lizi.enchantments.event;

import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.network.SeismicRipplePayload;
import com.lizi.enchantments.registry.ModEnchantments;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 「天降震荡 (lizi_enchantments:seismic_slam)」运行时事件处理器。
 * 监听 LivingFallEvent：穿戴带该附魔的靴子且落地时处于潜行状态、坠落高度达标时，
 * 减免自身部分摔伤并向四周释放带距离衰减与冲击击飞的地面震荡波。
 */
public final class SeismicSlamHandler {
    private static final double HEAVY_SMASH_FALL_THRESHOLD = 10.0D;

    /** 服务端每实体震荡冷却截止时间戳 */
    private static final Map<UUID, Long> COOLDOWN_END_TICK = new ConcurrentHashMap<>();

    private SeismicSlamHandler() {
    }

    public static void onServerStopping(ServerStoppingEvent event) {
        COOLDOWN_END_TICK.clear();
    }

    public static void onLivingFall(LivingFallEvent event) {
        LivingEntity slammer = event.getEntity();
        if (slammer.level().isClientSide() || !(slammer.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (!LiziEnchantmentsConfig.SEISMIC_SLAM.isEnabled()) {
            return;
        }
        // 必须潜行落地才触发，避免日常跳跃/下坡误触
        if (!slammer.isAlive() || slammer.isSpectator() || !slammer.isShiftKeyDown()) {
            return;
        }

        ItemStack boots = slammer.getItemBySlot(EquipmentSlot.FEET);
        int level = ModEnchantments.getEnchantmentLevel(boots, ModEnchantments.SEISMIC_SLAM);
        if (level <= 0) {
            return;
        }

        double distance = event.getDistance();
        double minFall = LiziEnchantmentsConfig.SEISMIC_SLAM_MIN_FALL_DISTANCE.get();
        if (distance < minFall) {
            return;
        }

        long now = serverLevel.getGameTime();
        if (now < COOLDOWN_END_TICK.getOrDefault(slammer.getUUID(), 0L)) {
            return;
        }

        int cooldownTicks = LiziEnchantmentsConfig.SEISMIC_SLAM_COOLDOWN_TICKS.get();
        if (cooldownTicks > 0) {
            COOLDOWN_END_TICK.put(slammer.getUUID(), now + cooldownTicks);
        }

        // 1. 按等级计算减免自身摔落伤害比例（上限 0.85）
        double reduction = Math.min(
                0.85D,
                LiziEnchantmentsConfig.SEISMIC_SLAM_FALL_DAMAGE_REDUCTION_BASE.get()
                        + (level - 1) * LiziEnchantmentsConfig.SEISMIC_SLAM_FALL_DAMAGE_REDUCTION_PER_LEVEL.get()
        );
        event.setDamageMultiplier((float) (event.getDamageMultiplier() * (1.0D - reduction)));

        // 2. 计算震荡半径与基础伤害（伤害上限可随等级按配置放宽，0.0 表示全等级固定封顶）
        double radius = LiziEnchantmentsConfig.SEISMIC_SLAM_BASE_RADIUS.get()
                + (level - 1) * LiziEnchantmentsConfig.SEISMIC_SLAM_RADIUS_PER_LEVEL.get();
        double effectiveMaxDamage = LiziEnchantmentsConfig.SEISMIC_SLAM_MAX_DAMAGE.get()
                * (1.0D + (level - 1) * LiziEnchantmentsConfig.SEISMIC_SLAM_MAX_DAMAGE_BONUS_PER_LEVEL.get());
        double baseDamage = Math.min(
                effectiveMaxDamage,
                (distance - minFall)
                        * LiziEnchantmentsConfig.SEISMIC_SLAM_DAMAGE_PER_FALL_BLOCK.get()
                        * (1.0D + (level - 1) * LiziEnchantmentsConfig.SEISMIC_SLAM_DAMAGE_SCALE_PER_LEVEL.get())
        );

        // 3. 扫描并震击范围内合法生物（线性衰减：中心 100%，边缘 50%）
        Vec3 center = slammer.position();
        double radiusSqr = radius * radius;
        AABB searchBox = slammer.getBoundingBox().inflate(radius, Math.max(2.5D, radius * 0.5D), radius);
        List<LivingEntity> targets = serverLevel.getEntitiesOfClass(
                LivingEntity.class,
                searchBox,
                candidate -> candidate.distanceToSqr(center) <= radiusSqr && isValidTarget(slammer, candidate)
        );

        DamageSource slamSource = slammer instanceof Player player
                ? slammer.damageSources().playerAttack(player)
                : slammer.damageSources().mobAttack(slammer);

        for (LivingEntity target : targets) {
            double dist = Math.sqrt(target.distanceToSqr(center));
            double falloff = 1.0D - 0.5D * Mth.clamp(dist / Math.max(0.01D, radius), 0.0D, 1.0D);
            float damage = (float) (baseDamage * falloff);
            if (damage > 0.0F) {
                target.hurt(slamSource, damage);
            }

            // 向外且略微向上的冲击波击飞
            double kbRes = Mth.clamp(target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.0D, 1.0D);
            Vec3 away = target.position().subtract(center);
            Vec3 horiz = new Vec3(away.x, 0.0D, away.z);
            if (horiz.lengthSqr() < 1.0E-5D) {
                double angle = serverLevel.random.nextDouble() * Math.PI * 2.0D;
                horiz = new Vec3(Math.cos(angle), 0.0D, Math.sin(angle));
            } else {
                horiz = horiz.normalize();
            }

            double horizStrength = (0.6D + 0.22D * level) * falloff * (1.0D - kbRes);
            double vertStrength = (0.36D + 0.08D * level) * falloff * (1.0D - kbRes * 0.5D);
            target.push(horiz.x * horizStrength, vertStrength, horiz.z * horizStrength);
            target.hurtMarked = true;
        }

        // 4. 播放 1.21.1 重锤砸地音效、环形粒子并广播纯客户端地面方块涟漪动效
        spawnSlamEffects(serverLevel, slammer, center, radius, distance);
        if (LiziEnchantmentsConfig.SEISMIC_SLAM_ENABLE_BLOCK_RIPPLE_EFFECT.get()) {
            PacketDistributor.sendToPlayersNear(
                    serverLevel,
                    null,
                    center.x,
                    center.y,
                    center.z,
                    Math.max(48.0D, radius + 32.0D),
                    new SeismicRipplePayload(slammer.getOnPos(), (float) radius)
            );
        }
    }

    private static boolean isValidTarget(LivingEntity slammer, LivingEntity candidate) {
        if (candidate == slammer || !candidate.isAlive() || candidate.isRemoved()) {
            return false;
        }
        if (candidate.isSpectator() || candidate.isInvulnerable() || !candidate.isAttackable()) {
            return false;
        }
        if (candidate instanceof Player targetPlayer && (targetPlayer.isCreative() || targetPlayer.isSpectator())) {
            return false;
        }
        if (slammer.isAlliedTo(candidate) || candidate.isAlliedTo(slammer)) {
            return false;
        }
        if (slammer instanceof Player slamPlayer && candidate instanceof Player targetPlayer
                && !slamPlayer.canHarmPlayer(targetPlayer)) {
            return false;
        }
        if (candidate instanceof OwnableEntity ownable && ownable.getOwnerUUID() != null) {
            return false;
        }
        if (LiziEnchantmentsConfig.SEISMIC_SLAM_HOSTILE_ONLY.get() && !(candidate instanceof Enemy)) {
            return false;
        }
        return true;
    }

    private static void spawnSlamEffects(
            ServerLevel level,
            LivingEntity slammer,
            Vec3 center,
            double radius,
            double fallDistance
    ) {
        SoundEvent smashSound = fallDistance >= HEAVY_SMASH_FALL_THRESHOLD
                ? SoundEvents.MACE_SMASH_GROUND_HEAVY
                : SoundEvents.MACE_SMASH_GROUND;
        level.playSound(null, center.x, center.y, center.z, smashSound, SoundSource.PLAYERS, 1.0F, 0.95F);

        BlockPos groundPos = slammer.getOnPos();
        BlockState groundState = level.getBlockState(groundPos);
        if (groundState.isAir()) {
            groundState = level.getBlockState(groundPos.below());
        }

        int ringSteps = Mth.clamp((int) Math.round(radius * 7.0D), 16, 48);
        BlockParticleOption blockParticle = !groundState.isAir()
                ? new BlockParticleOption(ParticleTypes.BLOCK, groundState)
                : null;

        for (int i = 0; i < ringSteps; i++) {
            double angle = (Math.PI * 2.0D * i) / ringSteps;
            double cos = Math.cos(angle);
            double sin = Math.sin(angle);

            double px = center.x + cos * radius * 0.85D;
            double pz = center.z + sin * radius * 0.85D;
            double py = center.y + 0.15D;

            if (blockParticle != null) {
                level.sendParticles(blockParticle, px, py, pz, 2, 0.15D, 0.1D, 0.15D, 0.18D);
            }
            level.sendParticles(ParticleTypes.CLOUD,
                    center.x + cos * radius * 0.55D,
                    py,
                    center.z + sin * radius * 0.55D,
                    1,
                    cos * 0.15D,
                    0.05D,
                    sin * 0.15D,
                    0.08D);
        }
    }
}
