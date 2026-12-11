package com.lizi.enchantments.entity;

import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.registry.ModEntities;
import com.lizi.enchantments.util.WeaponDamageHelper;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 剑仙诀（lizi_enchantments:sword_immortal）随身御剑主控实体。
 * - 不扣除主手剑，通过 DataComponents.CUSTOM_DATA 中的 lizi_immortal_token 追踪原剑。
 * - 维护玩家全局冷却与防多剑叠阵状态，在玩家后脑勺后方构建竖直扇形放射剑阵，并按波次节拍依次唤醒休整完毕的幻影剑出鞘。
 * - 自然计时结束时进入收剑归位演出（finishing），等待全部飞剑归位后再统一消散；
 *   遗失原剑/耐久不足/死亡/切维等异常情况仍立刻提前终止，且绝不缩短已有冷却。
 */
public class ImmortalSwordControllerEntity extends Entity {
    public static final String TOKEN_NBT_KEY = "lizi_immortal_token";
    private static final double BACK_OFFSET = 0.55D;
    private static final int FINISH_TIMEOUT_DEFAULT = 40;
    private static final Vec3 WORLD_UP = new Vec3(0.0D, 1.0D, 0.0D);

    private static final EntityDataAccessor<Float> DATA_BODY_YAW =
            SynchedEntityData.defineId(ImmortalSwordControllerEntity.class, EntityDataSerializers.FLOAT);

    /**
     * 服务端全局冷却与活跃主控索引：防止玩家切另一把不同材质的剑叠阵或绕过冷却。
     */
    private static final Map<UUID, Long> PLAYER_COOLDOWN_END_GAME_TIME = new ConcurrentHashMap<>();
    private static final Map<UUID, UUID> ACTIVE_CONTROLLER_BY_PLAYER = new ConcurrentHashMap<>();

    private ItemStack swordSnapshot = new ItemStack(Items.IRON_SWORD);
    @Nullable
    private UUID ownerUuid;
    @Nullable
    private UUID swordToken;
    private int immortalLevel = 1;
    private int remainingTicks = 120;
    private int launchCooldown = 4;
    private int launchSequence = 0;
    private boolean finishing = false;
    private int finishTimeoutTicks = 0;
    private boolean terminated = false;
    private final List<UUID> phantomUuids = new ArrayList<>();

    public ImmortalSwordControllerEntity(EntityType<? extends ImmortalSwordControllerEntity> entityType, Level level) {
        super(entityType, level);
        this.noPhysics = true;
    }

    public ImmortalSwordControllerEntity(
            Level level,
            Player owner,
            ItemStack swordSnapshot,
            int immortalLevel,
            int totalDurationTicks,
            UUID swordToken
    ) {
        this(ModEntities.IMMORTAL_SWORD_CONTROLLER.get(), level);
        this.ownerUuid = owner.getUUID();
        this.swordSnapshot = swordSnapshot.copy();
        this.immortalLevel = Math.max(1, immortalLevel);
        this.remainingTicks = Math.max(20, totalDurationTicks);
        this.swordToken = swordToken;
        this.launchCooldown = 4;
        this.entityData.set(DATA_BODY_YAW, owner.getYRot());
        this.setPos(computeDesiredAnchorPos(owner, owner.getYRot()));
    }

    // ==================== 静态冷却、防叠阵与令牌工具 ====================

    public static void clearServerCache() {
        PLAYER_COOLDOWN_END_GAME_TIME.clear();
        ACTIVE_CONTROLLER_BY_PLAYER.clear();
    }

    /**
     * 服务端/客户端通用的蓄力触发前置检查（客户端查 ItemCooldowns，服务端叠加全局冷却与防叠阵检查）。
     */
    public static boolean canPlayerStartSwordImmortal(Player player, ItemStack stack) {
        if (player.getCooldowns().isOnCooldown(stack.getItem())) {
            return false;
        }
        if (player.level() instanceof ServerLevel serverLevel) {
            UUID playerId = player.getUUID();
            long now = serverLevel.getGameTime();
            long cooldownEnd = PLAYER_COOLDOWN_END_GAME_TIME.getOrDefault(playerId, 0L);
            if (now < cooldownEnd) {
                return false;
            }
            UUID activeControllerId = ACTIVE_CONTROLLER_BY_PLAYER.get(playerId);
            if (activeControllerId != null) {
                Entity existing = findEntityAcrossLevels(serverLevel.getServer(), activeControllerId);
                if (existing instanceof ImmortalSwordControllerEntity controller && controller.isAlive() && !controller.terminated) {
                    return false;
                }
                ACTIVE_CONTROLLER_BY_PLAYER.remove(playerId, activeControllerId);
            }
        }
        return true;
    }

