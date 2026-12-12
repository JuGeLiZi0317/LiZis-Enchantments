package com.lizi.enchantments.payload;

import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.entity.ThrownItemPayloadEntity;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 终局物品与稀有奇物专属投射策略集合：
 * - 下界之星（凋灵星核湮灭 + 友军再生）
 * - 回响碎片（直线穿透监守者音爆）
 * - 重核心（高重力落差粉碎重击 + 孤品保护永不销毁）
 * - 海洋之心（潮涌水环灭火 + 怕水生物特攻 + 友军潮涌祝福）
 * - 附魔金苹果（友军远程圣光全套祝福 / 亡灵生物神圣净化）
 * - 末地水晶（可控高能爆破 / 黑曜石或基岩顶面直接生成水晶）
 * - 不死图腾（移出黑名单后射中队友触发远程救场圣光）
 */
public final class EndgamePayloadBehaviors {
    private EndgamePayloadBehaviors() {
    }

    public static List<PayloadItemBehavior> createAll() {
        return List.of(
                new NetherStarBehavior(),
                new EchoShardBehavior(),
                new HeavyCoreBehavior(),
                new HeartOfTheSeaBehavior(),
                new EnchantedGoldenAppleBehavior(),
                new EndCrystalBehavior(),
                new TotemOfUndyingBehavior()
        );
    }

    // ==================== 1. 下界之星：凋灵星核湮灭 ====================
    private static final class NetherStarBehavior implements PayloadItemBehavior {
        @Override
        public boolean matches(ItemStack stack) {
            return stack.is(Items.NETHER_STAR);
        }

        @Override
        public boolean primaryOnlyMultishot(ItemStack stack) {
            return true;
        }

        @Override
        public void onFlightTick(ThrownItemPayloadEntity projectile, ServerLevel level, ItemStack stack) {
            level.sendParticles(ParticleTypes.END_ROD, projectile.getX(), projectile.getY(), projectile.getZ(),
                    2, 0.08D, 0.08D, 0.08D, 0.01D);
            if (projectile.tickCount % 2 == 0) {
                level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, projectile.getX(), projectile.getY(), projectile.getZ(),
                        1, 0.05D, 0.05D, 0.05D, 0.01D);
            }
        }

        @Override
        public void onHitEntity(ThrownItemPayloadEntity projectile, ServerLevel level, EntityHitResult hit, ItemStack stack) {
            detonateNetherStar(projectile, level, hit.getLocation(), stack);
        }

        @Override
        public void onHitBlock(ThrownItemPayloadEntity projectile, ServerLevel level, BlockHitResult hit, ItemStack stack) {
            Vec3 pos = hit.getLocation().add(Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(0.25D));
            detonateNetherStar(projectile, level, pos, stack);
        }

        private static void detonateNetherStar(ThrownItemPayloadEntity projectile, ServerLevel level, Vec3 pos, ItemStack stack) {
            Entity owner = projectile.getOwner();
            if (LiziEnchantmentsConfig.PAYLOAD_SHOT_ALLOW_DESTRUCTIVE_ENDGAME_EXPLOSIONS.get()) {
                level.explode(projectile, pos.x, pos.y, pos.z, 3.2F, PayloadHelper.endgameExplosionMode());
            } else {
                level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.3F, 0.85F);
            }

