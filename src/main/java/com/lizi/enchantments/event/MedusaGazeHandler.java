package com.lizi.enchantments.event;

import com.lizi.enchantments.attachment.PetrifiedAttachment;
import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.registry.ModAttachments;
import com.lizi.enchantments.registry.ModEnchantments;
import com.lizi.enchantments.util.LiziEntityHelper;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * 「木头人 (lizi_enchantments:medusa_gaze)」运行时事件处理器。
 * - 严禁使用 setNoAi(true)，采用短周期（6 Tick）自动过期、不持久化的 PetrifiedAttachment 杜绝崩服残留；
 * - 玩家潜行并正眼直视（夹角 <= coneAngleDegrees 且无墙体遮挡）时，持续刷新最多 maxTargets 只合法 Mob 的石化状态；
 * - 石化期间锁死坐标、姿态、导航、目标切换、苦力怕引信与近战伤害，移开视线/松开潜行后 0.3 秒无缝恢复。
 */
public final class MedusaGazeHandler {
    private static final int PETRIFY_REFRESH_TICKS = 6;
    private static final int SCAN_INTERVAL_TICKS = 2;

    /** 玩家持续石化怪物累计刻数，用于按 helmetDurabilityIntervalTicks 扣除头盔耐久 */
    private static final Map<UUID, Integer> HELMET_WEAR_TICKS = new ConcurrentHashMap<>();

    private MedusaGazeHandler() {
    }

    public static void onServerStopping(ServerStoppingEvent event) {
        HELMET_WEAR_TICKS.clear();
    }

    /**
     * 每 2 Tick 扫描潜行且穿戴 medusa_gaze 头盔的玩家视线锥形范围内无遮挡目标并刷新石化状态。
     */
    public static void onPlayerTickPost(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide() || !(player.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (player.tickCount % SCAN_INTERVAL_TICKS != 0 || !LiziEnchantmentsConfig.MEDUSA_GAZE.isEnabled()) {
            return;
        }
        if (!player.isAlive() || player.isSpectator() || !player.isShiftKeyDown()) {
            return;
        }

        ItemStack helmet = player.getItemBySlot(EquipmentSlot.HEAD);
        int level = ModEnchantments.getEnchantmentLevel(helmet, ModEnchantments.MEDUSA_GAZE);
        if (level <= 0) {
            return;
        }

        double range = LiziEnchantmentsConfig.MEDUSA_GAZE_RANGE_BASE.get()
                + (level - 1) * LiziEnchantmentsConfig.MEDUSA_GAZE_RANGE_PER_LEVEL.get();
        double rangeSqr = range * range;
        double cosLimit = Math.cos(Math.toRadians(LiziEnchantmentsConfig.MEDUSA_GAZE_CONE_ANGLE_DEGREES.get()));
        int maxTargets = LiziEnchantmentsConfig.MEDUSA_GAZE_MAX_TARGETS_BASE.get()
                + (level - 1) * LiziEnchantmentsConfig.MEDUSA_GAZE_MAX_TARGETS_PER_LEVEL.get();

        Vec3 eyePos = player.getEyePosition();
        Vec3 lookVec = player.getLookAngle().normalize();
        AABB searchBox = player.getBoundingBox().inflate(range);

        List<Mob> mobs = serverLevel.getEntitiesOfClass(
                Mob.class,
                searchBox,
                mob -> mob.distanceToSqr(eyePos) <= rangeSqr && isEligibleGazeTarget(player, mob)
        );
        if (mobs.isEmpty()) {
            return;
        }

        List<GazeCandidate> matches = new ArrayList<>();
        for (Mob mob : mobs) {
            Vec3 toMob = mob.getBoundingBox().getCenter().subtract(eyePos);
            double distSqr = toMob.lengthSqr();
            if (distSqr < 1.0E-4D) {
                continue;
            }
            double dot = toMob.normalize().dot(lookVec);
            if (dot < cosLimit) {
                continue;
            }
            if (!player.hasLineOfSight(mob)) {
                continue;
            }
            matches.add(new GazeCandidate(mob, dot));
        }

        if (matches.isEmpty()) {
            return;
        }

        // 按与视线中心夹角升序（即 dot 降序）取前 maxTargets 个目标
        matches.sort(Comparator.comparingDouble(GazeCandidate::alignmentDot).reversed());
        int limit = Math.min(maxTargets, matches.size());

        for (int i = 0; i < limit; i++) {
            Mob mob = matches.get(i).mob();
            if (mob.hasData(ModAttachments.PETRIFIED_DATA) && mob.getData(ModAttachments.PETRIFIED_DATA).isActive()) {
                mob.getData(ModAttachments.PETRIFIED_DATA).refresh(PETRIFY_REFRESH_TICKS);
            } else {
                PetrifiedAttachment attachment = new PetrifiedAttachment(
                        PETRIFY_REFRESH_TICKS,
                        mob.position(),
                        mob.getYRot(),
                        mob.getYHeadRot(),
                        mob.yBodyRot,
                        mob.getXRot()
                );
                mob.setData(ModAttachments.PETRIFIED_DATA, attachment);
                mob.setDeltaMovement(Vec3.ZERO);
                mob.getNavigation().stop();
                mob.setTarget(null);
                if (mob instanceof Creeper creeper) {
                    creeper.setSwellDir(-1);
                }

                serverLevel.playSound(null, mob.getX(), mob.getY(), mob.getZ(),
                        SoundEvents.STONE_PLACE, SoundSource.PLAYERS, 0.85F, 0.72F);
                serverLevel.sendParticles(ParticleTypes.WHITE_ASH,
                        mob.getX(), mob.getY() + mob.getBbHeight() * 0.5D, mob.getZ(),
                        12, mob.getBbWidth() * 0.45D, mob.getBbHeight() * 0.45D, mob.getBbWidth() * 0.45D, 0.02D);
            }
        }

        // 持续定住怪物时按间隔消耗头盔耐久
        int interval = LiziEnchantmentsConfig.MEDUSA_GAZE_HELMET_DURABILITY_INTERVAL_TICKS.get();
        if (interval > 0 && !player.hasInfiniteMaterials()) {
            int accumulated = HELMET_WEAR_TICKS.getOrDefault(player.getUUID(), 0) + SCAN_INTERVAL_TICKS;
            if (accumulated >= interval) {
                HELMET_WEAR_TICKS.put(player.getUUID(), accumulated - interval);
                helmet.hurtAndBreak(1, player, EquipmentSlot.HEAD);
            } else {
                HELMET_WEAR_TICKS.put(player.getUUID(), accumulated);
            }
        }
    }

    /**
     * 每 Tick 维持被石化 Mob 的静止姿态并生成灰白石化粒子；6 Tick 未刷新则自动解冻。
     */
    public static void onEntityTickPost(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Mob mob) || mob.level().isClientSide()) {
            return;
        }
        if (!(mob.level() instanceof ServerLevel serverLevel) || !mob.hasData(ModAttachments.PETRIFIED_DATA)) {
            return;
        }