    public static void registerPlayerActivation(ServerPlayer player, ImmortalSwordControllerEntity controller, int totalDurationTicks) {
        UUID playerId = player.getUUID();
        long endGameTime = player.serverLevel().getGameTime() + totalDurationTicks;
        PLAYER_COOLDOWN_END_GAME_TIME.put(playerId, endGameTime);
        ACTIVE_CONTROLLER_BY_PLAYER.put(playerId, controller.getUUID());
    }

    public static void writeSwordToken(ItemStack stack, UUID token) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, tag -> tag.putString(TOKEN_NBT_KEY, token.toString()));
    }

    public static boolean hasMatchingToken(ItemStack stack, @Nullable UUID token) {
        if (stack == null || stack.isEmpty() || token == null) {
            return false;
        }
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        if (customData == null || customData.isEmpty() || !customData.contains(TOKEN_NBT_KEY)) {
            return false;
        }
        return token.toString().equals(customData.copyTag().getString(TOKEN_NBT_KEY));
    }

    public static void stripSwordToken(ItemStack stack, @Nullable UUID token) {
        if (stack == null || stack.isEmpty()) {
            return;
        }
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        if (customData == null || customData.isEmpty() || !customData.contains(TOKEN_NBT_KEY)) {
            return;
        }
        CompoundTag copy = customData.copyTag();
        if (token != null && !token.toString().equals(copy.getString(TOKEN_NBT_KEY))) {
            return;
        }
        copy.remove(TOKEN_NBT_KEY);
        if (copy.isEmpty()) {
            stack.remove(DataComponents.CUSTOM_DATA);
        } else {
            stack.set(DataComponents.CUSTOM_DATA, CustomData.of(copy));
        }
    }

    @Nullable
    public static ItemStack findTokenSwordInPlayer(Player player, @Nullable UUID token) {
        if (token == null) {
            return null;
        }
        ItemStack carried = player.containerMenu.getCarried();
        if (hasMatchingToken(carried, token)) {
            return carried;
        }
        for (ItemStack item : player.getInventory().offhand) {
            if (hasMatchingToken(item, token)) {
                return item;
            }
        }
        for (ItemStack item : player.getInventory().items) {
            if (hasMatchingToken(item, token)) {
                return item;
            }
        }
        return null;
    }

    @Nullable
    private static Entity findEntityAcrossLevels(@Nullable MinecraftServer server, UUID entityId) {
        if (server == null) {
            return null;
        }
        for (ServerLevel level : server.getAllLevels()) {
            Entity entity = level.getEntity(entityId);
            if (entity != null) {
                return entity;
            }
        }
        return null;
    }

    // ==================== 实体初始化与生命周期 ====================

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_BODY_YAW, 0.0F);
    }

    public float getFanBodyYaw() {
        return this.entityData.get(DATA_BODY_YAW);
    }

    @Nullable
    public UUID getOwnerUuid() {
        return this.ownerUuid;
    }

    @Nullable
    public Player getOwnerInSameLevel() {
        return this.ownerUuid != null ? this.level().getPlayerByUUID(this.ownerUuid) : null;
    }

    public boolean isTerminated() {
        return this.terminated;
    }

    public boolean isFinishing() {
        return this.finishing;
    }

    /**
     * 安全区间随机整数（若配置中 min > max 自动取 min）。
     */
    public static int nextRandomInRange(RandomSource random, int min, int max) {
        return min >= max ? min : Mth.nextInt(random, min, max);
    }

    /**
     * 计算玩家后脑勺后方的扇面圆心目标坐标（基于实时视角偏航角 yaw）：
     * anchorPos = playerPos + (0, bbHeight * 0.82, 0) - forward * 0.55。
     */
    public static Vec3 computeDesiredAnchorPos(Player owner, float viewYaw) {
        Vec3 forward = Vec3.directionFromRotation(0.0F, viewYaw).normalize();
        return owner.position()
                .add(0.0D, owner.getBbHeight() * 0.82D, 0.0D)
                .subtract(forward.scale(BACK_OFFSET));
    }

    /**
     * 基于任意给定锚点与视角偏航角，计算第 slotIndex 把飞剑的径向单位向量。
     */
    public static Vec3 computeFanRadialDirection(float viewYaw, int slotIndex, int totalSlots) {
        Vec3 forward = Vec3.directionFromRotation(0.0F, viewYaw).normalize();
        Vec3 right = forward.cross(WORLD_UP).normalize();
        double angleRad = Math.toRadians(computeFanSlotAngleDegrees(slotIndex, totalSlots));
        return WORLD_UP.scale(Math.cos(angleRad)).add(right.scale(Math.sin(angleRad))).normalize();
    }

    /**
     * 基于任意给定玩家位置、身高、视角偏航角与时间，计算第 slotIndex 把飞剑在背后竖直扇面中的目标世界坐标。
     * 供服务端逻辑位置同步与客户端 partialTick 满帧实时渲染共同使用。
     */
    public static Vec3 computeFanSlotPosition(
            Vec3 ownerPos,
            float ownerHeight,
            float viewYaw,
            int slotIndex,
            int totalSlots,
            double timeTicks
    ) {
        Vec3 forward = Vec3.directionFromRotation(0.0F, viewYaw).normalize();
        Vec3 anchorPos = ownerPos
                .add(0.0D, ownerHeight * 0.82D, 0.0D)
                .subtract(forward.scale(BACK_OFFSET));
        double orbitRadius = LiziEnchantmentsConfig.SWORD_IMMORTAL_ORBIT_RADIUS.get();
        Vec3 radial = computeFanRadialDirection(viewYaw, slotIndex, totalSlots);
        double breathY = Math.sin(timeTicks * 0.10D + slotIndex * 0.85D) * 0.045D;
        return anchorPos.add(radial.scale(orbitRadius)).add(0.0D, breathY, 0.0D);
    }

    /**
     * 计算第 slotIndex 把飞剑在竖直扇面中相对正上方 UP 的偏转角（度）。
     * N == 1 -> 0°；否则在 [-fanArcDegrees / 2, +fanArcDegrees / 2] 均匀分布。
     */
    public static float computeFanSlotAngleDegrees(int slotIndex, int totalSlots) {
        int n = Math.max(1, totalSlots);
        if (n == 1) {
            return 0.0F;
        }
        double fanArc = LiziEnchantmentsConfig.SWORD_IMMORTAL_FAN_ARC_DEGREES.get();
        return (float) (-fanArc / 2.0D + slotIndex * (fanArc / (n - 1.0D)));
    }

    /**
     * 计算某槽位在当前扇面中的径向单位向量（radial = UP * cos(rad) + right * sin(rad)）。
     */
    public Vec3 computeFanRadialDirection(int slotIndex, int totalSlots) {
        return computeFanRadialDirection(this.getFanBodyYaw(), slotIndex, totalSlots);
    }

    /**
     * 计算某槽位在玩家后脑勺后方竖直扇面上的世界坐标（带极轻微上下呼吸浮动）。
     */
    public Vec3 computeFanSlotPosition(int slotIndex, int totalSlots) {
        double orbitRadius = LiziEnchantmentsConfig.SWORD_IMMORTAL_ORBIT_RADIUS.get();
        Vec3 radial = computeFanRadialDirection(slotIndex, totalSlots);
        double breathY = Math.sin(this.tickCount * 0.10D + slotIndex * 0.85D) * 0.045D;
        return this.position().add(radial.scale(orbitRadius)).add(0.0D, breathY, 0.0D);
    }

    /**
     * 首次生成并召唤全部幻影剑排布为玩家背后的竖直放射扇形剑阵。
     */
    public void spawnPhantomHalo(ServerLevel level) {
        this.phantomUuids.clear();
        int bladeCount = LiziEnchantmentsConfig.SWORD_IMMORTAL_BLADES_BASE.get()
                + this.immortalLevel * LiziEnchantmentsConfig.SWORD_IMMORTAL_BLADES_PER_LEVEL.get();
        bladeCount = Mth.clamp(bladeCount, 1, 25);

        for (int i = 0; i < bladeCount; i++) {
            ImmortalPhantomBladeEntity blade = new ImmortalPhantomBladeEntity(
                    level,
                    this,
                    this.swordSnapshot,
                    i,
                    bladeCount
            );
            Vec3 slotPos = computeFanSlotPosition(i, bladeCount);
            blade.setPos(slotPos);
            if (level.addFreshEntity(blade)) {
                this.phantomUuids.add(blade.getUUID());
            }
        }

        level.playSound(null, this.getX(), this.getY(), this.getZ(),
                SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.9F, 1.45F);
        level.sendParticles(ParticleTypes.END_ROD, this.getX(), this.getY(), this.getZ(),
                20, 0.8D, 0.5D, 0.8D, 0.06D);
    }

    @Override
    public void onRemovedFromLevel() {
        super.onRemovedFromLevel();
        if (!this.level().isClientSide() && this.ownerUuid != null) {
            ACTIVE_CONTROLLER_BY_PLAYER.remove(this.ownerUuid, this.getUUID());
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide()) {
            return;
        }

        ServerLevel serverLevel = (ServerLevel) this.level();
        if (this.terminated) {
            destroyAllPhantoms(serverLevel);
            this.discard();
            return;
        }

        // 检查绑定玩家是否仍在同维度且存活（离线、死亡、切维或旁观者立即消散）
        Player owner = this.getOwnerInSameLevel();
        if (owner == null || !owner.isAlive() || owner.isSpectator() || !LiziEnchantmentsConfig.SWORD_IMMORTAL.isEnabled()) {
            Player remoteOwner = resolveRemoteOnlineOwner(serverLevel);
            finishAndDissipate(serverLevel, remoteOwner, true);
            return;
        }

        // 基于玩家实时视角偏航角 player.getYRot() 平滑更新后脑勺后方扇面圆心
        float smoothedYaw = Mth.rotLerp(0.45F, this.getFanBodyYaw(), owner.getYRot());
        this.entityData.set(DATA_BODY_YAW, smoothedYaw);

        Vec3 desiredAnchor = computeDesiredAnchorPos(owner, smoothedYaw);
        Vec3 currentPos = this.position();
        if (currentPos.distanceToSqr(desiredAnchor) > 100.0D) {
            this.setPos(desiredAnchor);
        } else {
            this.setPos(currentPos.lerp(desiredAnchor, 0.65D));
        }

        // 自然时间结束后的收剑归位演出阶段
        if (this.finishing) {
            tickFinishing(serverLevel, owner);
            return;
        }

        // 自然计时归零：不立刻销毁，进入收剑归位演出
        this.remainingTicks--;
        if (this.remainingTicks <= 0) {
            beginGracefulFinish(serverLevel);
            return;
        }

        // 发射节拍调度：每次仅唤醒 1 把处于 ORBITING 且 restTicks <= 0 的幻影剑依次出鞘
        if (this.launchCooldown > 0) {
            this.launchCooldown--;
        }
        if (this.launchCooldown <= 0) {
            tryDispatchOneBlade(serverLevel, owner);
        }
    }

    /**
     * 自然生效时间结束：置 finishing = true，停止新攻击派遣并强制所有在途飞剑高速返航归位。
     */
    private void beginGracefulFinish(ServerLevel level) {
        this.finishing = true;
        this.finishTimeoutTicks = FINISH_TIMEOUT_DEFAULT;
        for (UUID uuid : this.phantomUuids) {
            Entity entity = level.getEntity(uuid);
            if (entity instanceof ImmortalPhantomBladeEntity blade && blade.isAlive()) {
                int state = blade.getBladeState();
                if (state == ImmortalPhantomBladeEntity.STATE_LAUNCHING
                        || state == ImmortalPhantomBladeEntity.STATE_STRIKING
                        || state == ImmortalPhantomBladeEntity.STATE_RETURNING) {
                    blade.forceFastReturn();
                }
            }
        }
    }

    private void tickFinishing(ServerLevel level, Player owner) {
        this.finishTimeoutTicks--;
        boolean allReturned = true;
        for (UUID uuid : this.phantomUuids) {
            Entity entity = level.getEntity(uuid);
            if (entity instanceof ImmortalPhantomBladeEntity blade && blade.isAlive()) {
                if (blade.getBladeState() != ImmortalPhantomBladeEntity.STATE_ORBITING) {
                    allReturned = false;
                    break;
                }
            }
        }

        if (allReturned || this.finishTimeoutTicks <= 0) {
            finishAndDissipate(level, owner, false);
        }
    }

    private void tryDispatchOneBlade(ServerLevel level, Player owner) {
        List<ImmortalPhantomBladeEntity> readyBlades = new ArrayList<>();
        Map<UUID, Integer> targetLockCounts = new HashMap<>();

        for (UUID uuid : this.phantomUuids) {
            Entity entity = level.getEntity(uuid);
            if (entity instanceof ImmortalPhantomBladeEntity blade && blade.isAlive()) {
                if (blade.getBladeState() == ImmortalPhantomBladeEntity.STATE_ORBITING) {
                    if (blade.isReadyForSortie()) {
                        readyBlades.add(blade);
                    }
                } else {
                    UUID locked = blade.getTargetUuid();
                    if (locked != null) {
                        targetLockCounts.merge(locked, 1, Integer::sum);
                    }
                }
            }
        }

        if (readyBlades.isEmpty()) {
            return;
        }

        double searchRadius = LiziEnchantmentsConfig.SWORD_IMMORTAL_SEARCH_RADIUS.get();
        double searchRadiusSqr = searchRadius * searchRadius;
        AABB searchBox = owner.getBoundingBox().inflate(searchRadius);

        List<LivingEntity> candidates = level.getEntitiesOfClass(
                LivingEntity.class,
                searchBox,
                candidate -> candidate.distanceToSqr(owner) <= searchRadiusSqr && isValidTarget(owner, candidate)
        );
        if (candidates.isEmpty()) {
            return;
        }

        candidates.sort(Comparator
                .comparingInt((LivingEntity e) -> targetLockCounts.getOrDefault(e.getUUID(), 0))
                .thenComparingDouble(e -> e.distanceToSqr(owner)));

        LivingEntity chosenTarget = candidates.get(0);
        RandomSource random = level.getRandom();

        // 随机抽签选取 1 把就绪飞剑出鞘，赋予随机本波攻击次数与随机切入方位角
        ImmortalPhantomBladeEntity chosenBlade = readyBlades.get(random.nextInt(readyBlades.size()));
        int targetHits = nextRandomInRange(
                random,
                LiziEnchantmentsConfig.SWORD_IMMORTAL_MIN_HITS_PER_SORTIE.get(),
                LiziEnchantmentsConfig.SWORD_IMMORTAL_MAX_HITS_PER_SORTIE.get()
        );
        int approachPattern = random.nextInt(4);
        this.launchSequence++;

        chosenBlade.beginLaunch(chosenTarget.getUUID(), approachPattern, targetHits);
        this.launchCooldown = nextRandomInRange(
                random,
                LiziEnchantmentsConfig.SWORD_IMMORTAL_MIN_LAUNCH_INTERVAL_TICKS.get(),
                LiziEnchantmentsConfig.SWORD_IMMORTAL_MAX_LAUNCH_INTERVAL_TICKS.get()
        );
    }

    public static boolean isValidTarget(Player owner, LivingEntity candidate) {
        if (!candidate.isAlive() || candidate.isRemoved()) {
            return false;
        }
        if (candidate.isSpectator() || candidate.isInvulnerable() || !candidate.isAttackable()) {
            return false;
        }
        if (candidate instanceof Player targetPlayer && (targetPlayer.isCreative() || targetPlayer.isSpectator())) {
            return false;
        }
        if (candidate == owner || candidate.getUUID().equals(owner.getUUID())) {
            return false;
        }
        if (owner.isAlliedTo(candidate) || candidate.isAlliedTo(owner)) {
            return false;
        }
        if (candidate instanceof Player targetPlayer && !owner.canHarmPlayer(targetPlayer)) {
            return false;
        }
        if (candidate instanceof OwnableEntity ownable && ownable.getOwnerUUID() != null) {
            return false;
        }
        if (LiziEnchantmentsConfig.SWORD_IMMORTAL_HOSTILE_ONLY.get() && !(candidate instanceof Enemy)) {
            return false;
        }
        return true;
    }

    /**
     * 幻影剑命中有效目标时回调：
     * 1. 基于主控剑快照结算伤害、原附魔与击退；
     * 2. 非创造模式下校验玩家容器内带匹配 lizi_immortal_token 的真实剑并按次扣减 1 点耐久；
     * 3. 剑遗失、触发 preventSwordBreak 保护或耐久耗尽碎裂时立刻提前终止（不缩短冷却）。
     */
    public void onBladeHit(ServerLevel level, LivingEntity target, Vec3 strikeVelocity) {
        if (this.terminated || !target.isAlive()) {
            return;
        }

        Player owner = this.getOwnerInSameLevel();
        if (owner == null || !owner.isAlive()) {
            finishAndDissipate(level, owner, true);
            return;
        }

        // 1. 结算伤害与剑身附魔效果
        DamageSource damageSource = this.damageSources().playerAttack(owner);
        float baseDamage = WeaponDamageHelper.computeBaseAttackDamage(this.swordSnapshot);
        float modified = EnchantmentHelper.modifyDamage(level, this.swordSnapshot, target, damageSource, baseDamage);
        float finalDamage = modified * (float) LiziEnchantmentsConfig.SWORD_IMMORTAL_DAMAGE_MULTIPLIER.get().doubleValue();

        if (target.hurt(damageSource, finalDamage)) {
            EnchantmentHelper.doPostAttackEffectsWithItemSource(level, target, damageSource, this.swordSnapshot);

            double knockback = EnchantmentHelper.modifyKnockback(level, this.swordSnapshot, target, damageSource, 0.0F);
            if (knockback > 0.0D) {
                double resistance = Math.max(0.0D, 1.0D - target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
                Vec3 horiz = new Vec3(strikeVelocity.x, 0.0D, strikeVelocity.z);
                if (horiz.lengthSqr() > 1.0E-5D) {
                    Vec3 impulse = horiz.normalize().scale(knockback * 0.5D * resistance);
                    target.push(impulse.x, 0.08D, impulse.z);
                }
            }
        }

        // 2. 非创造模式按次查找原剑并扣除耐久
        if (!owner.hasInfiniteMaterials()) {
            ItemStack liveSword = findTokenSwordInPlayer(owner, this.swordToken);
            if (liveSword == null || liveSword.isEmpty()) {
                // 情况 A：剑不在玩家背包/副手/光标中（已丢弃或放入箱子）-> 立即提前终止
                finishAndDissipate(level, owner, true);
                return;
            }

            if (liveSword.isDamageableItem()) {
                boolean preventBreak = LiziEnchantmentsConfig.SWORD_IMMORTAL_PREVENT_SWORD_BREAK.get();
                int remainingDurability = liveSword.getMaxDamage() - liveSword.getDamageValue();
                if (preventBreak && remainingDurability <= 1) {
                    // 仅剩 1 点耐久且开启神装保护：不破坏剑，立即提前终止
                    finishAndDissipate(level, owner, true);
                    return;
                }

                // 通过 1.21.1 原版 EnchantmentHelper.processDurabilityChange 正确触发耐久附魔
                int actualDamage = EnchantmentHelper.processDurabilityChange(level, liveSword, 1);
                if (actualDamage > 0) {
                    int nextDamage = liveSword.getDamageValue() + actualDamage;
                    if (preventBreak && nextDamage >= liveSword.getMaxDamage()) {
                        liveSword.setDamageValue(Math.max(0, liveSword.getMaxDamage() - 1));
                        finishAndDissipate(level, owner, true);
                        return;
                    }

                    if (owner instanceof ServerPlayer serverPlayer) {
                        CriteriaTriggers.ITEM_DURABILITY_CHANGED.trigger(serverPlayer, liveSword, nextDamage);
                    }
                    liveSword.setDamageValue(nextDamage);

                    if (nextDamage >= liveSword.getMaxDamage()) {
                        liveSword.shrink(1);
                        level.playSound(null, owner.getX(), owner.getY(), owner.getZ(),
                                SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, 1.0F, 1.0F);
                        finishAndDissipate(level, owner, true);
                    }
                }
            }
        }
    }

    /**
     * 正常结束或提前终止：销毁全部关联幻影剑与主控、播放消散反馈并清理令牌；
     * 绝不清除或缩短玩家已有的物品冷却与全局冷却时间。
     */
    private void finishAndDissipate(ServerLevel level, @Nullable Player owner, boolean early) {
        if (this.terminated) {
            return;
        }
        this.terminated = true;
        destroyAllPhantoms(level);

        if (owner != null) {
            ItemStack tokenSword = findTokenSwordInPlayer(owner, this.swordToken);
            if (tokenSword != null) {
                stripSwordToken(tokenSword, this.swordToken);
            }
        }

        double fx = this.getX();
        double fy = this.getY();
        double fz = this.getZ();

        level.sendParticles(ParticleTypes.END_ROD, fx, fy, fz, 22, 0.75D, 0.55D, 0.75D, 0.05D);
        level.sendParticles(ParticleTypes.ENCHANTED_HIT, fx, fy, fz, 14, 0.65D, 0.45D, 0.65D, 0.08D);
        level.playSound(null, fx, fy, fz,
                SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.9F, early ? 0.75F : 1.2F);

        if (this.ownerUuid != null) {
            ACTIVE_CONTROLLER_BY_PLAYER.remove(this.ownerUuid, this.getUUID());
        }
        this.discard();
    }

    private void destroyAllPhantoms(ServerLevel level) {
        for (UUID uuid : this.phantomUuids) {
            Entity entity = level.getEntity(uuid);
            if (entity instanceof ImmortalPhantomBladeEntity blade) {
                blade.discard();
            }
        }
        this.phantomUuids.clear();
    }

    @Nullable
    private Player resolveRemoteOnlineOwner(ServerLevel level) {
        MinecraftServer server = level.getServer();
        if (this.ownerUuid == null || server == null) {
            return null;
        }
        return server.getPlayerList().getPlayer(this.ownerUuid);
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isAttackable() {
        return false;
    }

    @Override
    public boolean shouldRender(double x, double y, double z) {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag compound) {
        if (compound.contains("SwordSnapshot")) {
            this.swordSnapshot = ItemStack.parse(this.registryAccess(), compound.getCompound("SwordSnapshot"))
                    .orElse(new ItemStack(Items.IRON_SWORD));
        }
        if (compound.hasUUID("OwnerUuid")) {
            this.ownerUuid = compound.getUUID("OwnerUuid");
        }
        if (compound.hasUUID("SwordToken")) {
            this.swordToken = compound.getUUID("SwordToken");
        }
        this.immortalLevel = Math.max(1, compound.getInt("ImmortalLevel"));
        this.remainingTicks = compound.getInt("RemainingTicks");
        this.launchCooldown = compound.getInt("LaunchCooldown");
        this.launchSequence = compound.getInt("LaunchSequence");
        this.finishing = compound.getBoolean("Finishing");
        this.finishTimeoutTicks = compound.getInt("FinishTimeoutTicks");
        this.terminated = compound.getBoolean("Terminated");
        this.entityData.set(DATA_BODY_YAW, compound.getFloat("FanBodyYaw"));

        this.phantomUuids.clear();
        if (compound.contains("PhantomUuids", Tag.TAG_LIST)) {
            ListTag list = compound.getList("PhantomUuids", Tag.TAG_INT_ARRAY);
            for (Tag element : list) {
                this.phantomUuids.add(NbtUtils.loadUUID(element));
            }
        }
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag compound) {
        if (!this.swordSnapshot.isEmpty()) {
            compound.put("SwordSnapshot", this.swordSnapshot.save(this.registryAccess()));
        }
        if (this.ownerUuid != null) {
            compound.putUUID("OwnerUuid", this.ownerUuid);
        }
        if (this.swordToken != null) {
            compound.putUUID("SwordToken", this.swordToken);
        }
        compound.putInt("ImmortalLevel", this.immortalLevel);
        compound.putInt("RemainingTicks", this.remainingTicks);
        compound.putInt("LaunchCooldown", this.launchCooldown);
        compound.putInt("LaunchSequence", this.launchSequence);
        compound.putBoolean("Finishing", this.finishing);
        compound.putInt("FinishTimeoutTicks", this.finishTimeoutTicks);
        compound.putBoolean("Terminated", this.terminated);
        compound.putFloat("FanBodyYaw", this.getFanBodyYaw());

        ListTag list = new ListTag();
        for (UUID uuid : this.phantomUuids) {
            list.add(NbtUtils.createUUID(uuid));
        }
        compound.put("PhantomUuids", list);
    }
}
