package com.lizi.enchantments.event;

import com.lizi.enchantments.attachment.GrappleHookAttachment;
import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.registry.ModAttachments;
import com.lizi.enchantments.registry.ModEnchantments;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * 「立体机动钓竿 (lizi_enchantments:grappling)」运行时事件处理器。
 * 1. 抛钩强化：放大带附魔钓竿甩出的 FishingHook 初速度并挂载 GrappleHookAttachment；
 * 2. 实心方块锚定：钩中实心方块时固定锚点并启用 isNoGravity()（原版同步标志位），
 *    在服务端与客户端共同抵消 FishingHook 硬编码的 -0.03 重力下坠，方块被破坏时自动脱钩；
 * 3. 收杆立体机动弹射：锚定方块或勾中生物（开启 pullPlayerToMob）时高速牵引玩家并设置 hurtMarked = true，
 *    同步赋予短暂落地免摔伤保护与钓竿冷却。
 */
public final class GrapplingHandler {
    private static final double MAX_LAUNCH_Y_SPEED = 1.85D;
    private static final double MIN_LAUNCH_Y_SPEED = -1.6D;

    /** 玩家立体机动弹射后的短暂免摔伤保护截止时间戳 */
    private static final Map<UUID, Long> FALL_IMMUNITY_END_TICK = new ConcurrentHashMap<>();

    private GrapplingHandler() {
    }

    public static void onServerStopping(ServerStoppingEvent event) {
        FALL_IMMUNITY_END_TICK.clear();
    }

