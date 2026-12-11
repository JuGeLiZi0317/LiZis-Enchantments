package com.lizi.enchantments.event;

import com.lizi.enchantments.attachment.ArrowFlightData;
import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.registry.ModAttachments;
import com.lizi.enchantments.registry.ModEnchantments;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.AbstractHurtingProjectile;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ShulkerBullet;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/**
 * 「完美弹反 (lizi_enchantments:parry)」运行时事件处理器。
 *
 * 设计要点（基于 MC 1.21.1 原版源码核实）：
 * 1. LivingEntity#isBlocking() 固定存在 5 Tick 举盾前摇，有效格挡时长计算为
 *    effectiveBlockTicks = Math.max(0, entity.getTicksUsingItem() - 5)。
 * 2. 原版 AbstractArrow/LargeFireball/SmallFireball/ShulkerBullet 在 hurt() 返回后
 *    会紧接着反冲降速或直接爆炸/discard()，因此通过 ProjectileImpactEvent 在命中前拦截投射物，
 *    避免原版逻辑覆盖反弹方向或提前销毁火球/潜影贝子弹。
 * 3. LivingShieldBlockEvent 负责全部近战攻击弹反（反伤、击退、眩晕、免盾牌耐久）及非标准投射物兜底。
 */
public final class ParryHandler {
    /** 原版 LivingEntity#isBlocking() 的举盾前摇刻数 */
    private static final int VANILLA_SHIELD_STARTUP_TICKS = 5;

    /** 服务端每实体弹反冷却截止时间戳，防止高频连点举盾刷弹反 */
    private static final Map<UUID, Long> PARRY_COOLDOWN_END_TICK = new ConcurrentHashMap<>();

    /** 防止双方互弹时出现递归反伤 */
    private static final ThreadLocal<Boolean> PARRY_REFLECTING = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private ParryHandler() {
    }

    public static void onServerStopping(ServerStoppingEvent event) {
        PARRY_COOLDOWN_END_TICK.clear();
    }

    /**
     * 优先在 ProjectileImpactEvent 拦截飞向正前方持盾玩家的投射物，
     * 阻止火球引爆、潜影贝子弹自毁或箭矢被原版 0.2x 反弹覆盖。
     */
    public static void onProjectileImpact(ProjectileImpactEvent event) {
        Projectile proj = event.getProjectile();
        if (proj.level().isClientSide() || !(proj.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (!(event.getRayTraceResult() instanceof EntityHitResult entityHit)) {
            return;
        }
        if (!(entityHit.getEntity() instanceof LivingEntity blocker) || !blocker.isAlive()) {
            return;
        }
        // 不弹反自己刚刚反弹出去或自己发射的投射物
        if (proj.getOwner() == blocker) {
            return;
        }

        int parryLevel = getActiveParryLevel(blocker, serverLevel);
        if (parryLevel <= 0) {
            return;
        }

        Vec3 incomingPos = proj.getDeltaMovement().lengthSqr() > 1.0E-5D
                ? proj.position().subtract(proj.getDeltaMovement())
                : proj.position();
        if (!isInShieldFrontArc(blocker, incomingPos)) {
            return;
        }

        // 取消原版命中逻辑（免伤、免盾牌耐久、阻止火球爆炸与潜影贝子弹自毁）
        event.setCanceled(true);
        recordParryCooldown(blocker, serverLevel);
        reflectProjectile(serverLevel, blocker, proj);

        serverLevel.broadcastEntityEvent(blocker, (byte) 29);
        playParryEffects(serverLevel, blocker, blocker.getEyePosition().add(blocker.getLookAngle().scale(0.85D)));
    }

    /**
     * 处理近战攻击完美弹反（击退、眩晕、反伤、免疫盾牌耐久），并作为未走 ProjectileImpactEvent 投射物的兜底。
     */
    public static void onLivingShieldBlock(LivingShieldBlockEvent event) {
        LivingEntity blocker = event.getEntity();
        if (blocker.level().isClientSide() || !(blocker.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (Boolean.TRUE.equals(PARRY_REFLECTING.get()) || !event.getBlocked()) {
            return;
        }

        int parryLevel = getActiveParryLevel(blocker, serverLevel);
        if (parryLevel <= 0) {
            return;
        }

        // 完美弹反成功：免疫本次盾牌耐久损耗并保持 100% 格挡伤害
        event.setShieldDamage(0.0F);
        event.setBlockedDamage(event.getOriginalBlockedDamage());
        recordParryCooldown(blocker, serverLevel);

        DamageSource source = event.getDamageSource();
        Entity direct = source.getDirectEntity();
        Entity attackerEntity = source.getEntity();

        if (direct == attackerEntity && attackerEntity instanceof LivingEntity attacker && attacker != blocker) {
            handleMeleeParry(serverLevel, blocker, attacker, event.getOriginalBlockedDamage(), parryLevel);
            Vec3 fxPos = blocker.getEyePosition().lerp(attacker.getEyePosition(), 0.45D);
            playParryEffects(serverLevel, blocker, fxPos);
        } else if (direct instanceof Projectile proj && proj.isAlive()) {
            reflectProjectile(serverLevel, blocker, proj);
            playParryEffects(serverLevel, blocker, proj.position());
        } else {
            playParryEffects(serverLevel, blocker, blocker.getEyePosition().add(blocker.getLookAngle().scale(0.85D)));
        }
    }

    private static void handleMeleeParry(
            ServerLevel level,
            LivingEntity blocker,
            LivingEntity attacker,
            float originalDamage,
            int parryLevel
    ) {
        double kb = LiziEnchantmentsConfig.PARRY_MELEE_KNOCKBACK_STRENGTH.get();
        if (kb > 0.0D) {
            attacker.knockback(kb, blocker.getX() - attacker.getX(), blocker.getZ() - attacker.getZ());
            attacker.hurtMarked = true;
        }

        int stunTicks = LiziEnchantmentsConfig.PARRY_STUN_DURATION_TICKS.get();
        if (stunTicks > 0) {
            // 缓慢 IV（amplifier=3）+ 虚弱 II（amplifier=1）模拟硬直眩晕
            attacker.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, stunTicks, 3));
            attacker.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, stunTicks, 1));
        }

        double reflectRatio = LiziEnchantmentsConfig.PARRY_MELEE_REFLECT_DAMAGE_RATIO.get()
                + (parryLevel - 1) * LiziEnchantmentsConfig.PARRY_MELEE_REFLECT_PER_LEVEL.get();
        float reflectDamage = (float) (originalDamage * reflectRatio);
        if (reflectDamage > 0.0F && attacker.isAlive()) {
            PARRY_REFLECTING.set(Boolean.TRUE);
            try {
                DamageSource reflectSource = blocker instanceof Player player
                        ? blocker.damageSources().playerAttack(player)
                        : blocker.damageSources().mobAttack(blocker);
                attacker.hurt(reflectSource, reflectDamage);
            } finally {
                PARRY_REFLECTING.set(Boolean.FALSE);
            }
        }
    }

