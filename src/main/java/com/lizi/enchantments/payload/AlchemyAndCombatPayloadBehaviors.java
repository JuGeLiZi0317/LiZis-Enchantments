package com.lizi.enchantments.payload;

import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.entity.ThrownItemPayloadEntity;
import com.lizi.enchantments.util.WeaponDamageHelper;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;

/**
 * 武器/工具（含 1.21 重锤落差粉碎）、炼金素材与通用兜底投射策略集合：
 * - 武器与工具（完整结算面板伤害、武器附魔、重锤落差粉碎波与扣耐久返还）
 * - 火药（命中微爆，命中着火目标触发剧烈殉爆）
 * - 萤石粉（范围发光粉尘云）
 * - 糖（命中赋予短暂速度 II）
 * - 玻璃瓶（割裂伤害与碎玻璃声）
 * - 金属锭/宝石（下界合金锭特化更高穿甲动能）与金属粒（1.15x 初速）
 * - 粘液球/岩浆膏（3 次法线弹跳 + 强击退 + 岩浆膏点燃）
 * - 烈焰弹/烈焰粉/烈焰棒（点燃与方块点火）
 * - 龙息（龙息伤害云）
 * - 通用兜底（轻度动能伤害 + 对应物品碎屑粒子）
 */
public final class AlchemyAndCombatPayloadBehaviors {
    private static final int SLIME_INITIAL_BOUNCES = 3;
    private static final double SLIME_BOUNCE_RETENTION = 0.78D;

    private AlchemyAndCombatPayloadBehaviors() {
    }

    public static List<PayloadItemBehavior> createAll() {
        return List.of(
                new GearWeaponOrToolBehavior(),
                new GunpowderBehavior(),
                new GlowstoneDustBehavior(),
                new SugarBehavior(),
                new GlassBottleBehavior(),
                new IngotOrGemBehavior(),
                new NuggetBehavior(),
                new SlimeOrMagmaCreamBehavior(),
                new FirePayloadBehavior(),
                new DragonBreathBehavior()
        );
    }

    public static PayloadItemBehavior createFallback() {
        return new GeneralFallbackBehavior();
    }

    // ==================== 1. 武器与工具（含 1.21 重锤落差粉碎） ====================
    private static final class GearWeaponOrToolBehavior implements PayloadItemBehavior {
        @Override
        public boolean matches(ItemStack stack) {
            return ThrownItemPayloadEntity.isGearWeaponOrTool(stack);
        }

