package com.lizi.enchantments.event;

import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.network.EarthWaveRipplePayload;
import com.lizi.enchantments.registry.ModEnchantments;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 「翻江倒海 (lizi_enchantments:earth_wave)」运行时事件处理器。
 * - 主手持有带该附魔的锄头非潜行右键时（潜行保留原版耕地功能），沿玩家水平朝向释放贴地推进的直线地面波浪；
 * - 每 2 Tick 推进 1 格并自动贴合 ±1 格地形起伏，通过 EarthWaveRipplePayload 复用客户端涟漪渲染器依次拱起一排方块；
 * - 命中波峰范围内的合法生物时结算伤害并向上略向前掀飞。
 */
public final class EarthWaveHandler {
    private static final int STEP_INTERVAL_TICKS = 2;
    private static final int[] TERRAIN_Y_OFFSETS = {1, 0, -1};

    private static final List<ActiveEarthWave> ACTIVE_WAVES = new ArrayList<>();

    private EarthWaveHandler() {
    }

    public static void onServerStopping(ServerStoppingEvent event) {
        ACTIVE_WAVES.clear();
    }

    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (tryCastEarthWave(event.getLevel(), event.getEntity(), event.getHand(), event.getItemStack())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (tryCastEarthWave(event.getLevel(), event.getEntity(), event.getHand(), event.getItemStack())) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    private static boolean tryCastEarthWave(Level level, Player player, InteractionHand hand, ItemStack stack) {
        if (hand != InteractionHand.MAIN_HAND || !LiziEnchantmentsConfig.EARTH_WAVE.isEnabled()) {
            return false;
        }
        // 潜行时保留原版锄头耕地交互，不抢占日常种田
        if (player.isShiftKeyDown() || player.isSpectator()) {
            return false;
        }
        int levelEnch = ModEnchantments.getEnchantmentLevel(stack, ModEnchantments.EARTH_WAVE);
        if (levelEnch <= 0 || player.getCooldowns().isOnCooldown(stack.getItem())) {
            return false;
        }

        Vec3 look = player.getLookAngle();
        Vec3 forward = new Vec3(look.x, 0.0D, look.z);
        if (forward.lengthSqr() < 1.0E-4D) {
            float yawRad = player.getYRot() * Mth.DEG_TO_RAD;
            forward = new Vec3(-Mth.sin(yawRad), 0.0D, Mth.cos(yawRad));
        }
        forward = forward.normalize();

        double startX = player.getX() + forward.x * 1.2D;
        double startZ = player.getZ() + forward.z * 1.2D;
        BlockPos startSurface = findSurfaceAt(level, Mth.floor(startX), Mth.floor(player.getY() - 0.1D), Mth.floor(startZ), 2);
        if (startSurface == null) {
            return false;
        }

        if (level.isClientSide()) {
            return true;
        }

        if (!(level instanceof ServerLevel serverLevel)) {
            return false;
        }

        int totalRange = LiziEnchantmentsConfig.EARTH_WAVE_RANGE_BASE.get()
                + (levelEnch - 1) * LiziEnchantmentsConfig.EARTH_WAVE_RANGE_PER_LEVEL.get();
        double widthRadius = LiziEnchantmentsConfig.EARTH_WAVE_WIDTH_RADIUS.get();
        float damage = (float) (LiziEnchantmentsConfig.EARTH_WAVE_DAMAGE_BASE.get()
                + (levelEnch - 1) * LiziEnchantmentsConfig.EARTH_WAVE_DAMAGE_PER_LEVEL.get());
        double knockUp = LiziEnchantmentsConfig.EARTH_WAVE_KNOCK_UP_VELOCITY.get();

        ACTIVE_WAVES.add(new ActiveEarthWave(
                serverLevel,
                player.getUUID(),
                startX,
                startZ,
                startSurface.getY(),
                forward.x,
                forward.z,
                totalRange,
                widthRadius,
                damage,
                knockUp
        ));

        int durabilityCost = LiziEnchantmentsConfig.EARTH_WAVE_DURABILITY_COST.get();
        if (durabilityCost > 0 && !player.hasInfiniteMaterials()) {
            stack.hurtAndBreak(durabilityCost, player, LivingEntity.getSlotForHand(hand));
        }

        int cooldown = LiziEnchantmentsConfig.EARTH_WAVE_COOLDOWN_TICKS.get();
        if (cooldown > 0) {
            player.getCooldowns().addCooldown(stack.getItem(), cooldown);
        }

        serverLevel.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.MACE_SMASH_GROUND, SoundSource.PLAYERS, 0.45F, 1.15F);
        return true;
    }