    private static void reflectProjectile(ServerLevel level, LivingEntity blocker, Projectile proj) {
        double speedMult = LiziEnchantmentsConfig.PARRY_PROJECTILE_REFLECT_SPEED_MULTIPLIER.get();
        Entity originalOwner = proj.getOwner();

        Vec3 dir;
        if (originalOwner != null && originalOwner.isAlive() && originalOwner != blocker && originalOwner.level() == level) {
            Vec3 toOwner = originalOwner.getBoundingBox().getCenter().subtract(proj.position());
            dir = toOwner.lengthSqr() > 1.0E-5D ? toOwner.normalize() : blocker.getLookAngle().normalize();
        } else {
            dir = blocker.getLookAngle().normalize();
        }

        Vec3 launchPos = blocker.getEyePosition().add(dir.scale(blocker.getBbWidth() * 0.5D + 0.65D));

        if (proj instanceof ShulkerBullet) {
            // 潜影贝子弹的追踪目标为私有字段，通过公共构造函数生成锁定原发射者的新子弹实现精准反追踪
            if (originalOwner != null && originalOwner.isAlive() && originalOwner != blocker && originalOwner.level() == level) {
                ShulkerBullet reflected = new ShulkerBullet(level, blocker, originalOwner, Direction.Axis.Y);
                reflected.setPos(launchPos);
                double baseSpeed = Math.max(0.35D, proj.getDeltaMovement().length());
                reflected.setDeltaMovement(dir.scale(baseSpeed * speedMult));
                reflected.hasImpulse = true;
                level.addFreshEntity(reflected);
                proj.discard();
            } else {
                proj.setOwner(blocker);
                proj.setPos(launchPos);
                proj.setDeltaMovement(dir.scale(Math.max(0.45D, proj.getDeltaMovement().length()) * speedMult));
                proj.hasImpulse = true;
                proj.hurtMarked = true;
            }
            return;
        }

        if (proj instanceof AbstractHurtingProjectile hurting) {
            // 1.21.1 中火球/恶魂火球/凋灵之首沿 deltaMovement 方向叠加 accelerationPower 加速
            hurting.setOwner(blocker);
            hurting.setPos(launchPos);
            double baseSpeed = Math.max(0.65D, hurting.getDeltaMovement().length());
            Vec3 reflectedVel = dir.scale(baseSpeed * speedMult);
            hurting.setDeltaMovement(reflectedVel);
            hurting.accelerationPower = Mth.clamp(hurting.accelerationPower * speedMult, 0.1D, 0.6D);
            updateProjectileFacing(hurting, reflectedVel);
            hurting.hasImpulse = true;
            hurting.hurtMarked = true;
            return;
        }

        if (proj instanceof AbstractArrow arrow) {
            arrow.setOwner(blocker);
            arrow.setPos(launchPos);
            arrow.shakeTime = 0;
            arrow.setCritArrow(true);
            if (arrow.hasData(ModAttachments.ARROW_FLIGHT_DATA)) {
                ArrowFlightData data = arrow.getData(ModAttachments.ARROW_FLIGHT_DATA);
                data.setLanded(false);
            }
            double baseSpeed = Math.max(1.2D, arrow.getDeltaMovement().length());
            arrow.shoot(dir.x, dir.y, dir.z, (float) (baseSpeed * speedMult), 0.0F);
            arrow.hasImpulse = true;
            arrow.hurtMarked = true;
            return;
        }

        // 其他常规投射物（雪球、药水、风弹等）
        proj.setOwner(blocker);
        proj.setPos(launchPos);
        double baseSpeed = Math.max(0.9D, proj.getDeltaMovement().length());
        proj.shoot(dir.x, dir.y, dir.z, (float) (baseSpeed * speedMult), 0.0F);
        proj.hasImpulse = true;
        proj.hurtMarked = true;
    }