        @Override
        public void onHitEntity(ThrownItemPayloadEntity projectile, ServerLevel level, EntityHitResult hit, ItemStack stack) {
            Entity target = hit.getEntity();
            Entity owner = projectile.getOwner();
            Vec3 hitPos = hit.getLocation();
            Vec3 vel = projectile.getDeltaMovement();
            DamageSource damageSource = projectile.damageSources().thrown(projectile, owner != null ? owner : projectile);

            float baseDamage = WeaponDamageHelper.computeBaseAttackDamage(stack);
            float enchantedDamage = EnchantmentHelper.modifyDamage(level, stack, target, damageSource, baseDamage);

            // 1.21 重锤特化：按弹道垂直落差叠加粉碎伤害与冲击波
            boolean isMace = stack.is(Items.MACE);
            double dropHeight = Math.max(0.0D, projectile.getLaunchY() - hitPos.y);
            if (isMace && dropHeight >= 1.5D) {
                enchantedDamage += (float) (dropHeight * 2.5D);
            }

            float finalDamage = projectile.scaleAndClampDamage(enchantedDamage);
            if (target.hurt(damageSource, finalDamage)) {
                EnchantmentHelper.doPostAttackEffectsWithItemSource(level, target, damageSource, stack);
                if (target instanceof LivingEntity livingTarget) {
                    float kb = EnchantmentHelper.modifyKnockback(level, stack, target, damageSource, 0.0F);
                    if (kb > 0.0F) {
                        Vec3 horiz = new Vec3(vel.x, 0.0D, vel.z);
                        if (horiz.lengthSqr() > 1.0E-5D) {
                            Vec3 push = horiz.normalize().scale(kb * 0.6D);
                            livingTarget.push(push.x, 0.1D, push.z);
                            livingTarget.hurtMarked = true;
                        }
                    }
                }
            }

            if (isMace && dropHeight >= 1.5D) {
                boolean heavySmash = dropHeight >= 5.0D;
                level.playSound(null, hitPos.x, hitPos.y, hitPos.z,
                        heavySmash ? SoundEvents.MACE_SMASH_GROUND_HEAVY : SoundEvents.MACE_SMASH_AIR,
                        SoundSource.PLAYERS, 1.15F, 1.0F);
                level.sendParticles(ParticleTypes.GUST_EMITTER_SMALL, hitPos.x, hitPos.y + 0.1D, hitPos.z,
                        1, 0.0D, 0.0D, 0.0D, 0.0D);
                AABB waveBox = new AABB(hitPos, hitPos).inflate(3.5D);
                for (LivingEntity nearby : level.getEntitiesOfClass(LivingEntity.class, waveBox, LivingEntity::isAlive)) {
                    if (nearby == target || nearby.isSpectator() || PayloadHelper.isFriendlyTarget(owner, nearby)) {
                        continue;
                    }
                    Vec3 away = nearby.position().subtract(hitPos);
                    if (away.lengthSqr() > 1.0E-4D) {
                        Vec3 dir = away.normalize();
                        nearby.push(dir.x * 1.15D, 0.55D, dir.z * 1.15D);
                        nearby.hurtMarked = true;
                    }
                }
            } else {
                level.playSound(null, hitPos.x, hitPos.y, hitPos.z,
                        SoundEvents.TRIDENT_HIT, SoundSource.PLAYERS, 0.9F, 1.1F);
            }

            int cost = LiziEnchantmentsConfig.PAYLOAD_SHOT_GEAR_DURABILITY_COST.get();
            PayloadHelper.handleToolDurabilityReturn(projectile, level, stack, hitPos, owner, cost);
            projectile.discard();
        }

        @Override
        public void onHitBlock(ThrownItemPayloadEntity projectile, ServerLevel level, BlockHitResult hit, ItemStack stack) {
            Vec3 dropPos = hit.getLocation().add(Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(0.25D));
            level.playSound(null, hit.getLocation().x, hit.getLocation().y, hit.getLocation().z,
                    SoundEvents.TRIDENT_HIT_GROUND, SoundSource.PLAYERS, 0.75F, 1.15F);
            int cost = LiziEnchantmentsConfig.PAYLOAD_SHOT_GEAR_DURABILITY_COST.get();
            PayloadHelper.handleToolDurabilityReturn(projectile, level, stack, dropPos, projectile.getOwner(), cost);
            projectile.discard();
        }
    }

    // ==================== 2. 火药：微型火花爆裂 / 着火目标剧烈殉爆 ====================
    private static final class GunpowderBehavior implements PayloadItemBehavior {
        @Override
        public boolean matches(ItemStack stack) {
            return stack.is(Items.GUNPOWDER);
        }