    /**
     * 抛钩加入世界时检测玩家手持钓竿上的 grappling 附魔并放大初速度。
     */
    public static void onEntityJoinLevel(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof FishingHook hook)) {
            return;
        }
        if (!LiziEnchantmentsConfig.GRAPPLING.isEnabled()) {
            return;
        }
        Player owner = hook.getPlayerOwner();
        if (owner == null) {
            return;
        }

        int level = Math.max(
                ModEnchantments.getEnchantmentLevel(owner.getMainHandItem(), ModEnchantments.GRAPPLING),
                ModEnchantments.getEnchantmentLevel(owner.getOffhandItem(), ModEnchantments.GRAPPLING)
        );
        if (level <= 0) {
            return;
        }

        hook.setData(ModAttachments.GRAPPLE_HOOK_DATA, new GrappleHookAttachment(level, false, null, Vec3.ZERO));
        double castMult = LiziEnchantmentsConfig.GRAPPLING_CAST_SPEED_MULTIPLIER.get();
        if (castMult > 1.0D) {
            hook.setDeltaMovement(hook.getDeltaMovement().scale(castMult));
            hook.hurtMarked = true;
        }
    }

    /**
     * 钩中实心方块时将其锚定在撞击表面，播放金属咬合音效与火花粒子。
     */
    public static void onProjectileImpact(ProjectileImpactEvent event) {
        if (!(event.getProjectile() instanceof FishingHook hook)
                || hook.level().isClientSide()
                || !(hook.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (!LiziEnchantmentsConfig.GRAPPLING.isEnabled() || !hook.hasData(ModAttachments.GRAPPLE_HOOK_DATA)) {
            return;
        }

        GrappleHookAttachment data = hook.getData(ModAttachments.GRAPPLE_HOOK_DATA);
        if (data.isStuck()) {
            event.setCanceled(true);
            return;
        }

        if (!(event.getRayTraceResult() instanceof BlockHitResult blockHit)) {
            return;
        }

        BlockPos hitBlockPos = blockHit.getBlockPos();
        BlockState state = serverLevel.getBlockState(hitBlockPos);
        if (state.isAir()
                || !state.getFluidState().isEmpty()
                || state.getCollisionShape(serverLevel, hitBlockPos).isEmpty()) {
            return;
        }

        Vec3 hitLoc = blockHit.getLocation();
        data.anchorAt(hitBlockPos, hitLoc);
        hook.setNoGravity(true);
        hook.setPos(hitLoc);
        hook.setDeltaMovement(Vec3.ZERO);
        hook.hurtMarked = true;
        event.setCanceled(true);

        serverLevel.playSound(null, hitLoc.x, hitLoc.y, hitLoc.z,
                SoundEvents.CHAIN_PLACE, SoundSource.PLAYERS, 1.0F, 1.45F);
        serverLevel.playSound(null, hitLoc.x, hitLoc.y, hitLoc.z,
                SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.28F, 1.9F);
        serverLevel.sendParticles(ParticleTypes.CRIT, hitLoc.x, hitLoc.y, hitLoc.z,
                8, 0.12D, 0.12D, 0.12D, 0.08D);
    }

    /**
     * 保持锚定鱼钩在墙面/天花板上纹丝不动（原版 FishingHook#tick 会硬编码叠加 -0.03 重力），
     * 若被锚定方块被挖掉则自动脱钩恢复重力。
     */
    public static void onEntityTickPost(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof FishingHook hook)) {
            return;
        }

        if (hook.level().isClientSide()) {
            // 客户端通过原版同步的 isNoGravity() 识别锚定态，消除鱼漂视觉下坠抖动
            if (hook.isNoGravity()) {
                hook.setPos(hook.xo, hook.yo, hook.zo);
                hook.setDeltaMovement(Vec3.ZERO);
            }
            return;
        }

        if (!(hook.level() instanceof ServerLevel serverLevel) || !hook.hasData(ModAttachments.GRAPPLE_HOOK_DATA)) {
            return;
        }

        GrappleHookAttachment data = hook.getData(ModAttachments.GRAPPLE_HOOK_DATA);
        if (!data.isStuck()) {
            return;
        }

        BlockPos stuckPos = data.getStuckPos();
        if (stuckPos == null
                || serverLevel.getBlockState(stuckPos).getCollisionShape(serverLevel, stuckPos).isEmpty()) {
            data.clearAnchor();
            hook.setNoGravity(false);
            return;
        }

        Vec3 anchor = data.getStuckHitPos();
        hook.setPos(anchor);
        hook.setDeltaMovement(Vec3.ZERO);
    }

    /**
     * 右键收杆触发立体机动弹射。
     */
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (!LiziEnchantmentsConfig.GRAPPLING.isEnabled()) {
            return;
        }

        Player player = event.getEntity();
        ItemStack stack = event.getItemStack();
        int level = ModEnchantments.getEnchantmentLevel(stack, ModEnchantments.GRAPPLING);
        if (level <= 0 || player.fishing == null || player.getCooldowns().isOnCooldown(stack.getItem())) {
            return;
        }

        FishingHook hook = player.fishing;
        boolean pullToMob = LiziEnchantmentsConfig.GRAPPLING_PULL_PLAYER_TO_MOB.get();

        if (event.getLevel().isClientSide()) {
            boolean clientStuck = hook.isNoGravity();
            boolean clientHookedLiving = pullToMob && hook.getHookedIn() instanceof LivingEntity;
            if (clientStuck || clientHookedLiving) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
            }
            return;
        }

        if (!(event.getLevel() instanceof ServerLevel serverLevel)) {
            return;
        }

        GrappleHookAttachment data = hook.hasData(ModAttachments.GRAPPLE_HOOK_DATA)
                ? hook.getData(ModAttachments.GRAPPLE_HOOK_DATA)
                : null;
        boolean stuck = data != null && data.isStuck();
        Entity hookedEntity = hook.getHookedIn();
        boolean hookedLiving = pullToMob && hookedEntity instanceof LivingEntity living && living.isAlive();

        if (!stuck && !hookedLiving) {
            return;
        }

        Vec3 targetPoint = hookedLiving
                ? hookedEntity.getBoundingBox().getCenter()
                : (data != null ? data.getStuckHitPos() : hook.position());
        Vec3 delta = targetPoint.subtract(player.getEyePosition());
        Vec3 dir = delta.lengthSqr() > 1.0E-4D ? delta.normalize() : player.getLookAngle().normalize();

        double pullSpeed = LiziEnchantmentsConfig.GRAPPLING_PULL_SPEED_BASE.get()
                + (level - 1) * LiziEnchantmentsConfig.GRAPPLING_PULL_SPEED_PER_LEVEL.get();
        double upwardBoost = LiziEnchantmentsConfig.GRAPPLING_UPWARD_BOOST.get();

        double vx = dir.x * pullSpeed;
        double vy = Mth.clamp(dir.y * pullSpeed + upwardBoost, MIN_LAUNCH_Y_SPEED, MAX_LAUNCH_Y_SPEED);
        double vz = dir.z * pullSpeed;

        player.setDeltaMovement(vx, vy, vz);
        player.hurtMarked = true;
        player.resetFallDistance();

        if (LiziEnchantmentsConfig.GRAPPLING_NEGATE_NEXT_FALL_DAMAGE.get()) {
            int protectionTicks = LiziEnchantmentsConfig.GRAPPLING_FALL_PROTECTION_TICKS.get();
            if (protectionTicks > 0) {
                FALL_IMMUNITY_END_TICK.put(player.getUUID(), serverLevel.getGameTime() + protectionTicks);
            }
        }

        if (!player.hasInfiniteMaterials()) {
            stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(event.getHand()));
        }

        serverLevel.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.FISHING_BOBBER_RETRIEVE, SoundSource.PLAYERS, 1.0F, 1.35F);
        serverLevel.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.BREEZE_JUMP, SoundSource.PLAYERS, 0.85F, 1.15F);
        serverLevel.sendParticles(ParticleTypes.CLOUD,
                player.getX(), player.getY() + 0.2D, player.getZ(),
                10, 0.3D, 0.1D, 0.3D, 0.08D);

        hook.discard();
        int cooldown = LiziEnchantmentsConfig.GRAPPLING_COOLDOWN_TICKS.get();
        if (cooldown > 0) {
            player.getCooldowns().addCooldown(stack.getItem(), cooldown);
        }

        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }

    /**
     * 立体机动弹射后的短暂免摔伤保护（在 LOW 优先级结算，允许同时配合「天降震荡」触发震荡波且免疫剩余摔伤）。
     */
    public static void onLivingFall(LivingFallEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide() || !(entity.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        Long immuneUntil = FALL_IMMUNITY_END_TICK.remove(entity.getUUID());
        if (immuneUntil != null && serverLevel.getGameTime() <= immuneUntil) {
            event.setDamageMultiplier(0.0F);
        }
    }
}