    private static int getActiveParryLevel(LivingEntity blocker, ServerLevel level) {
        if (!LiziEnchantmentsConfig.PARRY.isEnabled() || !blocker.isBlocking()) {
            return 0;
        }
        ItemStack shield = blocker.getUseItem();
        int parryLevel = ModEnchantments.getEnchantmentLevel(shield, ModEnchantments.PARRY);
        if (parryLevel <= 0) {
            return 0;
        }

        long now = level.getGameTime();
        if (now < PARRY_COOLDOWN_END_TICK.getOrDefault(blocker.getUUID(), 0L)) {
            return 0;
        }

        int effectiveBlockTicks = Math.max(0, blocker.getTicksUsingItem() - VANILLA_SHIELD_STARTUP_TICKS);
        int maxWindowTicks = LiziEnchantmentsConfig.PARRY_BASE_WINDOW_TICKS.get()
                + (parryLevel - 1) * LiziEnchantmentsConfig.PARRY_WINDOW_TICKS_PER_LEVEL.get();
        return effectiveBlockTicks <= maxWindowTicks ? parryLevel : 0;
    }

    private static void recordParryCooldown(LivingEntity blocker, ServerLevel level) {
        int cd = LiziEnchantmentsConfig.PARRY_COOLDOWN_TICKS.get();
        if (cd > 0) {
            PARRY_COOLDOWN_END_TICK.put(blocker.getUUID(), level.getGameTime() + cd);
        }
    }

    /**
     * 复用原版 LivingEntity#isDamageSourceBlocked 的水平前向点积判定，确保仅弹反来自盾牌正前方的投射物。
     */
    private static boolean isInShieldFrontArc(LivingEntity blocker, Vec3 sourcePos) {
        Vec3 view = blocker.calculateViewVector(0.0F, blocker.getYHeadRot());
        Vec3 toBlocker = sourcePos.vectorTo(blocker.position());
        Vec3 horiz = new Vec3(toBlocker.x, 0.0D, toBlocker.z);
        if (horiz.lengthSqr() < 1.0E-6D) {
            return true;
        }
        return horiz.normalize().dot(view) < 0.0D;
    }

    private static void updateProjectileFacing(Projectile proj, Vec3 vel) {
        double horiz = vel.horizontalDistance();
        if (horiz > 1.0E-5D || Math.abs(vel.y) > 1.0E-5D) {
            proj.setYRot((float) (Mth.atan2(vel.x, vel.z) * Mth.RAD_TO_DEG));
            proj.setXRot((float) (Mth.atan2(vel.y, horiz) * Mth.RAD_TO_DEG));
            proj.yRotO = proj.getYRot();
            proj.xRotO = proj.getXRot();
        }
    }

    private static void playParryEffects(ServerLevel level, LivingEntity blocker, Vec3 fxPos) {
        level.playSound(null, blocker.getX(), blocker.getY(), blocker.getZ(),
                SoundEvents.ANVIL_PLACE, SoundSource.PLAYERS, 0.55F, 1.85F);
        level.playSound(null, blocker.getX(), blocker.getY(), blocker.getZ(),
                SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 1.0F, 1.35F);
        level.sendParticles(ParticleTypes.CRIT, fxPos.x, fxPos.y, fxPos.z,
                16, 0.35D, 0.35D, 0.35D, 0.18D);
        level.sendParticles(ParticleTypes.FLAME, fxPos.x, fxPos.y, fxPos.z,
                8, 0.25D, 0.25D, 0.25D, 0.08D);
    }
}