        PetrifiedAttachment data = mob.getData(ModAttachments.PETRIFIED_DATA);
        if (!mob.isAlive() || !LiziEnchantmentsConfig.MEDUSA_GAZE.isEnabled() || data.decrementRemainingTicks() <= 0) {
            mob.removeData(ModAttachments.PETRIFIED_DATA);
            return;
        }

        Vec3 lockedPos = data.getLockedPos();
        mob.setPos(lockedPos.x, lockedPos.y, lockedPos.z);
        mob.setDeltaMovement(Vec3.ZERO);
        mob.setYRot(data.getLockedYRot());
        mob.yRotO = data.getLockedYRot();
        mob.setYHeadRot(data.getLockedYHeadRot());
        mob.yHeadRotO = data.getLockedYHeadRot();
        mob.setYBodyRot(data.getLockedYBodyRot());
        mob.yBodyRotO = data.getLockedYBodyRot();
        mob.setXRot(data.getLockedXRot());
        mob.xRotO = data.getLockedXRot();
        mob.fallDistance = 0.0F;
        mob.getNavigation().stop();

        if (mob.getTarget() != null) {
            mob.setTarget(null);
        }
        if (mob instanceof Creeper creeper) {
            creeper.setSwellDir(-1);
        }

        if (mob.tickCount % 4 == 0) {
            serverLevel.sendParticles(ParticleTypes.WHITE_ASH,
                    mob.getX(), mob.getY() + mob.getBbHeight() * 0.55D, mob.getZ(),
                    3, mob.getBbWidth() * 0.45D, mob.getBbHeight() * 0.4D, mob.getBbWidth() * 0.45D, 0.01D);
            serverLevel.sendParticles(ParticleTypes.ASH,
                    mob.getX(), mob.getY() + mob.getBbHeight() * 0.45D, mob.getZ(),
                    2, mob.getBbWidth() * 0.4D, mob.getBbHeight() * 0.35D, mob.getBbWidth() * 0.4D, 0.01D);
        }
    }

    /**
     * 处于石化状态的 Mob 禁止获取或切换目标。
     */
    public static void onLivingChangeTarget(LivingChangeTargetEvent event) {
        if (!(event.getEntity() instanceof Mob mob) || mob.level().isClientSide()) {
            return;
        }
        if (mob.hasData(ModAttachments.PETRIFIED_DATA)
                && mob.getData(ModAttachments.PETRIFIED_DATA).isActive()
                && event.getNewAboutToBeSetTarget() != null) {
            event.setNewAboutToBeSetTarget(null);
        }
    }

    /**
     * 拦截石化 Mob 的近战伤害输出；若开启 unfreezeOnDamage，受击时立刻解除石化。
     */
    public static void onLivingIncomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide()) {
            return;
        }

        if (event.getSource().getDirectEntity() instanceof Mob directAttacker
                && directAttacker.hasData(ModAttachments.PETRIFIED_DATA)
                && directAttacker.getData(ModAttachments.PETRIFIED_DATA).isActive()) {
            event.setCanceled(true);
            return;
        }

        if (victim instanceof Mob mobVictim
                && LiziEnchantmentsConfig.MEDUSA_GAZE_UNFREEZE_ON_DAMAGE.get()
                && mobVictim.hasData(ModAttachments.PETRIFIED_DATA)
                && mobVictim.getData(ModAttachments.PETRIFIED_DATA).isActive()) {
            mobVictim.removeData(ModAttachments.PETRIFIED_DATA);
        }
    }

    private static boolean isEligibleGazeTarget(Player player, Mob candidate) {
        if (!candidate.isAlive() || candidate.isRemoved() || candidate.isSpectator() || candidate.isInvulnerable()) {
            return false;
        }
        if (!candidate.isAttackable()) {
            return false;
        }
        if (player.isAlliedTo(candidate) || candidate.isAlliedTo(player)) {
            return false;
        }
        if (candidate instanceof OwnableEntity ownable && ownable.getOwnerUUID() != null) {
            return false;
        }
        if (LiziEntityHelper.isBossOrProtected(candidate) && !LiziEnchantmentsConfig.MEDUSA_GAZE_ALLOW_BOSSES.get()) {
            return false;
        }
        if (LiziEnchantmentsConfig.MEDUSA_GAZE_HOSTILE_ONLY.get() && !(candidate instanceof Enemy)) {
            return false;
        }
        return true;
    }

    private record GazeCandidate(Mob mob, double alignmentDot) {
    }
}
