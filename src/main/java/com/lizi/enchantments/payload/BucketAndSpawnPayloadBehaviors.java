package com.lizi.enchantments.payload;

import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.entity.ThrownItemPayloadEntity;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MilkBucketItem;
import net.minecraft.world.item.SolidBucketItem;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.EffectCures;

/**
 * 刷怪蛋与各类桶（水桶/岩浆桶/细雪桶/牛奶桶/生物水桶）投射策略：
 * - 刷怪蛋：主弹道在命中方块表面或命中位置生成对应生物（完整保留刷怪蛋实体数据），严格防多重射击刷怪。
 * - 水桶/生物水桶：命中方块倒水并释放鱼/美西螈/蝌蚪，命中着火/怕水目标灭火加伤，主弹道返还空桶。
 * - 岩浆桶：受 allowPlaceBlocks 与交互权限控制倒岩浆并点燃目标，返还空桶。
 * - 细雪桶：放置细雪并大幅冻结目标，返还空桶。
 * - 牛奶桶：远程驱散命中目标全部可被牛奶净化的状态效果，返还空桶。
 */
public final class BucketAndSpawnPayloadBehaviors {
    private BucketAndSpawnPayloadBehaviors() {
    }

    public static List<PayloadItemBehavior> createAll() {
        return List.of(
                new SpawnEggBehavior(),
                new MilkBucketBehavior(),
                new SolidBucketBehavior(),
                new FluidBucketBehavior()
        );
    }

    // ==================== 1. 刷怪蛋：落点生成生物 ====================
    private static final class SpawnEggBehavior implements PayloadItemBehavior {
        @Override
        public boolean matches(ItemStack stack) {
            return stack.getItem() instanceof SpawnEggItem;
        }

        @Override
        public boolean primaryOnlyMultishot(ItemStack stack) {
            return true;
        }

        @Override
        public void onHitEntity(ThrownItemPayloadEntity projectile, ServerLevel level, EntityHitResult hit, ItemStack stack) {
            Vec3 pos = hit.getLocation();
            BlockPos spawnPos = BlockPos.containing(pos);
            if (!trySpawnFromEgg(projectile, level, stack, spawnPos, false)) {
                PayloadHelper.dropItemSafely(projectile, level, stack, pos);
            }
            projectile.discard();
        }