        @Override
        public void onHitEntity(ThrownItemPayloadEntity projectile, ServerLevel level, EntityHitResult hit, ItemStack stack) {
            Entity target = hit.getEntity();
            Entity owner = projectile.getOwner();
            Vec3 pos = hit.getLocation();
            DamageSource src = projectile.damageSources().thrown(projectile, owner != null ? owner : projectile);

            if (target.isOnFire()) {
                // 命中着火目标触发剧烈殉爆（不破坏地形）
                float blastDamage = projectile.scaleAndClampDamage(14.0F);
                target.hurt(src, blastDamage);
                level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.1F, 1.15F);
                level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, pos.x, pos.y + 0.4D, pos.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
                level.sendParticles(ParticleTypes.FLAME, pos.x, pos.y + 0.4D, pos.z, 26, 0.9D, 0.6D, 0.9D, 0.14D);

                AABB area = new AABB(pos, pos).inflate(3.5D);
                for (LivingEntity nearby : level.getEntitiesOfClass(LivingEntity.class, area, LivingEntity::isAlive)) {
                    if (nearby == target || nearby.isSpectator() || PayloadHelper.isFriendlyTarget(owner, nearby)) {
                        continue;
                    }
                    nearby.hurt(src, blastDamage * 0.65F);
                    nearby.igniteForSeconds(4.0F);
                    Vec3 away = nearby.position().subtract(pos);
                    if (away.lengthSqr() > 1.0E-4D) {
                        Vec3 dir = away.normalize();
                        nearby.push(dir.x * 1.1D, 0.45D, dir.z * 1.1D);
                        nearby.hurtMarked = true;
                    }
                }
            } else {
                target.hurt(src, projectile.scaleAndClampDamage(5.0F));
                level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.PLAYERS, 0.85F, 1.25F);
                level.sendParticles(ParticleTypes.SMOKE, pos.x, pos.y + 0.3D, pos.z, 14, 0.35D, 0.35D, 0.35D, 0.08D);
                level.sendParticles(ParticleTypes.FLAME, pos.x, pos.y + 0.3D, pos.z, 8, 0.25D, 0.25D, 0.25D, 0.06D);
            }
            projectile.discard();
        }

        @Override
        public void onHitBlock(ThrownItemPayloadEntity projectile, ServerLevel level, BlockHitResult hit, ItemStack stack) {
            Vec3 pos = hit.getLocation();
            level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.FIREWORK_ROCKET_BLAST, SoundSource.PLAYERS, 0.65F, 1.3F);
            level.sendParticles(ParticleTypes.SMOKE, pos.x, pos.y, pos.z, 12, 0.3D, 0.3D, 0.3D, 0.06D);
            level.sendParticles(ParticleTypes.FLAME, pos.x, pos.y, pos.z, 6, 0.2D, 0.2D, 0.2D, 0.04D);
            projectile.discard();
        }
    }

    // ==================== 3. 萤石粉：范围发光粉尘云 ====================
    private static final class GlowstoneDustBehavior implements PayloadItemBehavior {
        @Override
        public boolean matches(ItemStack stack) {
            return stack.is(Items.GLOWSTONE_DUST);
        }

        @Override
        public void onHitEntity(ThrownItemPayloadEntity projectile, ServerLevel level, EntityHitResult hit, ItemStack stack) {
            Entity owner = projectile.getOwner();
            DamageSource src = projectile.damageSources().thrown(projectile, owner != null ? owner : projectile);
            hit.getEntity().hurt(src, projectile.scaleAndClampDamage(2.5F));
            releaseGlowDust(level, hit.getLocation());
            projectile.discard();
        }

        @Override
        public void onHitBlock(ThrownItemPayloadEntity projectile, ServerLevel level, BlockHitResult hit, ItemStack stack) {
            releaseGlowDust(level, hit.getLocation());
            projectile.discard();
        }

        private static void releaseGlowDust(ServerLevel level, Vec3 pos) {
            level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.9F, 1.4F);
            level.sendParticles(ParticleTypes.GLOW, pos.x, pos.y + 0.4D, pos.z, 28, 1.2D, 0.8D, 1.2D, 0.08D);
            AABB area = new AABB(pos, pos).inflate(4.0D);
            for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, area, LivingEntity::isAlive)) {
                entity.addEffect(new MobEffectInstance(MobEffects.GLOWING, 180, 0));
            }
        }
    }

    // ==================== 4. 糖：命中赋予速度 II ====================
    private static final class SugarBehavior implements PayloadItemBehavior {
        @Override
        public boolean matches(ItemStack stack) {
            return stack.is(Items.SUGAR);
        }

        @Override
        public void onHitEntity(ThrownItemPayloadEntity projectile, ServerLevel level, EntityHitResult hit, ItemStack stack) {
            Vec3 pos = hit.getLocation();
            if (hit.getEntity() instanceof LivingEntity living) {
                living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 160, 1));
            }
            level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.AMETHYST_BLOCK_HIT, SoundSource.PLAYERS, 0.7F, 1.6F);
            level.sendParticles(ParticleTypes.CLOUD, pos.x, pos.y + 0.5D, pos.z, 12, 0.3D, 0.3D, 0.3D, 0.08D);
            projectile.discard();
        }

        @Override
        public void onHitBlock(ThrownItemPayloadEntity projectile, ServerLevel level, BlockHitResult hit, ItemStack stack) {
            PayloadHelper.spawnItemShatterParticles(level, stack, hit.getLocation(), 10);
            projectile.discard();
        }
    }

    // ==================== 5. 玻璃瓶：割裂伤害 + 清脆碎玻璃声 ====================
    private static final class GlassBottleBehavior implements PayloadItemBehavior {
        @Override
        public boolean matches(ItemStack stack) {
            return stack.is(Items.GLASS_BOTTLE);
        }

        @Override
        public void onHitEntity(ThrownItemPayloadEntity projectile, ServerLevel level, EntityHitResult hit, ItemStack stack) {
            Vec3 pos = hit.getLocation();
            Entity owner = projectile.getOwner();
            DamageSource src = projectile.damageSources().thrown(projectile, owner != null ? owner : projectile);
            hit.getEntity().hurt(src, projectile.scaleAndClampDamage(4.5F));
            level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.9F, 1.15F);
            PayloadHelper.spawnItemShatterParticles(level, stack, pos, 14);
            projectile.discard();
        }

        @Override
        public void onHitBlock(ThrownItemPayloadEntity projectile, ServerLevel level, BlockHitResult hit, ItemStack stack) {
            Vec3 pos = hit.getLocation();
            level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.85F, 1.1F);
            PayloadHelper.spawnItemShatterParticles(level, stack, pos, 14);
            projectile.discard();
        }
    }

    // ==================== 6. 金属锭与宝石（下界合金锭特化更高穿甲动能） ====================
    private static final class IngotOrGemBehavior implements PayloadItemBehavior {
        @Override
        public boolean matches(ItemStack stack) {
            return stack.is(Tags.Items.INGOTS) || stack.is(Tags.Items.GEMS);
        }

        @Override
        public void onHitEntity(ThrownItemPayloadEntity projectile, ServerLevel level, EntityHitResult hit, ItemStack stack) {
            Vec3 pos = hit.getLocation();
            Entity owner = projectile.getOwner();
            boolean isNetherite = stack.is(Items.NETHERITE_INGOT);
            DamageSource src = projectile.damageSources().thrown(projectile, owner != null ? owner : projectile);
            float baseDamage = isNetherite ? 12.5F : 9.5F;
            hit.getEntity().hurt(src, projectile.scaleAndClampDamage(baseDamage));

            level.playSound(null, pos.x, pos.y, pos.z,
                    SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, isNetherite ? 0.65F : 0.45F, isNetherite ? 1.5F : 1.85F);
            level.sendParticles(ParticleTypes.CRIT, pos.x, pos.y, pos.z, isNetherite ? 18 : 12, 0.2D, 0.2D, 0.2D, 0.25D);
            if (isNetherite) {
                level.sendParticles(ParticleTypes.LAVA, pos.x, pos.y, pos.z, 6, 0.2D, 0.2D, 0.2D, 0.08D);
            }
            PayloadHelper.spawnItemShatterParticles(level, stack, pos, 8);
            projectile.discard();
        }

        @Override
        public void onHitBlock(ThrownItemPayloadEntity projectile, ServerLevel level, BlockHitResult hit, ItemStack stack) {
            Vec3 pos = hit.getLocation();
            level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.35F, 1.9F);
            level.sendParticles(ParticleTypes.CRIT, pos.x, pos.y, pos.z, 8, 0.15D, 0.15D, 0.15D, 0.2D);
            PayloadHelper.spawnItemShatterParticles(level, stack, pos, 8);
            projectile.discard();
        }
    }

    // ==================== 7. 金属粒：高速破片 ====================
    private static final class NuggetBehavior implements PayloadItemBehavior {
        @Override
        public boolean matches(ItemStack stack) {
            return stack.is(Tags.Items.NUGGETS);
        }

        @Override
        public double launchSpeedMultiplier(ItemStack stack) {
            return 1.15D;
        }

        @Override
        public void onHitEntity(ThrownItemPayloadEntity projectile, ServerLevel level, EntityHitResult hit, ItemStack stack) {
            Vec3 pos = hit.getLocation();
            Entity owner = projectile.getOwner();
            DamageSource src = projectile.damageSources().thrown(projectile, owner != null ? owner : projectile);
            hit.getEntity().hurt(src, projectile.scaleAndClampDamage(7.0F));
            level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.35F, 2.0F);
            level.sendParticles(ParticleTypes.CRIT, pos.x, pos.y, pos.z, 8, 0.15D, 0.15D, 0.15D, 0.2D);
            PayloadHelper.spawnItemShatterParticles(level, stack, pos, 6);
            projectile.discard();
        }

        @Override
        public void onHitBlock(ThrownItemPayloadEntity projectile, ServerLevel level, BlockHitResult hit, ItemStack stack) {
            Vec3 pos = hit.getLocation();
            level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.3F, 2.0F);
            level.sendParticles(ParticleTypes.CRIT, pos.x, pos.y, pos.z, 6, 0.15D, 0.15D, 0.15D, 0.18D);
            PayloadHelper.spawnItemShatterParticles(level, stack, pos, 6);
            projectile.discard();
        }
    }

    // ==================== 8. 粘液球与岩浆膏：3 次弹性反射 + 强力击退 ====================
    private static final class SlimeOrMagmaCreamBehavior implements PayloadItemBehavior {
        @Override
        public boolean matches(ItemStack stack) {
            return stack.is(Tags.Items.SLIME_BALLS)
                    || stack.is(Items.SLIME_BALL)
                    || stack.is(Items.MAGMA_CREAM);
        }

        @Override
        public int initialBounces(ItemStack stack) {
            return SLIME_INITIAL_BOUNCES;
        }

        @Override
        public void onHitEntity(ThrownItemPayloadEntity projectile, ServerLevel level, EntityHitResult hit, ItemStack stack) {
            Entity target = hit.getEntity();
            Entity owner = projectile.getOwner();
            Vec3 pos = hit.getLocation();
            Vec3 vel = projectile.getDeltaMovement();
            DamageSource src = projectile.damageSources().thrown(projectile, owner != null ? owner : projectile);

            target.hurt(src, projectile.scaleAndClampDamage(1.5F));
            Vec3 horiz = new Vec3(vel.x, 0.0D, vel.z);
            Vec3 pushDir = horiz.lengthSqr() > 1.0E-5D ? horiz.normalize() : Vec3.ZERO;
            target.push(pushDir.x * 1.6D, 0.45D, pushDir.z * 1.6D);
            target.hurtMarked = true;

            if (stack.is(Items.MAGMA_CREAM)) {
                target.igniteForSeconds(4.0F);
                level.sendParticles(ParticleTypes.FLAME, pos.x, pos.y, pos.z, 10, 0.2D, 0.2D, 0.2D, 0.08D);
            }
            level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.SLIME_BLOCK_FALL, SoundSource.PLAYERS, 1.0F, 1.15F);
            level.sendParticles(ParticleTypes.ITEM_SLIME, pos.x, pos.y, pos.z, 14, 0.25D, 0.25D, 0.25D, 0.1D);
            projectile.discard();
        }

        @Override
        public void onHitBlock(ThrownItemPayloadEntity projectile, ServerLevel level, BlockHitResult hit, ItemStack stack) {
            Vec3 pos = hit.getLocation();
            Vec3 normal = Vec3.atLowerCornerOf(hit.getDirection().getNormal());
            int remaining = projectile.getRemainingBounces();
            if (remaining > 0) {
                Vec3 vel = projectile.getDeltaMovement();
                double dot = vel.dot(normal);
                Vec3 reflected = vel.subtract(normal.scale(2.0D * dot)).scale(SLIME_BOUNCE_RETENTION);
                if (reflected.lengthSqr() >= 0.04D) {
                    Vec3 safePos = pos.add(normal.scale(0.12D));
                    projectile.setPos(safePos);
                    projectile.setDeltaMovement(reflected);
                    projectile.setRemainingBounces(remaining - 1);
                    projectile.markBouncedThisTick();

                    level.playSound(null, pos.x, pos.y, pos.z,
                            SoundEvents.SLIME_BLOCK_FALL, SoundSource.PLAYERS, 0.9F, 1.1F + (3 - remaining) * 0.1F);
                    level.sendParticles(ParticleTypes.ITEM_SLIME, safePos.x, safePos.y, safePos.z,
                            10, 0.18D, 0.18D, 0.18D, 0.08D);
                    if (stack.is(Items.MAGMA_CREAM)) {
                        level.sendParticles(ParticleTypes.FLAME, safePos.x, safePos.y, safePos.z,
                                5, 0.15D, 0.15D, 0.15D, 0.05D);
                    }
                    return;
                }
            }
            level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.SLIME_BLOCK_FALL, SoundSource.PLAYERS, 0.75F, 1.0F);
            level.sendParticles(ParticleTypes.ITEM_SLIME, pos.x, pos.y, pos.z, 10, 0.2D, 0.2D, 0.2D, 0.08D);
            projectile.discard();
        }
    }

    // ==================== 9. 烈焰弹 / 烈焰粉 / 烈焰棒 ====================
    private static final class FirePayloadBehavior implements PayloadItemBehavior {
        @Override
        public boolean matches(ItemStack stack) {
            return stack.is(Items.FIRE_CHARGE) || stack.is(Items.BLAZE_POWDER) || stack.is(Items.BLAZE_ROD);
        }

        @Override
        public void onHitEntity(ThrownItemPayloadEntity projectile, ServerLevel level, EntityHitResult hit, ItemStack stack) {
            Entity target = hit.getEntity();
            Entity owner = projectile.getOwner();
            Vec3 pos = hit.getLocation();
            DamageSource src = projectile.damageSources().thrown(projectile, owner != null ? owner : projectile);

            float baseDamage = stack.is(Items.FIRE_CHARGE) ? 5.0F : (stack.is(Items.BLAZE_ROD) ? 4.5F : 3.5F);
            float burnSeconds = stack.is(Items.BLAZE_POWDER) ? 3.0F : 6.0F;
            target.hurt(src, projectile.scaleAndClampDamage(baseDamage));
            target.igniteForSeconds(burnSeconds);
            level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 0.75F, 1.2F);
            level.sendParticles(ParticleTypes.FLAME, pos.x, pos.y, pos.z, 16, 0.25D, 0.25D, 0.25D, 0.1D);
            projectile.discard();
        }

        @Override
        public void onHitBlock(ThrownItemPayloadEntity projectile, ServerLevel level, BlockHitResult hit, ItemStack stack) {
            Vec3 pos = hit.getLocation();
            Direction face = hit.getDirection();
            Entity owner = projectile.getOwner();
            if (stack.is(Items.FIRE_CHARGE) && owner instanceof Player) {
                BlockPos firePos = hit.getBlockPos().relative(face);
                if (PayloadHelper.canInteractWorld(projectile, level, firePos, owner)
                        && BaseFireBlock.canBePlacedAt(level, firePos, face)) {
                    level.setBlockAndUpdate(firePos, BaseFireBlock.getState(level, firePos));
                }
            }
            level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 0.7F, 1.15F);
            level.sendParticles(ParticleTypes.FLAME, pos.x, pos.y, pos.z, 12, 0.2D, 0.2D, 0.2D, 0.08D);
            projectile.discard();
        }
    }

    // ==================== 10. 龙息：生成龙息伤害云 ====================
    private static final class DragonBreathBehavior implements PayloadItemBehavior {
        @Override
        public boolean matches(ItemStack stack) {
            return stack.is(Items.DRAGON_BREATH);
        }

        @Override
        public void onHitEntity(ThrownItemPayloadEntity projectile, ServerLevel level, EntityHitResult hit, ItemStack stack) {
            Entity owner = projectile.getOwner();
            DamageSource src = projectile.damageSources().thrown(projectile, owner != null ? owner : projectile);
            hit.getEntity().hurt(src, projectile.scaleAndClampDamage(2.5F));
            spawnDragonBreathCloud(projectile, level, hit.getLocation(), owner);
            projectile.discard();
        }

        @Override
        public void onHitBlock(ThrownItemPayloadEntity projectile, ServerLevel level, BlockHitResult hit, ItemStack stack) {
            Vec3 pos = hit.getLocation().add(Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(0.15D));
            spawnDragonBreathCloud(projectile, level, pos, projectile.getOwner());
            projectile.discard();
        }

        private static void spawnDragonBreathCloud(
                ThrownItemPayloadEntity projectile,
                ServerLevel level,
                Vec3 pos,
                @Nullable Entity owner
        ) {
            AreaEffectCloud cloud = new AreaEffectCloud(level, pos.x, pos.y, pos.z);
            if (owner instanceof LivingEntity livingOwner) {
                cloud.setOwner(livingOwner);
            }
            cloud.setParticle(ParticleTypes.DRAGON_BREATH);
            cloud.setRadius(projectile.isPrimary() ? 2.5F : 1.5F);
            cloud.setDuration(projectile.isPrimary() ? 80 : 45);
            cloud.setWaitTime(5);
            cloud.addEffect(new MobEffectInstance(MobEffects.HARM, 1, 0));
            level.addFreshEntity(cloud);

            level.playSound(null, pos.x, pos.y, pos.z,
                    SoundEvents.DRAGON_FIREBALL_EXPLODE, SoundSource.PLAYERS, 0.85F, 1.05F);
            level.sendParticles(ParticleTypes.DRAGON_BREATH, pos.x, pos.y, pos.z,
                    16, 0.45D, 0.25D, 0.45D, 0.05D);
        }
    }

    // ==================== 11. 通用兜底 ====================
    private static final class GeneralFallbackBehavior implements PayloadItemBehavior {
        @Override
        public boolean matches(ItemStack stack) {
            return true;
        }

        @Override
        public void onHitEntity(ThrownItemPayloadEntity projectile, ServerLevel level, EntityHitResult hit, ItemStack stack) {
            Vec3 pos = hit.getLocation();
            Entity owner = projectile.getOwner();
            DamageSource src = projectile.damageSources().thrown(projectile, owner != null ? owner : projectile);
            hit.getEntity().hurt(src, projectile.scaleAndClampDamage(3.5F));
            PayloadHelper.spawnItemShatterParticles(level, stack, pos, 12);
            level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.ITEM_FRAME_REMOVE_ITEM, SoundSource.PLAYERS, 0.65F, 1.25F);
            projectile.discard();
        }

        @Override
        public void onHitBlock(ThrownItemPayloadEntity projectile, ServerLevel level, BlockHitResult hit, ItemStack stack) {
            PayloadHelper.spawnItemShatterParticles(level, stack, hit.getLocation(), 10);
            projectile.discard();
        }
    }
}