            level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.WITHER_SPAWN, SoundSource.PLAYERS, 0.65F, 1.45F);
            level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, pos.x, pos.y, pos.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
            level.sendParticles(ParticleTypes.END_ROD, pos.x, pos.y, pos.z, 36, 1.6D, 1.2D, 1.6D, 0.18D);
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, pos.x, pos.y, pos.z, 24, 1.4D, 1.0D, 1.4D, 0.12D);

            double radius = 5.5D;
            AABB box = new AABB(pos, pos).inflate(radius);
            DamageSource damageSource = projectile.damageSources().indirectMagic(projectile, owner != null ? owner : projectile);
            float baseDamage = projectile.scaleAndClampDamage(18.0F);

            for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive)) {
                if (target.isSpectator()) {
                    continue;
                }
                double dist = target.position().distanceTo(pos);
                if (dist > radius) {
                    continue;
                }
                if (PayloadHelper.isFriendlyTarget(owner, target)) {
                    target.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 1));
                    level.sendParticles(ParticleTypes.HEART, target.getX(), target.getY() + target.getBbHeight(), target.getZ(),
                            4, 0.3D, 0.2D, 0.3D, 0.02D);
                    continue;
                }
                float falloff = (float) Mth.clamp(1.0D - (dist / radius) * 0.5D, 0.45D, 1.0D);
                target.hurt(damageSource, baseDamage * falloff);
                target.addEffect(new MobEffectInstance(MobEffects.WITHER, 120, 1));
                Vec3 push = target.position().subtract(pos);
                if (push.lengthSqr() > 1.0E-4D) {
                    Vec3 dir = push.normalize();
                    target.push(dir.x * 1.1D, 0.4D, dir.z * 1.1D);
                    target.hurtMarked = true;
                }
            }

            if (!LiziEnchantmentsConfig.PAYLOAD_SHOT_CONSUME_ENDGAME_RELICS.get()) {
                PayloadHelper.dropProtectedRelic(projectile, level, stack, pos);
            }
            projectile.discard();
        }
    }

    // ==================== 2. 回响碎片：深暗音爆弹 ====================
    private static final class EchoShardBehavior implements PayloadItemBehavior {
        @Override
        public boolean matches(ItemStack stack) {
            return stack.is(Items.ECHO_SHARD);
        }

        @Override
        public void onFlightTick(ThrownItemPayloadEntity projectile, ServerLevel level, ItemStack stack) {
            if (projectile.tickCount % 2 == 0) {
                level.sendParticles(ParticleTypes.SCULK_SOUL, projectile.getX(), projectile.getY(), projectile.getZ(),
                        1, 0.05D, 0.05D, 0.05D, 0.01D);
            }
        }

        @Override
        public void onHitEntity(ThrownItemPayloadEntity projectile, ServerLevel level, EntityHitResult hit, ItemStack stack) {
            fireMiniSonicBoom(projectile, level, hit.getLocation());
            projectile.discard();
        }

        @Override
        public void onHitBlock(ThrownItemPayloadEntity projectile, ServerLevel level, BlockHitResult hit, ItemStack stack) {
            fireMiniSonicBoom(projectile, level, hit.getLocation());
            projectile.discard();
        }

        private static void fireMiniSonicBoom(ThrownItemPayloadEntity projectile, ServerLevel level, Vec3 origin) {
            Entity owner = projectile.getOwner();
            Vec3 vel = projectile.getDeltaMovement();
            Vec3 dir = vel.lengthSqr() > 1.0E-5D
                    ? vel.normalize()
                    : (owner != null ? owner.getLookAngle().normalize() : new Vec3(0.0D, 0.0D, 1.0D));

            level.playSound(null, origin.x, origin.y, origin.z,
                    SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 1.15F, 1.25F);

            DamageSource sonicSource = projectile.damageSources().sonicBoom(owner != null ? owner : projectile);
            float damage = projectile.scaleAndClampDamage(13.0F);
            Set<Integer> hitIds = new HashSet<>();

            // 沿弹道方向释放 10 格直线穿透音爆
            int steps = 10;
            for (int i = 0; i <= steps; i++) {
                Vec3 point = origin.add(dir.scale(i * 0.95D));
                if (i % 2 == 0) {
                    level.sendParticles(ParticleTypes.SONIC_BOOM, point.x, point.y, point.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
                }
                AABB slice = new AABB(point, point).inflate(1.15D);
                for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, slice, LivingEntity::isAlive)) {
                    if (target.isSpectator() || !hitIds.add(target.getId()) || PayloadHelper.isFriendlyTarget(owner, target)) {
                        continue;
                    }
                    target.hurt(sonicSource, damage);
                    target.push(dir.x * 1.45D, 0.4D, dir.z * 1.45D);
                    target.hurtMarked = true;
                }
            }
        }
    }

    // ==================== 3. 重核心：高重力粉碎重击（永不销毁） ====================
    private static final class HeavyCoreBehavior implements PayloadItemBehavior {
        @Override
        public boolean matches(ItemStack stack) {
            return stack.is(Items.HEAVY_CORE);
        }

        @Override
        public double gravityOverride(ItemStack stack) {
            // 沉重金属核：接近 2 倍普通重力，抛物线更具坠落砸击感
            return 0.095D;
        }

        @Override
        public boolean primaryOnlyMultishot(ItemStack stack) {
            return true;
        }

        @Override
        public void onFlightTick(ThrownItemPayloadEntity projectile, ServerLevel level, ItemStack stack) {
            level.sendParticles(ParticleTypes.SMOKE, projectile.getX(), projectile.getY(), projectile.getZ(),
                    1, 0.04D, 0.04D, 0.04D, 0.01D);
        }

        @Override
        public void onHitEntity(ThrownItemPayloadEntity projectile, ServerLevel level, EntityHitResult hit, ItemStack stack) {
            Vec3 pos = hit.getLocation();
            Entity target = hit.getEntity();
            Entity owner = projectile.getOwner();
            double dropHeight = Math.max(0.0D, projectile.getLaunchY() - pos.y);
            // 复用 1.21 重锤思路：基础重击 10 + 每下落 1 格追加 2.2 伤害
            float rawDamage = 10.0F + (float) (dropHeight * 2.2D);
            float damage = projectile.scaleAndClampDamage(rawDamage);
            DamageSource damageSource = projectile.damageSources().thrown(projectile, owner != null ? owner : projectile);
            target.hurt(damageSource, damage);

            unleashHeavySmashWave(projectile, level, pos, target, dropHeight);
            PayloadHelper.dropProtectedRelic(projectile, level, stack, pos);
            projectile.discard();
        }

        @Override
        public void onHitBlock(ThrownItemPayloadEntity projectile, ServerLevel level, BlockHitResult hit, ItemStack stack) {
            Vec3 pos = hit.getLocation().add(Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(0.25D));
            double dropHeight = Math.max(0.0D, projectile.getLaunchY() - pos.y);
            unleashHeavySmashWave(projectile, level, pos, null, dropHeight);
            PayloadHelper.dropProtectedRelic(projectile, level, stack, pos);
            projectile.discard();
        }

        private static void unleashHeavySmashWave(
                ThrownItemPayloadEntity projectile,
                ServerLevel level,
                Vec3 pos,
                Entity directTarget,
                double dropHeight
        ) {
            Entity owner = projectile.getOwner();
            boolean heavy = dropHeight >= 5.0D;
            level.playSound(null, pos.x, pos.y, pos.z,
                    heavy ? SoundEvents.MACE_SMASH_GROUND_HEAVY : SoundEvents.MACE_SMASH_GROUND,
                    SoundSource.PLAYERS, 1.15F, 0.95F);
            level.sendParticles(ParticleTypes.GUST_EMITTER_SMALL, pos.x, pos.y + 0.1D, pos.z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
            level.sendParticles(ParticleTypes.CRIT, pos.x, pos.y + 0.2D, pos.z, 22, 1.1D, 0.3D, 1.1D, 0.25D);

            double radius = heavy ? 4.5D : 3.2D;
            float waveDamage = projectile.scaleAndClampDamage(heavy ? 8.0F : 4.5F);
            DamageSource waveSource = projectile.damageSources().thrown(projectile, owner != null ? owner : projectile);
            AABB area = new AABB(pos, pos).inflate(radius);
            for (LivingEntity nearby : level.getEntitiesOfClass(LivingEntity.class, area, LivingEntity::isAlive)) {
                if (nearby == directTarget || nearby.isSpectator() || PayloadHelper.isFriendlyTarget(owner, nearby)) {
                    continue;
                }
                double dist = nearby.position().distanceTo(pos);
                if (dist > radius) {
                    continue;
                }
                nearby.hurt(waveSource, waveDamage * (float) (1.0D - dist / (radius * 1.4D)));
                Vec3 away = nearby.position().subtract(pos);
                Vec3 dir = away.horizontalDistanceSqr() > 1.0E-4D
                        ? new Vec3(away.x, 0.0D, away.z).normalize()
                        : Vec3.ZERO;
                nearby.push(dir.x * 1.2D, heavy ? 0.65D : 0.45D, dir.z * 1.2D);
                nearby.hurtMarked = true;
            }
        }
    }

    // ==================== 4. 海洋之心：潮涌海啸核心 ====================
    private static final class HeartOfTheSeaBehavior implements PayloadItemBehavior {
        @Override
        public boolean matches(ItemStack stack) {
            return stack.is(Items.HEART_OF_THE_SEA);
        }

        @Override
        public boolean primaryOnlyMultishot(ItemStack stack) {
            return true;
        }

        @Override
        public void onFlightTick(ThrownItemPayloadEntity projectile, ServerLevel level, ItemStack stack) {
            level.sendParticles(ParticleTypes.NAUTILUS, projectile.getX(), projectile.getY(), projectile.getZ(),
                    1, 0.08D, 0.08D, 0.08D, 0.02D);
        }

        @Override
        public void onHitEntity(ThrownItemPayloadEntity projectile, ServerLevel level, EntityHitResult hit, ItemStack stack) {
            unleashTidalPulse(projectile, level, hit.getLocation(), stack);
        }

        @Override
        public void onHitBlock(ThrownItemPayloadEntity projectile, ServerLevel level, BlockHitResult hit, ItemStack stack) {
            Vec3 pos = hit.getLocation().add(Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(0.25D));
            unleashTidalPulse(projectile, level, pos, stack);
        }

        private static void unleashTidalPulse(ThrownItemPayloadEntity projectile, ServerLevel level, Vec3 pos, ItemStack stack) {
            Entity owner = projectile.getOwner();
            level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.CONDUIT_ACTIVATE, SoundSource.PLAYERS, 1.15F, 1.2F);
            level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, SoundSource.PLAYERS, 0.9F, 1.0F);
            level.sendParticles(ParticleTypes.SPLASH, pos.x, pos.y + 0.3D, pos.z, 45, 1.8D, 0.7D, 1.8D, 0.25D);
            level.sendParticles(ParticleTypes.NAUTILUS, pos.x, pos.y + 0.5D, pos.z, 24, 1.4D, 0.8D, 1.4D, 0.1D);

            // 熄灭周边明火（仅主弹道且具备世界交互权限时）
            BlockPos center = BlockPos.containing(pos);
            if (PayloadHelper.canInteractWorld(projectile, level, center, owner)) {
                for (BlockPos p : BlockPos.betweenClosed(center.offset(-2, -1, -2), center.offset(2, 2, 2))) {
                    BlockState state = level.getBlockState(p);
                    if (state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE)) {
                        level.removeBlock(p, false);
                    }
                }
            }

            double radius = 5.0D;
            AABB box = new AABB(pos, pos).inflate(radius);
            DamageSource damageSource = projectile.damageSources().drown();
            for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive)) {
                if (target.isSpectator() || target.position().distanceTo(pos) > radius) {
                    continue;
                }
                target.clearFire();
                if (PayloadHelper.isFriendlyTarget(owner, target)) {
                    target.addEffect(new MobEffectInstance(MobEffects.CONDUIT_POWER, 300, 0));
                    target.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 300, 0));
                    continue;
                }
                // 对烈焰人、末影人、炽足兽等怕水生物造成巨额特攻伤害
                float baseDmg = target.isSensitiveToWater() ? 18.0F : 7.5F;
                target.hurt(damageSource, projectile.scaleAndClampDamage(baseDmg));
                Vec3 away = target.position().subtract(pos);
                if (away.lengthSqr() > 1.0E-4D) {
                    Vec3 dir = away.normalize();
                    target.push(dir.x * 1.15D, 0.42D, dir.z * 1.15D);
                    target.hurtMarked = true;
                }
            }

            if (!LiziEnchantmentsConfig.PAYLOAD_SHOT_CONSUME_ENDGAME_RELICS.get()) {
                PayloadHelper.dropProtectedRelic(projectile, level, stack, pos);
            }
            projectile.discard();
        }
    }

    // ==================== 5. 附魔金苹果：友军圣光祝福 / 亡灵净化 ====================
    private static final class EnchantedGoldenAppleBehavior implements PayloadItemBehavior {
        @Override
        public boolean matches(ItemStack stack) {
            return stack.is(Items.ENCHANTED_GOLDEN_APPLE);
        }

        @Override
        public boolean primaryOnlyMultishot(ItemStack stack) {
            return true;
        }

        @Override
        public void onFlightTick(ThrownItemPayloadEntity projectile, ServerLevel level, ItemStack stack) {
            if (projectile.tickCount % 2 == 0) {
                level.sendParticles(ParticleTypes.ENCHANT, projectile.getX(), projectile.getY(), projectile.getZ(),
                        2, 0.1D, 0.1D, 0.1D, 0.02D);
            }
        }

        @Override
        public void onHitEntity(ThrownItemPayloadEntity projectile, ServerLevel level, EntityHitResult hit, ItemStack stack) {
            Entity target = hit.getEntity();
            Entity owner = projectile.getOwner();
            Vec3 pos = hit.getLocation();

            if (target instanceof LivingEntity living) {
                if (living.getType().is(EntityTypeTags.UNDEAD)) {
                    // 亡灵生物：神圣净化光爆
                    DamageSource holySource = projectile.damageSources().indirectMagic(projectile, owner != null ? owner : projectile);
                    living.hurt(holySource, projectile.scaleAndClampDamage(22.0F));
                    living.addEffect(new MobEffectInstance(MobEffects.GLOWING, 200, 0));
                    living.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200, 1));
                    level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0F, 1.5F);
                    level.sendParticles(ParticleTypes.END_ROD, pos.x, pos.y + 0.5D, pos.z, 28, 0.5D, 0.7D, 0.5D, 0.15D);
                } else {
                    // 友军/玩家/非亡灵生物：远程施加全套附魔金苹果祝福
                    living.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 400, 1));
                    living.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 6000, 0));
                    living.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 6000, 0));
                    living.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 2400, 3));
                    level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.9F, 1.35F);
                    level.sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.x, pos.y + 0.6D, pos.z, 20, 0.5D, 0.6D, 0.5D, 0.08D);
                    level.sendParticles(ParticleTypes.HEART, pos.x, pos.y + 1.0D, pos.z, 6, 0.4D, 0.3D, 0.4D, 0.04D);
                }
            }
            projectile.discard();
        }

        @Override
        public void onHitBlock(ThrownItemPayloadEntity projectile, ServerLevel level, BlockHitResult hit, ItemStack stack) {
            // 未击中目标时温柔落地返还，避免珍贵附魔金苹果射偏直接碎掉
            Vec3 pos = hit.getLocation().add(Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(0.25D));
            PayloadHelper.dropItemSafely(projectile, level, stack, pos);
            projectile.discard();
        }
    }

    // ==================== 6. 末地水晶：可控末影爆破 / 顶面放置水晶 ====================
    private static final class EndCrystalBehavior implements PayloadItemBehavior {
        @Override
        public boolean matches(ItemStack stack) {
            return stack.is(Items.END_CRYSTAL);
        }

        @Override
        public boolean primaryOnlyMultishot(ItemStack stack) {
            return true;
        }

        @Override
        public void onFlightTick(ThrownItemPayloadEntity projectile, ServerLevel level, ItemStack stack) {
            if (projectile.tickCount % 2 == 0) {
                level.sendParticles(ParticleTypes.DRAGON_BREATH, projectile.getX(), projectile.getY(), projectile.getZ(),
                        1, 0.06D, 0.06D, 0.06D, 0.01D);
            }
        }

        @Override
        public void onHitEntity(ThrownItemPayloadEntity projectile, ServerLevel level, EntityHitResult hit, ItemStack stack) {
            Vec3 pos = hit.getLocation();
            level.explode(projectile, pos.x, pos.y, pos.z, 5.0F, PayloadHelper.endgameExplosionMode());
            projectile.discard();
        }

        @Override
        public void onHitBlock(ThrownItemPayloadEntity projectile, ServerLevel level, BlockHitResult hit, ItemStack stack) {
            BlockPos hitPos = hit.getBlockPos();
            BlockState state = level.getBlockState(hitPos);
            BlockPos above = hitPos.above();
            Entity owner = projectile.getOwner();

            // 命中黑曜石/基岩顶面且允许放置时，直接原位放置一颗真实末地水晶
            if (hit.getDirection() == Direction.UP
                    && (state.is(Blocks.OBSIDIAN) || state.is(Blocks.BEDROCK))
                    && PayloadHelper.canInteractWorld(projectile, level, above, owner)
                    && level.isEmptyBlock(above)
                    && level.getEntities(null, new AABB(above.getX(), above.getY(), above.getZ(),
                            above.getX() + 1.0D, above.getY() + 2.0D, above.getZ() + 1.0D)).isEmpty()) {
                EndCrystal crystal = new EndCrystal(level, above.getX() + 0.5D, above.getY(), above.getZ() + 0.5D);
                crystal.setShowBottom(false);
                level.addFreshEntity(crystal);
                level.playSound(null, above, SoundEvents.END_PORTAL_FRAME_FILL, SoundSource.BLOCKS, 0.9F, 1.3F);
                projectile.discard();
                return;
            }

            Vec3 pos = hit.getLocation();
            level.explode(projectile, pos.x, pos.y, pos.z, 5.0F, PayloadHelper.endgameExplosionMode());
            projectile.discard();
        }
    }

    // ==================== 7. 不死图腾：远程救场圣光（移出黑名单后可用） ====================
    private static final class TotemOfUndyingBehavior implements PayloadItemBehavior {
        @Override
        public boolean matches(ItemStack stack) {
            return stack.is(Items.TOTEM_OF_UNDYING);
        }

        @Override
        public boolean primaryOnlyMultishot(ItemStack stack) {
            return true;
        }

        @Override
        public void onHitEntity(ThrownItemPayloadEntity projectile, ServerLevel level, EntityHitResult hit, ItemStack stack) {
            Vec3 pos = hit.getLocation();
            if (hit.getEntity() instanceof LivingEntity living) {
                living.removeAllEffects();
                living.setHealth(Math.min(living.getMaxHealth(), Math.max(living.getHealth(), 6.0F)));
                living.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 900, 1));
                living.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 100, 1));
                living.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 800, 0));
                level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 1.0F, 1.05F);
                level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, pos.x, pos.y + 0.6D, pos.z, 36, 0.5D, 0.6D, 0.5D, 0.35D);
            }
            projectile.discard();
        }

        @Override
        public void onHitBlock(ThrownItemPayloadEntity projectile, ServerLevel level, BlockHitResult hit, ItemStack stack) {
            // 射偏落地安全返还不死图腾
            Vec3 pos = hit.getLocation().add(Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(0.25D));
            PayloadHelper.dropItemSafely(projectile, level, stack, pos);
            projectile.discard();
        }
    }
}
