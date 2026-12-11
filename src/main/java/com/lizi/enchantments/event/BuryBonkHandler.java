package com.lizi.enchantments.event;

import com.lizi.enchantments.attachment.BuryBonkAttachment;
import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.registry.ModAttachments;
import com.lizi.enchantments.registry.ModEnchantments;
import com.lizi.enchantments.util.LiziEntityHelper;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * 「打地鼠 (lizi_enchantments:bury_bonk)」运行时事件处理器。
 * - 使用带附魔铲子满蓄力近战敲击站在松软地面（#minecraft:mineable/shovel）上的 Mob 时，
 *   将其半截身子拍入土中固定不动，只露出脑袋；
 * - 埋地期间默认免疫 IN_WALL 窒息伤害；到期或脚下方块被挖空时安全弹出回地面并写入防连控冷却。
 */
public final class BuryBonkHandler {
    /** 单个目标出洞后的防连续无限控制冷却截止时间戳 */
    private static final Map<UUID, Long> TARGET_COOLDOWN_END_TICK = new ConcurrentHashMap<>();

    private BuryBonkHandler() {
    }

    public static void onServerStopping(ServerStoppingEvent event) {
        TARGET_COOLDOWN_END_TICK.clear();
    }

    public static void onLivingDamagePost(LivingDamageEvent.Post event) {
        LivingEntity targetEntity = event.getEntity();
        if (targetEntity.level().isClientSide() || !(targetEntity.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (!LiziEnchantmentsConfig.BURY_BONK.isEnabled() || event.getNewDamage() <= 0.0F) {
            return;
        }

        DamageSource source = event.getSource();
        if (source.getDirectEntity() != source.getEntity() || !(source.getEntity() instanceof LivingEntity attacker)) {
            return;
        }
        int level = ModEnchantments.getEnchantmentLevel(attacker.getMainHandItem(), ModEnchantments.BURY_BONK);
        if (level <= 0) {
            return;
        }

        if (attacker instanceof Player player
                && LiziEnchantmentsConfig.BURY_BONK_REQUIRE_FULL_CHARGE.get()
                && player.getAttackStrengthScale(0.5F) < 0.9F) {
            return;
        }

        if (!(targetEntity instanceof Mob mob) || !mob.isAlive() || !mob.onGround()) {
            return;
        }
        if (mob.hasData(ModAttachments.BURY_BONK_DATA)) {
            return;
        }
        if (LiziEntityHelper.isBossOrProtected(mob) && !LiziEnchantmentsConfig.BURY_BONK_ALLOW_BOSSES.get()) {
            return;
        }

        long now = serverLevel.getGameTime();
        if (now < TARGET_COOLDOWN_END_TICK.getOrDefault(mob.getUUID(), 0L)) {
            return;
        }

        // 软土判定：仅当脚下方块命中 #minecraft:mineable/shovel 时可拍进土里
        BlockPos groundPos = mob.getOnPos();
        BlockState groundState = serverLevel.getBlockState(groundPos);
        if (!groundState.is(BlockTags.MINEABLE_WITH_SHOVEL) || groundState.getCollisionShape(serverLevel, groundPos).isEmpty()) {
            return;
        }

        Vec3 originalPos = mob.position();
        double buryDepth = Math.min(0.85D, mob.getBbHeight() * 0.55D);
        Vec3 buriedPos = originalPos.subtract(0.0D, buryDepth, 0.0D);
        int durationTicks = LiziEnchantmentsConfig.BURY_BONK_DURATION_BASE_TICKS.get()
                + (level - 1) * LiziEnchantmentsConfig.BURY_BONK_DURATION_PER_LEVEL_TICKS.get();

        mob.setData(ModAttachments.BURY_BONK_DATA, new BuryBonkAttachment(originalPos, buriedPos, groundPos, durationTicks));
        mob.getNavigation().stop();
        mob.setDeltaMovement(Vec3.ZERO);
        mob.teleportTo(serverLevel, buriedPos.x, buriedPos.y, buriedPos.z, Set.of(), mob.getYRot(), mob.getXRot());

        serverLevel.playSound(null, originalPos.x, originalPos.y, originalPos.z,
                SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.55F, 0.55F);
        serverLevel.playSound(null, originalPos.x, originalPos.y, originalPos.z,
                SoundEvents.SHOVEL_FLATTEN, SoundSource.PLAYERS, 1.0F, 0.9F);
        serverLevel.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, groundState),
                originalPos.x, originalPos.y + 0.15D, originalPos.z,
                20, 0.4D, 0.12D, 0.4D, 0.18D);
    }

    /**
     * 埋地期间默认免疫 IN_WALL 窒息伤害，避免直接憋死高血量怪物。
     */
    public static void onLivingIncomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide() || !LiziEnchantmentsConfig.BURY_BONK_PREVENT_SUFFOCATION.get()) {
            return;
        }
        if (event.getSource().is(DamageTypes.IN_WALL) && entity.hasData(ModAttachments.BURY_BONK_DATA)) {
            BuryBonkAttachment data = entity.getData(ModAttachments.BURY_BONK_DATA);
            if (data.isActive()) {
                event.setCanceled(true);
            }
        }
    }

    public static void onEntityTickPost(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Mob mob) || mob.level().isClientSide()) {
            return;
        }
        if (!(mob.level() instanceof ServerLevel serverLevel) || !mob.hasData(ModAttachments.BURY_BONK_DATA)) {
            return;
        }

        BuryBonkAttachment data = mob.getData(ModAttachments.BURY_BONK_DATA);
        if (!mob.isAlive()) {
            mob.removeData(ModAttachments.BURY_BONK_DATA);
            return;
        }

        BlockState groundState = serverLevel.getBlockState(data.getGroundPos());
        boolean groundRemoved = groundState.getCollisionShape(serverLevel, data.getGroundPos()).isEmpty();
        boolean expired = !LiziEnchantmentsConfig.BURY_BONK.isEnabled() || data.decrementRemainingTicks() <= 0;

        if (groundRemoved || expired) {
            Vec3 popPos = data.getOriginalPos();
            mob.removeData(ModAttachments.BURY_BONK_DATA);
            mob.teleportTo(serverLevel, popPos.x, popPos.y, popPos.z, Set.of(), mob.getYRot(), mob.getXRot());
            mob.setDeltaMovement(0.0D, 0.18D, 0.0D);

            int cooldown = LiziEnchantmentsConfig.BURY_BONK_COOLDOWN_TICKS.get();
            if (cooldown > 0) {
                TARGET_COOLDOWN_END_TICK.put(mob.getUUID(), serverLevel.getGameTime() + cooldown);
            }

            if (!groundState.isAir()) {
                serverLevel.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, groundState),
                        popPos.x, popPos.y + 0.15D, popPos.z,
                        16, 0.35D, 0.15D, 0.35D, 0.15D);
            }
            serverLevel.playSound(null, popPos.x, popPos.y, popPos.z,
                    SoundEvents.SHOVEL_FLATTEN, SoundSource.PLAYERS, 0.85F, 1.25F);
            return;
        }

        // 强制固定在下陷坐标并归零速度，防止跳出或被其他实体挤出
        Vec3 buriedPos = data.getBuriedPos();
        mob.setPos(buriedPos.x, buriedPos.y, buriedPos.z);
        mob.setDeltaMovement(Vec3.ZERO);
        mob.getNavigation().stop();
        mob.fallDistance = 0.0F;
    }
}
