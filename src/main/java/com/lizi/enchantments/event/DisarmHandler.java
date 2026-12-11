package com.lizi.enchantments.event;

import com.lizi.enchantments.attachment.DisarmedAttachment;
import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.registry.ModAttachments;
import com.lizi.enchantments.registry.ModEnchantments;
import com.lizi.enchantments.util.LiziEntityHelper;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * 「缴械 (lizi_enchantments:disarm)」运行时事件处理器。
 * 1. 剑近战触发（LivingDamageEvent.Post）：校验满蓄力与概率，将目标手中武器击落或击碎；
 * 2. 钓鱼竿收杆触发（PlayerInteractEvent.RightClickItem, HIGH 优先级）：
 *    在 GrapplingHandler 销毁鱼钩之前先执行一次缴械判定且不取消事件，与立体机动钓竿完美兼容；
 * 3. 被缴械的 Mob 在 mobPickupLockTicks 内通过 DisarmedAttachment 临时关闭 canPickUpLoot，
 *    防止瞬间捡回武器；骷髅类实体调用 setItemSlot(MAINHAND, EMPTY) 会自动触发 reassessWeaponGoal 切近战。
 */
public final class DisarmHandler {
    private DisarmHandler() {
    }

    /**
     * 剑近战触发缴械。
     */
    public static void onLivingDamagePost(LivingDamageEvent.Post event) {
        LivingEntity target = event.getEntity();
        if (target.level().isClientSide() || !(target.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (!LiziEnchantmentsConfig.DISARM.isEnabled() || event.getNewDamage() <= 0.0F) {
            return;
        }

        DamageSource source = event.getSource();
        if (source.getDirectEntity() != source.getEntity() || !(source.getEntity() instanceof LivingEntity attacker)) {
            return;
        }
        if (attacker == target) {
            return;
        }

        ItemStack weapon = attacker.getMainHandItem();
        if (!weapon.is(ItemTags.SWORDS)) {
            return;
        }
        int level = ModEnchantments.getEnchantmentLevel(weapon, ModEnchantments.DISARM);
        if (level <= 0) {
            return;
        }

        if (attacker instanceof Player player
                && LiziEnchantmentsConfig.DISARM_REQUIRE_FULL_CHARGE_FOR_SWORD.get()
                && player.getAttackStrengthScale(0.5F) < 0.9F) {
            return;
        }

        double chance = Mth.clamp(
                LiziEnchantmentsConfig.DISARM_SWORD_CHANCE_BASE.get()
                        + (level - 1) * LiziEnchantmentsConfig.DISARM_SWORD_CHANCE_PER_LEVEL.get(),
                0.0D,
                1.0D
        );
        if (serverLevel.random.nextDouble() < chance) {
            tryDisarmTarget(serverLevel, attacker, target);
        }
    }

    /**
     * 钓鱼竿收杆触发缴械（HIGH 优先级，早于 GrapplingHandler 销毁鱼钩前执行且不拦截事件）。
     */
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        if (event.getLevel().isClientSide() || !(event.getLevel() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (!LiziEnchantmentsConfig.DISARM.isEnabled()) {
            return;
        }

        Player player = event.getEntity();
        ItemStack stack = event.getItemStack();
        int level = ModEnchantments.getEnchantmentLevel(stack, ModEnchantments.DISARM);
        if (level <= 0 || player.fishing == null || player.getCooldowns().isOnCooldown(stack.getItem())) {
            return;
        }

        Entity hooked = player.fishing.getHookedIn();
        if (!(hooked instanceof LivingEntity target) || target == player) {
            return;
        }

        double chance = Mth.clamp(
                LiziEnchantmentsConfig.DISARM_ROD_CHANCE_BASE.get()
                        + (level - 1) * LiziEnchantmentsConfig.DISARM_ROD_CHANCE_PER_LEVEL.get(),
                0.0D,
                1.0D
        );
        if (serverLevel.random.nextDouble() < chance) {
            tryDisarmTarget(serverLevel, player, target);
        }
    }

    /**
     * 维护被缴械怪物的拾取锁定倒计时，到期后自动恢复其原始 canPickUpLoot 属性。
     */
    public static void onEntityTickPost(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Mob mob) || mob.level().isClientSide()) {
            return;
        }
        if (!mob.hasData(ModAttachments.DISARMED_DATA)) {
            return;
        }

        DisarmedAttachment data = mob.getData(ModAttachments.DISARMED_DATA);
        if (!mob.isAlive() || data.decrementRemainingTicks() <= 0) {
            mob.setCanPickUpLoot(data.wasOriginalCanPickUpLoot());
            mob.removeData(ModAttachments.DISARMED_DATA);
            return;
        }
        if (mob.canPickUpLoot()) {
            mob.setCanPickUpLoot(false);
        }
    }

    private static void tryDisarmTarget(ServerLevel level, LivingEntity attacker, LivingEntity target) {
        if (!target.isAlive() || target.isRemoved() || target.isSpectator()) {
            return;
        }
        if (LiziEntityHelper.isBossOrProtected(target) && !LiziEnchantmentsConfig.DISARM_ALLOW_BOSSES.get()) {
            return;
        }

        boolean isPlayerTarget = target instanceof Player;
        if (isPlayerTarget) {
            Player targetPlayer = (Player) target;
            if (!LiziEnchantmentsConfig.DISARM_ALLOW_PLAYERS.get()
                    || targetPlayer.isCreative()
                    || targetPlayer.isSpectator()) {
                return;
            }
            if (attacker instanceof Player atkPlayer && !atkPlayer.canHarmPlayer(targetPlayer)) {
                return;
            }
        }

        EquipmentSlot slot = resolveDisarmSlot(target);
        if (slot == null) {
            return;
        }

        ItemStack original = target.getItemBySlot(slot);
        if (original.isEmpty() || isItemBlacklisted(original)) {
            return;
        }

        ItemStack taken = original.copy();
        // 对 AbstractSkeleton 等生物，setItemSlot(MAINHAND, EMPTY) 会自动调用 reassessWeaponGoal() 切回近战
        target.setItemSlot(slot, ItemStack.EMPTY);

        if (target instanceof Mob mob) {
            boolean originalPickUp = mob.hasData(ModAttachments.DISARMED_DATA)
                    ? mob.getData(ModAttachments.DISARMED_DATA).wasOriginalCanPickUpLoot()
                    : mob.canPickUpLoot();
            int lockTicks = LiziEnchantmentsConfig.DISARM_MOB_PICKUP_LOCK_TICKS.get();
            mob.setCanPickUpLoot(false);
            mob.setData(ModAttachments.DISARMED_DATA, new DisarmedAttachment(lockTicks, originalPickUp));
        }

        Vec3 chestPos = target.getBoundingBox().getCenter();
        if (isPlayerTarget) {
            // 玩家红线：严禁销毁或削减耐久，仅以带拾取延迟的方式弹出至地面
            spawnDisarmedDrop(level, attacker, chestPos, taken);
        } else if (LiziEnchantmentsConfig.DISARM_DROP_DISARMED_ITEM.get()) {
            applyMobDurabilityCap(level, taken);
            spawnDisarmedDrop(level, attacker, chestPos, taken);
        } else {
            // 销毁模式：化为碎裂烟雾与火花粒子
            level.sendParticles(ParticleTypes.SMOKE, chestPos.x, chestPos.y, chestPos.z,
                    12, 0.25D, 0.25D, 0.25D, 0.06D);
        }

        level.playSound(null, chestPos.x, chestPos.y, chestPos.z,
                SoundEvents.ITEM_BREAK, SoundSource.PLAYERS, 0.55F, 1.35F);
        level.playSound(null, chestPos.x, chestPos.y, chestPos.z,
                SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 0.9F, 1.25F);
        level.sendParticles(ParticleTypes.CRIT, chestPos.x, chestPos.y, chestPos.z,
                14, 0.3D, 0.3D, 0.3D, 0.16D);
    }

    private static EquipmentSlot resolveDisarmSlot(LivingEntity target) {
        if (!target.getItemBySlot(EquipmentSlot.MAINHAND).isEmpty()) {
            return EquipmentSlot.MAINHAND;
        }
        if (LiziEnchantmentsConfig.DISARM_ALLOW_OFFHAND_FALLBACK.get()
                && !target.getItemBySlot(EquipmentSlot.OFFHAND).isEmpty()) {
            return EquipmentSlot.OFFHAND;
        }
        return null;
    }

    private static void applyMobDurabilityCap(ServerLevel level, ItemStack stack) {
        if (!stack.isDamageableItem()) {
            return;
        }
        double ratio = LiziEnchantmentsConfig.DISARM_DROPPED_DURABILITY_RATIO.get();
        if (ratio >= 1.0D) {
            return;
        }
        int maxDamage = stack.getMaxDamage();
        if (maxDamage <= 1) {
            return;
        }
        int currentRemaining = Math.max(1, maxDamage - stack.getDamageValue());
        int maxAllowedRemaining = Math.max(1, (int) Math.floor(maxDamage * ratio));
        if (currentRemaining > maxAllowedRemaining) {
            int minRemaining = Math.max(1, maxAllowedRemaining / 2);
            int rolledRemaining = minRemaining >= maxAllowedRemaining
                    ? maxAllowedRemaining
                    : Mth.nextInt(level.random, minRemaining, maxAllowedRemaining);
            stack.setDamageValue(Mth.clamp(maxDamage - rolledRemaining, 0, maxDamage - 1));
        }
    }

    private static void spawnDisarmedDrop(ServerLevel level, LivingEntity attacker, Vec3 pos, ItemStack stack) {
        ItemEntity drop = new ItemEntity(level, pos.x, pos.y, pos.z, stack);
        drop.setPickUpDelay(20);
        Vec3 toAttacker = attacker.getEyePosition().subtract(pos);
        Vec3 horiz = new Vec3(toAttacker.x, 0.0D, toAttacker.z);
        Vec3 popDir = horiz.lengthSqr() > 1.0E-4D ? horiz.normalize() : Vec3.ZERO;
        drop.setDeltaMovement(
                popDir.x * 0.26D + (level.random.nextDouble() - 0.5D) * 0.12D,
                0.32D,
                popDir.z * 0.26D + (level.random.nextDouble() - 0.5D) * 0.12D
        );
        level.addFreshEntity(drop);
    }

    private static boolean isItemBlacklisted(ItemStack stack) {
        List<? extends String> blacklist = LiziEnchantmentsConfig.DISARM_ITEM_BLACKLIST.get();
        if (blacklist.isEmpty()) {
            return false;
        }
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        String idStr = id.toString();
        for (String entry : blacklist) {
            if (idStr.equals(entry)) {
                return true;
            }
        }
        return false;
    }
}