        @Override
        public void onHitBlock(ThrownItemPayloadEntity projectile, ServerLevel level, BlockHitResult hit, ItemStack stack) {
            BlockPos hitPos = hit.getBlockPos();
            Direction face = hit.getDirection();
            BlockState hitState = level.getBlockState(hitPos);
            BlockPos spawnPos = hitState.getCollisionShape(level, hitPos).isEmpty()
                    ? hitPos
                    : hitPos.relative(face);
            boolean adjustY = !Objects.equals(hitPos, spawnPos) && face == Direction.UP;

            if (!trySpawnFromEgg(projectile, level, stack, spawnPos, adjustY)) {
                Vec3 dropPos = hit.getLocation().add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.25D));
                PayloadHelper.dropItemSafely(projectile, level, stack, dropPos);
            }
            projectile.discard();
        }

        private static boolean trySpawnFromEgg(
                ThrownItemPayloadEntity projectile,
                ServerLevel level,
                ItemStack stack,
                BlockPos spawnPos,
                boolean adjustYOffset
        ) {
            if (!LiziEnchantmentsConfig.PAYLOAD_SHOT_ALLOW_SPAWN_EGG_LAUNCH.get()) {
                return false;
            }
            Entity owner = projectile.getOwner();
            if (!PayloadHelper.canInteractWorld(projectile, level, spawnPos, owner)) {
                return false;
            }

            SpawnEggItem spawnEgg = (SpawnEggItem) stack.getItem();
            EntityType<?> entityType = spawnEgg.getType(stack);
            ResourceLocation typeId = BuiltInRegistries.ENTITY_TYPE.getKey(entityType);
            if (!projectile.isCreativeCopy()
                    && LiziEnchantmentsConfig.PAYLOAD_SHOT_ENTITY_BLACKLIST.get().contains(typeId.toString())) {
                return false;
            }

            Player player = owner instanceof Player p ? p : null;
            Entity spawned = entityType.spawn(
                    level,
                    stack,
                    player,
                    spawnPos,
                    MobSpawnType.SPAWN_EGG,
                    true,
                    adjustYOffset
            );
            if (spawned == null) {
                return false;
            }

            level.gameEvent(player, GameEvent.ENTITY_PLACE, spawnPos);
            level.playSound(null, spawnPos, SoundEvents.CHICKEN_EGG, SoundSource.PLAYERS, 0.85F, 1.15F);
            level.sendParticles(ParticleTypes.POOF,
                    spawned.getX(), spawned.getY() + spawned.getBbHeight() * 0.5D, spawned.getZ(),
                    10, 0.25D, 0.25D, 0.25D, 0.04D);
            return true;
        }
    }

    // ==================== 2. 牛奶桶：远程驱散弹 ====================
    private static final class MilkBucketBehavior implements PayloadItemBehavior {
        @Override
        public boolean matches(ItemStack stack) {
            return stack.getItem() instanceof MilkBucketItem;
        }

        @Override
        public boolean primaryOnlyMultishot(ItemStack stack) {
            return true;
        }

        @Override
        public void onHitEntity(ThrownItemPayloadEntity projectile, ServerLevel level, EntityHitResult hit, ItemStack stack) {
            Vec3 pos = hit.getLocation();
            if (hit.getEntity() instanceof LivingEntity living) {
                living.removeEffectsCuredBy(EffectCures.MILK);
            }
            level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.GENERIC_SPLASH, SoundSource.PLAYERS, 0.9F, 1.25F);
            level.sendParticles(ParticleTypes.CLOUD, pos.x, pos.y + 0.5D, pos.z, 18, 0.4D, 0.4D, 0.4D, 0.06D);
            PayloadHelper.dropItemSafely(projectile, level, new ItemStack(Items.BUCKET), pos);
            projectile.discard();
        }

        @Override
        public void onHitBlock(ThrownItemPayloadEntity projectile, ServerLevel level, BlockHitResult hit, ItemStack stack) {
            Vec3 pos = hit.getLocation().add(Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(0.25D));
            level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.GENERIC_SPLASH, SoundSource.PLAYERS, 0.8F, 1.2F);
            level.sendParticles(ParticleTypes.CLOUD, pos.x, pos.y, pos.z, 12, 0.3D, 0.2D, 0.3D, 0.04D);
            PayloadHelper.dropItemSafely(projectile, level, new ItemStack(Items.BUCKET), pos);
            projectile.discard();
        }
    }

    // ==================== 3. 细雪桶（SolidBucketItem） ====================
    private static final class SolidBucketBehavior implements PayloadItemBehavior {
        @Override
        public boolean matches(ItemStack stack) {
            return stack.getItem() instanceof SolidBucketItem;
        }

        @Override
        public boolean primaryOnlyMultishot(ItemStack stack) {
            return true;
        }

        @Override
        public void onHitEntity(ThrownItemPayloadEntity projectile, ServerLevel level, EntityHitResult hit, ItemStack stack) {
            Entity target = hit.getEntity();
            Entity owner = projectile.getOwner();
            Vec3 pos = hit.getLocation();
            SolidBucketItem bucket = (SolidBucketItem) stack.getItem();

            int required = target.getTicksRequiredToFreeze();
            target.setTicksFrozen(Math.min(required + 120, target.getTicksFrozen() + 160));
            if (target instanceof LivingEntity living) {
                living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 90, 1));
            }
            level.sendParticles(ParticleTypes.SNOWFLAKE, pos.x, pos.y + 0.5D, pos.z, 22, 0.45D, 0.45D, 0.45D, 0.05D);
            level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.BUCKET_EMPTY_POWDER_SNOW, SoundSource.PLAYERS, 1.0F, 1.0F);

            BlockPos placePos = target.blockPosition();
            if (LiziEnchantmentsConfig.PAYLOAD_SHOT_ALLOW_PLACE_BLOCKS.get()
                    && PayloadHelper.canInteractWorld(projectile, level, placePos, owner)) {
                Player player = owner instanceof Player p ? p : null;
                bucket.emptyContents(player, level, placePos, null);
            }
            PayloadHelper.dropItemSafely(projectile, level, new ItemStack(Items.BUCKET), pos);
            projectile.discard();
        }

        @Override
        public void onHitBlock(ThrownItemPayloadEntity projectile, ServerLevel level, BlockHitResult hit, ItemStack stack) {
            Entity owner = projectile.getOwner();
            Direction face = hit.getDirection();
            BlockPos placePos = hit.getBlockPos().relative(face);
            Vec3 dropPos = hit.getLocation().add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.25D));
            SolidBucketItem bucket = (SolidBucketItem) stack.getItem();

            boolean emptied = false;
            if (LiziEnchantmentsConfig.PAYLOAD_SHOT_ALLOW_PLACE_BLOCKS.get()
                    && PayloadHelper.canInteractWorld(projectile, level, placePos, owner)) {
                Player player = owner instanceof Player p ? p : null;
                emptied = bucket.emptyContents(player, level, placePos, hit);
            }
            PayloadHelper.dropItemSafely(projectile, level, emptied ? new ItemStack(Items.BUCKET) : stack, dropPos);
            projectile.discard();
        }
    }

    // ==================== 4. 流体桶与生物水桶（水/岩浆/鱼/美西螈/蝌蚪） ====================
    private static final class FluidBucketBehavior implements PayloadItemBehavior {
        @Override
        public boolean matches(ItemStack stack) {
            return stack.getItem() instanceof BucketItem bucket && bucket.content != Fluids.EMPTY;
        }

        @Override
        public boolean primaryOnlyMultishot(ItemStack stack) {
            return true;
        }

        @Override
        public void onHitEntity(ThrownItemPayloadEntity projectile, ServerLevel level, EntityHitResult hit, ItemStack stack) {
            BucketItem bucket = (BucketItem) stack.getItem();
            Entity target = hit.getEntity();
            Entity owner = projectile.getOwner();
            Vec3 pos = hit.getLocation();
            BlockPos placePos = target.blockPosition();
            Player player = owner instanceof Player p ? p : null;

            boolean isWater = bucket.content.defaultFluidState().is(FluidTags.WATER);
            boolean isLava = bucket.content.defaultFluidState().is(FluidTags.LAVA);

            if (isWater) {
                target.clearFire();
                if (target instanceof LivingEntity living && living.isSensitiveToWater()) {
                    DamageSource drown = projectile.damageSources().drown();
                    living.hurt(drown, projectile.scaleAndClampDamage(10.0F));
                }
                level.sendParticles(ParticleTypes.SPLASH, pos.x, pos.y + 0.5D, pos.z, 24, 0.45D, 0.45D, 0.45D, 0.15D);
            } else if (isLava) {
                DamageSource fire = projectile.damageSources().thrown(projectile, owner != null ? owner : projectile);
                target.hurt(fire, projectile.scaleAndClampDamage(6.0F));
                target.igniteForSeconds(6.0F);
                level.sendParticles(ParticleTypes.LAVA, pos.x, pos.y + 0.5D, pos.z, 12, 0.35D, 0.35D, 0.35D, 0.08D);
            }

            if (LiziEnchantmentsConfig.PAYLOAD_SHOT_ALLOW_PLACE_BLOCKS.get()
                    && PayloadHelper.canInteractWorld(projectile, level, placePos, owner)) {
                if (bucket.emptyContents(player, level, placePos, null, stack)) {
                    bucket.checkExtraContent(player, level, stack, placePos);
                }
            }
            PayloadHelper.dropItemSafely(projectile, level, new ItemStack(Items.BUCKET), pos);
            projectile.discard();
        }

        @Override
        public void onHitBlock(ThrownItemPayloadEntity projectile, ServerLevel level, BlockHitResult hit, ItemStack stack) {
            BucketItem bucket = (BucketItem) stack.getItem();
            Entity owner = projectile.getOwner();
            Player player = owner instanceof Player p ? p : null;
            Direction face = hit.getDirection();
            BlockPos hitPos = hit.getBlockPos();
            BlockState hitState = level.getBlockState(hitPos);
            BlockPos placePos = hitState.canBeReplaced(bucket.content) ? hitPos : hitPos.relative(face);
            Vec3 dropPos = hit.getLocation().add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.25D));

            boolean emptied = false;
            if (LiziEnchantmentsConfig.PAYLOAD_SHOT_ALLOW_PLACE_BLOCKS.get()
                    && PayloadHelper.canInteractWorld(projectile, level, placePos, owner)) {
                if (bucket.emptyContents(player, level, placePos, hit, stack)) {
                    bucket.checkExtraContent(player, level, stack, placePos);
                    emptied = true;
                }
            }
            PayloadHelper.dropItemSafely(projectile, level, emptied ? new ItemStack(Items.BUCKET) : stack, dropPos);
            projectile.discard();
        }
    }
}