    public static void onServerTickPost(ServerTickEvent.Post event) {
        if (ACTIVE_WAVES.isEmpty()) {
            return;
        }
        Iterator<ActiveEarthWave> it = ACTIVE_WAVES.iterator();
        while (it.hasNext()) {
            ActiveEarthWave wave = it.next();
            if (!wave.tick()) {
                it.remove();
            }
        }
    }

    @Nullable
    private static BlockPos findSurfaceAt(Level level, int x, int baseY, int z, int maxDeltaY) {
        for (int dy = maxDeltaY; dy >= -maxDeltaY; dy--) {
            BlockPos pos = new BlockPos(x, baseY + dy, z);
            if (isExposedSolidGround(level, pos)) {
                return pos;
            }
        }
        return null;
    }

    private static boolean isExposedSolidGround(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir()
                || !state.getFluidState().isEmpty()
                || state.getCollisionShape(level, pos).isEmpty()) {
            return false;
        }
        BlockState above = level.getBlockState(pos.above());
        return above.getCollisionShape(level, pos.above()).isEmpty();
    }

    private static boolean isValidWaveTarget(@Nullable Entity owner, Set<UUID> alreadyHit, LivingEntity candidate) {
        if (!candidate.isAlive() || candidate.isRemoved() || alreadyHit.contains(candidate.getUUID())) {
            return false;
        }
        if (candidate.isSpectator() || candidate.isInvulnerable() || !candidate.isAttackable()) {
            return false;
        }
        if (candidate instanceof Player targetPlayer && (targetPlayer.isCreative() || targetPlayer.isSpectator())) {
            return false;
        }
        if (owner != null) {
            if (candidate == owner || candidate.getUUID().equals(owner.getUUID())) {
                return false;
            }
            if (owner.isAlliedTo(candidate) || candidate.isAlliedTo(owner)) {
                return false;
            }
            if (owner instanceof Player ownerPlayer && candidate instanceof Player targetPlayer
                    && !ownerPlayer.canHarmPlayer(targetPlayer)) {
                return false;
            }
        }
        if (candidate instanceof OwnableEntity ownable && ownable.getOwnerUUID() != null) {
            return false;
        }
        if (LiziEnchantmentsConfig.EARTH_WAVE_HOSTILE_ONLY.get() && !(candidate instanceof Enemy)) {
            return false;
        }
        return true;
    }

    private static final class ActiveEarthWave {
        private final ServerLevel level;
        private final UUID ownerUuid;
        private final double originX;
        private final double originZ;
        private int currentY;
        private final double dirX;
        private final double dirZ;
        private final double perpX;
        private final double perpZ;
        private final int maxSteps;
        private final double widthRadius;
        private final float damage;
        private final double knockUpVelocity;
        private final Set<UUID> hitEntities = new HashSet<>();

        private int step = 0;
        private int tickCounter = 0;

        ActiveEarthWave(
                ServerLevel level,
                UUID ownerUuid,
                double originX,
                double originZ,
                int startY,
                double dirX,
                double dirZ,
                int maxSteps,
                double widthRadius,
                float damage,
                double knockUpVelocity
        ) {
            this.level = level;
            this.ownerUuid = ownerUuid;
            this.originX = originX;
            this.originZ = originZ;
            this.currentY = startY;
            this.dirX = dirX;
            this.dirZ = dirZ;
            this.perpX = -dirZ;
            this.perpZ = dirX;
            this.maxSteps = maxSteps;
            this.widthRadius = widthRadius;
            this.damage = damage;
            this.knockUpVelocity = knockUpVelocity;
        }

        boolean tick() {
            if (!LiziEnchantmentsConfig.EARTH_WAVE.isEnabled() || this.step >= this.maxSteps) {
                return false;
            }
            if (this.tickCounter++ % STEP_INTERVAL_TICKS != 0) {
                return true;
            }

            double cx = this.originX + this.dirX * this.step;
            double cz = this.originZ + this.dirZ * this.step;
            int centerBlockX = Mth.floor(cx);
            int centerBlockZ = Mth.floor(cz);

            // 沿中心线自动贴合 ±1 格地形起伏，遇 >=2 格高墙或深崖即停止推进
            BlockPos centerSurface = null;
            for (int dy : TERRAIN_Y_OFFSETS) {
                BlockPos candidate = new BlockPos(centerBlockX, this.currentY + dy, centerBlockZ);
                if (isExposedSolidGround(this.level, candidate)) {
                    centerSurface = candidate;
                    break;
                }
            }
            if (centerSurface == null) {
                return false;
            }
            this.currentY = centerSurface.getY();

            // 收集当前横排地表方块（排除 BlockEntity），同步客户端绘制波浪拱起
            Set<BlockPos> rowSet = new HashSet<>();
            int lateralSteps = Math.max(1, Mth.ceil(this.widthRadius));
            for (int lat = -lateralSteps; lat <= lateralSteps; lat++) {
                double sampleDist = lat * 0.85D;
                if (Math.abs(sampleDist) > this.widthRadius + 0.25D) {
                    continue;
                }
                int bx = Mth.floor(cx + this.perpX * sampleDist);
                int bz = Mth.floor(cz + this.perpZ * sampleDist);
                for (int dy : TERRAIN_Y_OFFSETS) {
                    BlockPos p = new BlockPos(bx, this.currentY + dy, bz);
                    BlockState st = this.level.getBlockState(p);
                    if (isExposedSolidGround(this.level, p) && !st.hasBlockEntity()) {
                        rowSet.add(p.immutable());
                        break;
                    }
                }
            }

            if (!rowSet.isEmpty()) {
                List<BlockPos> rowList = new ArrayList<>(rowSet);
                PacketDistributor.sendToPlayersNear(
                        this.level,
                        null,
                        cx,
                        this.currentY + 1.0D,
                        cz,
                        48.0D,
                        new EarthWaveRipplePayload(rowList, (float) this.dirX, (float) this.dirZ, 0.44F)
                );

                BlockState centerState = this.level.getBlockState(centerSurface);
                BlockParticleOption debris = new BlockParticleOption(ParticleTypes.BLOCK, centerState);
                for (BlockPos p : rowList) {
                    this.level.sendParticles(debris,
                            p.getX() + 0.5D, p.getY() + 1.05D, p.getZ() + 0.5D,
                            4, 0.25D, 0.1D, 0.25D, 0.14D);
                }
                this.level.sendParticles(ParticleTypes.CLOUD,
                        cx, this.currentY + 1.15D, cz,
                        2, 0.35D, 0.1D, 0.35D, 0.04D);
            }

            this.level.playSound(null, cx, this.currentY + 1.0D, cz,
                    SoundEvents.GRAVEL_BREAK, SoundSource.PLAYERS, 0.7F, 0.72F);
            if (this.step % 2 == 0) {
                this.level.playSound(null, cx, this.currentY + 1.0D, cz,
                        SoundEvents.MACE_SMASH_GROUND, SoundSource.PLAYERS, 0.26F, 1.3F);
            }

            // 扫描当前波峰范围内合法生物并伤害掀飞
            Entity owner = this.level.getEntity(this.ownerUuid);
            AABB waveBox = new AABB(
                    cx - this.widthRadius,
                    this.currentY - 0.5D,
                    cz - this.widthRadius,
                    cx + this.widthRadius,
                    this.currentY + 2.6D,
                    cz + this.widthRadius
            );
            List<LivingEntity> victims = this.level.getEntitiesOfClass(
                    LivingEntity.class,
                    waveBox,
                    candidate -> isValidWaveTarget(owner, this.hitEntities, candidate)
            );

            DamageSource waveDamageSource;
            if (owner instanceof Player ownerPlayer) {
                waveDamageSource = this.level.damageSources().playerAttack(ownerPlayer);
            } else if (owner instanceof LivingEntity ownerLiving) {
                waveDamageSource = this.level.damageSources().mobAttack(ownerLiving);
            } else {
                waveDamageSource = this.level.damageSources().magic();
            }

            for (LivingEntity victim : victims) {
                this.hitEntities.add(victim.getUUID());
                if (this.damage > 0.0F) {
                    victim.hurt(waveDamageSource, this.damage);
                }
                Vec3 prev = victim.getDeltaMovement();
                victim.setDeltaMovement(
                        prev.x * 0.3D + this.dirX * 0.38D,
                        this.knockUpVelocity,
                        prev.z * 0.3D + this.dirZ * 0.38D
                );
                victim.hurtMarked = true;
            }

            this.step++;
            return this.step < this.maxSteps;
        }
    }
}
