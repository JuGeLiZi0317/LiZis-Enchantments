package com.lizi.enchantments.payload;

import com.lizi.enchantments.entity.ThrownItemPayloadEntity;
import com.lizi.enchantments.util.LiziEntityHelper;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.entity.vehicle.ChestBoat;
import net.minecraft.world.entity.vehicle.MinecartTNT;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.Instrument;
import net.minecraft.world.item.InstrumentItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MinecartItem;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.SuspiciousStewEffects;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.BaseRailBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.GrowingPlantHeadBlock;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.IShearable;

/**
 * 远程右键交互行为策略集合：
 * - 骨粉（远程催熟作物/树苗/草方块/水下植物）
 * - 打火石（远程点火/引爆 TNT/点燃苦力怕引信 + 扣耐久返还）
 * - 剪刀（远程剃羊毛/剪哞菇/剪雪傀儡/截断藤蔓 + 扣耐久返还）
 * - 染料 / 荧光墨囊 / 墨囊（远程染色/点亮告示牌/标点发光/喷墨致盲）
 * - 紫颂果（命中实体随机瞬移送走目标）
 * - 船与竹筏（放船 / 命中非 Boss 陆地生物强行塞进船里）
 * - 矿车与 TNT 矿车（上轨加速 / TNT 矿车激活冲锋）
 * - 钟 & 山羊角（远程鸣钟高亮敌怪 / 按音色吹响号角震慑击退并返还）
 * - 普通药水 / 蜂蜜瓶 / 谜之炖菜 / 各类食物（远程喂食动物繁殖、喂队友回饱食、毒食物挂 Debuff）
 */
public final class InteractivePayloadBehaviors {
    private InteractivePayloadBehaviors() {
    }

    public static List<PayloadItemBehavior> createAll() {
        return List.of(
                new BoneMealBehavior(),
                new FlintAndSteelBehavior(),
                new ShearsBehavior(),
                new DyeBehavior(),
                new InkSacBehavior(),
                new ChorusFruitBehavior(),
                new BoatBehavior(),
                new MinecartBehavior(),
                new BellBehavior(),
                new GoatHornBehavior(),
                new DrinkableConsumableBehavior(),
                new FoodBehavior()
        );
    }

    // ==================== 1. 骨粉：远程催熟 ====================
    private static final class BoneMealBehavior implements PayloadItemBehavior {
        @Override
        public boolean matches(ItemStack stack) {
            return stack.is(Items.BONE_MEAL);
        }

        @Override
        public void onHitEntity(ThrownItemPayloadEntity projectile, ServerLevel level, EntityHitResult hit, ItemStack stack) {
            Entity owner = projectile.getOwner();
            DamageSource src = projectile.damageSources().thrown(projectile, owner != null ? owner : projectile);
            hit.getEntity().hurt(src, projectile.scaleAndClampDamage(2.0F));
            PayloadHelper.spawnItemShatterParticles(level, stack, hit.getLocation(), 10);
            projectile.discard();
        }

        @Override
        public void onHitBlock(ThrownItemPayloadEntity projectile, ServerLevel level, BlockHitResult hit, ItemStack stack) {
            BlockPos hitPos = hit.getBlockPos();
            Direction face = hit.getDirection();
            Entity owner = projectile.getOwner();
            if (PayloadHelper.canInteractWorld(projectile, level, hitPos, owner)) {
                Player player = owner instanceof Player p ? p : null;
                ItemStack working = stack.copyWithCount(1);
                boolean grew = BoneMealItem.applyBonemeal(working, level, hitPos, player);
                if (!grew) {
                    BlockPos adjacent = hitPos.relative(face);
                    grew = BoneMealItem.growWaterPlant(working, level, adjacent, face);
                }
                if (grew) {
                    level.playSound(null, hitPos, SoundEvents.BONE_MEAL_USE, SoundSource.BLOCKS, 1.0F, 1.0F);
                    level.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                            hitPos.getX() + 0.5D, hitPos.getY() + 0.7D, hitPos.getZ() + 0.5D,
                            14, 0.5D, 0.4D, 0.5D, 0.05D);
                    projectile.discard();
                    return;
                }
            }
            PayloadHelper.spawnItemShatterParticles(level, stack, hit.getLocation(), 10);
            projectile.discard();
        }
    }

    // ==================== 2. 打火石：远程点火 / 引爆 TNT / 点燃苦力怕 ====================
    private static final class FlintAndSteelBehavior implements PayloadItemBehavior {
        @Override
        public boolean matches(ItemStack stack) {
            return stack.is(Items.FLINT_AND_STEEL);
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

            if (target instanceof Creeper creeper) {
                creeper.ignite();
            } else {
                DamageSource src = projectile.damageSources().thrown(projectile, owner != null ? owner : projectile);
                target.hurt(src, projectile.scaleAndClampDamage(3.0F));
                target.igniteForSeconds(5.0F);
            }
            level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.FLINTANDSTEEL_USE, SoundSource.PLAYERS, 1.0F, 1.05F);
            level.sendParticles(ParticleTypes.FLAME, pos.x, pos.y + 0.4D, pos.z, 12, 0.25D, 0.25D, 0.25D, 0.06D);
            PayloadHelper.handleToolDurabilityReturn(projectile, level, stack, pos, owner, 1);
            projectile.discard();
        }

        @Override
        public void onHitBlock(ThrownItemPayloadEntity projectile, ServerLevel level, BlockHitResult hit, ItemStack stack) {
            BlockPos hitPos = hit.getBlockPos();
            Direction face = hit.getDirection();
            Entity owner = projectile.getOwner();
            LivingEntity igniter = owner instanceof LivingEntity l ? l : null;
            Vec3 dropPos = hit.getLocation().add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.25D));

            if (PayloadHelper.canInteractWorld(projectile, level, hitPos, owner)) {
                BlockState hitState = level.getBlockState(hitPos);
                if (hitState.getBlock() instanceof TntBlock tntBlock) {
                    tntBlock.onCaughtFire(hitState, level, hitPos, face, igniter);
                    level.removeBlock(hitPos, false);
                    level.playSound(null, hitPos, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 1.0F, 1.0F);
                } else {
                    BlockPos firePos = hitPos.relative(face);
                    if (PayloadHelper.canInteractWorld(projectile, level, firePos, owner)
                            && BaseFireBlock.canBePlacedAt(level, firePos, face)) {
                        level.setBlockAndUpdate(firePos, BaseFireBlock.getState(level, firePos));
                        level.playSound(null, firePos, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 1.0F, 1.0F);
                    }
                }
            }
            PayloadHelper.handleToolDurabilityReturn(projectile, level, stack, dropPos, owner, 1);
            projectile.discard();
        }
    }

    // ==================== 3. 剪刀：远程剃毛 / 剪实体 / 截断藤蔓 ====================
    private static final class ShearsBehavior implements PayloadItemBehavior {
        @Override
        public boolean matches(ItemStack stack) {
            return stack.getItem() instanceof ShearsItem;
        }

        @Override
        public boolean primaryOnlyMultishot(ItemStack stack) {
            return true;
        }

        @Override
        public void onHitEntity(ThrownItemPayloadEntity projectile, ServerLevel level, EntityHitResult hit, ItemStack stack) {
            Entity target = hit.getEntity();
            Entity owner = projectile.getOwner();
            Player player = owner instanceof Player p ? p : null;
            Vec3 pos = hit.getLocation();

            if (projectile.isPrimary() && target instanceof IShearable shearable
                    && shearable.isShearable(player, stack, level, target.blockPosition())) {
                List<ItemStack> drops = shearable.onSheared(player, stack, level, target.blockPosition());
                for (ItemStack drop : drops) {
                    shearable.spawnShearedDrop(level, target.blockPosition(), drop);
                }
                level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.SHEEP_SHEAR, SoundSource.PLAYERS, 1.0F, 1.0F);
                level.gameEvent(player, GameEvent.SHEAR, target.position());
            } else {
                DamageSource src = projectile.damageSources().thrown(projectile, owner != null ? owner : projectile);
                target.hurt(src, projectile.scaleAndClampDamage(3.5F));
                level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.SHEEP_SHEAR, SoundSource.PLAYERS, 0.8F, 1.25F);
            }

            PayloadHelper.handleToolDurabilityReturn(projectile, level, stack, pos, owner, 1);
            projectile.discard();
        }

        @Override
        public void onHitBlock(ThrownItemPayloadEntity projectile, ServerLevel level, BlockHitResult hit, ItemStack stack) {
            BlockPos hitPos = hit.getBlockPos();
            Direction face = hit.getDirection();
            Entity owner = projectile.getOwner();
            Vec3 dropPos = hit.getLocation().add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.25D));

            if (PayloadHelper.canInteractWorld(projectile, level, hitPos, owner)) {
                BlockState state = level.getBlockState(hitPos);
                if (state.getBlock() instanceof GrowingPlantHeadBlock
                        && state.hasProperty(GrowingPlantHeadBlock.AGE)
                        && state.getValue(GrowingPlantHeadBlock.AGE) < GrowingPlantHeadBlock.MAX_AGE) {
                    level.setBlockAndUpdate(hitPos, state.setValue(GrowingPlantHeadBlock.AGE, GrowingPlantHeadBlock.MAX_AGE));
                    level.playSound(null, hitPos, SoundEvents.SHEEP_SHEAR, SoundSource.BLOCKS, 0.9F, 1.1F);
                }
            }
            PayloadHelper.handleToolDurabilityReturn(projectile, level, stack, dropPos, owner, 1);
            projectile.discard();
        }
    }

    // ==================== 4. 染料：远程染羊与告示牌 ====================
    private static final class DyeBehavior implements PayloadItemBehavior {
        @Override
        public boolean matches(ItemStack stack) {
            return stack.getItem() instanceof DyeItem;
        }

        @Override
        public void onHitEntity(ThrownItemPayloadEntity projectile, ServerLevel level, EntityHitResult hit, ItemStack stack) {
            DyeColor color = ((DyeItem) stack.getItem()).getDyeColor();
            Entity target = hit.getEntity();
            Vec3 pos = hit.getLocation();

            if (target instanceof Sheep sheep && sheep.getColor() != color) {
                sheep.setColor(color);
                level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.DYE_USE, SoundSource.PLAYERS, 1.0F, 1.1F);
            } else {
                Entity owner = projectile.getOwner();
                DamageSource src = projectile.damageSources().thrown(projectile, owner != null ? owner : projectile);
                target.hurt(src, projectile.scaleAndClampDamage(2.0F));
            }
            PayloadHelper.spawnItemShatterParticles(level, stack, pos, 14);
            projectile.discard();
        }

        @Override
        public void onHitBlock(ThrownItemPayloadEntity projectile, ServerLevel level, BlockHitResult hit, ItemStack stack) {
            BlockPos hitPos = hit.getBlockPos();
            Entity owner = projectile.getOwner();
            if (PayloadHelper.canInteractWorld(projectile, level, hitPos, owner)
                    && level.getBlockEntity(hitPos) instanceof SignBlockEntity sign) {
                DyeColor color = ((DyeItem) stack.getItem()).getDyeColor();
                boolean changed = sign.updateText(text -> text.setColor(color), true)
                        | sign.updateText(text -> text.setColor(color), false);
                if (changed) {
                    level.playSound(null, hitPos, SoundEvents.DYE_USE, SoundSource.BLOCKS, 1.0F, 1.0F);
                }
            }
            PayloadHelper.spawnItemShatterParticles(level, stack, hit.getLocation(), 12);
            projectile.discard();
        }
    }

    // ==================== 5. 荧光墨囊 / 普通墨囊：标点发光 / 喷墨致盲 ====================
    private static final class InkSacBehavior implements PayloadItemBehavior {
        @Override
        public boolean matches(ItemStack stack) {
            return stack.is(Items.GLOW_INK_SAC) || stack.is(Items.INK_SAC);
        }

        @Override
        public void onHitEntity(ThrownItemPayloadEntity projectile, ServerLevel level, EntityHitResult hit, ItemStack stack) {
            Vec3 pos = hit.getLocation();
            Entity target = hit.getEntity();
            Entity owner = projectile.getOwner();
            DamageSource src = projectile.damageSources().thrown(projectile, owner != null ? owner : projectile);
            target.hurt(src, projectile.scaleAndClampDamage(2.0F));

            if (stack.is(Items.GLOW_INK_SAC)) {
                if (target instanceof LivingEntity living) {
                    living.addEffect(new MobEffectInstance(MobEffects.GLOWING, 300, 0));
                }
                level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.GLOW_INK_SAC_USE, SoundSource.PLAYERS, 1.0F, 1.15F);
                level.sendParticles(ParticleTypes.GLOW, pos.x, pos.y + 0.5D, pos.z, 20, 0.4D, 0.5D, 0.4D, 0.08D);
            } else {
                if (target instanceof LivingEntity living) {
                    living.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 80, 0));
                }
                level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.INK_SAC_USE, SoundSource.PLAYERS, 1.0F, 0.95F);
                level.sendParticles(ParticleTypes.SQUID_INK, pos.x, pos.y + 0.5D, pos.z, 20, 0.4D, 0.4D, 0.4D, 0.08D);
            }
            projectile.discard();
        }

        @Override
        public void onHitBlock(ThrownItemPayloadEntity projectile, ServerLevel level, BlockHitResult hit, ItemStack stack) {
            BlockPos hitPos = hit.getBlockPos();
            Entity owner = projectile.getOwner();
            if (PayloadHelper.canInteractWorld(projectile, level, hitPos, owner)
                    && level.getBlockEntity(hitPos) instanceof SignBlockEntity sign) {
                boolean glowing = stack.is(Items.GLOW_INK_SAC);
                sign.updateText(text -> text.setHasGlowingText(glowing), true);
                sign.updateText(text -> text.setHasGlowingText(glowing), false);
                level.playSound(null, hitPos,
                        glowing ? SoundEvents.GLOW_INK_SAC_USE : SoundEvents.INK_SAC_USE,
                        SoundSource.BLOCKS, 1.0F, 1.0F);
            }
            level.sendParticles(stack.is(Items.GLOW_INK_SAC) ? ParticleTypes.GLOW : ParticleTypes.SQUID_INK,
                    hit.getLocation().x, hit.getLocation().y, hit.getLocation().z, 14, 0.3D, 0.3D, 0.3D, 0.06D);
            projectile.discard();
        }
    }

    // ==================== 6. 紫颂果：随机瞬移送走目标 ====================
    private static final class ChorusFruitBehavior implements PayloadItemBehavior {
        @Override
        public boolean matches(ItemStack stack) {
            return stack.is(Items.CHORUS_FRUIT);
        }

        @Override
        public void onHitEntity(ThrownItemPayloadEntity projectile, ServerLevel level, EntityHitResult hit, ItemStack stack) {
            Entity target = hit.getEntity();
            Vec3 oldPos = target.position();

            if (target instanceof LivingEntity living && !LiziEntityHelper.isBossOrProtected(living)) {
                double baseX = living.getX();
                double baseY = living.getY();
                double baseZ = living.getZ();
                int minY = level.getMinBuildHeight();
                int maxY = minY + level.getLogicalHeight() - 1;

                for (int attempt = 0; attempt < 16; attempt++) {
                    double tx = baseX + (level.random.nextDouble() - 0.5D) * 16.0D;
                    double ty = Mth.clamp(baseY + (level.random.nextInt(16) - 8), minY, maxY);
                    double tz = baseZ + (level.random.nextDouble() - 0.5D) * 16.0D;
                    if (living.isPassenger()) {
                        living.stopRiding();
                    }
                    if (living.randomTeleport(tx, ty, tz, true)) {
                        level.playSound(null, oldPos.x, oldPos.y, oldPos.z,
                                SoundEvents.CHORUS_FRUIT_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.0F);
                        level.playSound(null, living.getX(), living.getY(), living.getZ(),
                                SoundEvents.CHORUS_FRUIT_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.0F);
                        level.sendParticles(ParticleTypes.PORTAL, oldPos.x, oldPos.y + 0.8D, oldPos.z,
                                24, 0.4D, 0.6D, 0.4D, 0.2D);
                        break;
                    }
                }
            } else {
                Entity owner = projectile.getOwner();
                DamageSource src = projectile.damageSources().thrown(projectile, owner != null ? owner : projectile);
                target.hurt(src, projectile.scaleAndClampDamage(3.0F));
            }
            projectile.discard();
        }

        @Override
        public void onHitBlock(ThrownItemPayloadEntity projectile, ServerLevel level, BlockHitResult hit, ItemStack stack) {
            PayloadHelper.spawnItemShatterParticles(level, stack, hit.getLocation(), 10);
            projectile.discard();
        }
    }

    // ==================== 7. 船与竹筏：放船 / 远程把生物塞进船里 ====================
    private static final class BoatBehavior implements PayloadItemBehavior {
        @Override
        public boolean matches(ItemStack stack) {
            return stack.getItem() instanceof BoatItem;
        }

        @Override
        public boolean primaryOnlyMultishot(ItemStack stack) {
            return true;
        }

        @Override
        public void onHitEntity(ThrownItemPayloadEntity projectile, ServerLevel level, EntityHitResult hit, ItemStack stack) {
            Entity target = hit.getEntity();
            Entity owner = projectile.getOwner();
            Vec3 pos = target.position();

            if (PayloadHelper.canInteractWorld(projectile, level, target.blockPosition(), owner)) {
                Boat boat = createBoatForItem(level, stack, pos.x, pos.y + 0.05D, pos.z, projectile.getYRot(), owner);
                if (boat != null && level.noCollision(boat, boat.getBoundingBox())) {
                    level.addFreshEntity(boat);
                    if (target instanceof LivingEntity living
                            && !(target instanceof Player)
                            && !LiziEntityHelper.isBossOrProtected(living)
                            && !living.isPassenger()
                            && living.getBbWidth() < 1.5F) {
                        living.startRiding(boat, true);
                    }
                    level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.WOOD_PLACE, SoundSource.PLAYERS, 1.0F, 0.95F);
                    projectile.discard();
                    return;
                }
            }
            PayloadHelper.dropItemSafely(projectile, level, stack, hit.getLocation());
            projectile.discard();
        }

        @Override
        public void onHitBlock(ThrownItemPayloadEntity projectile, ServerLevel level, BlockHitResult hit, ItemStack stack) {
            Direction face = hit.getDirection();
            BlockPos placePos = hit.getBlockPos().relative(face);
            Vec3 spawnPos = hit.getLocation().add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.35D));
            Entity owner = projectile.getOwner();

            if (PayloadHelper.canInteractWorld(projectile, level, placePos, owner)) {
                Boat boat = createBoatForItem(level, stack, spawnPos.x, spawnPos.y, spawnPos.z, projectile.getYRot(), owner);
                if (boat != null && level.noCollision(boat, boat.getBoundingBox())) {
                    level.addFreshEntity(boat);
                    level.playSound(null, spawnPos.x, spawnPos.y, spawnPos.z, SoundEvents.WOOD_PLACE, SoundSource.BLOCKS, 1.0F, 0.95F);
                    projectile.discard();
                    return;
                }
            }
            PayloadHelper.dropItemSafely(projectile, level, stack, spawnPos);
            projectile.discard();
        }

        @Nullable
        private static Boat createBoatForItem(
                ServerLevel level,
                ItemStack stack,
                double x,
                double y,
                double z,
                float yRot,
                @Nullable Entity owner
        ) {
            Item item = stack.getItem();
            boolean hasChest = false;
            Boat.Type type = Boat.Type.OAK;

            if (item == Items.OAK_BOAT) { type = Boat.Type.OAK; }
            else if (item == Items.OAK_CHEST_BOAT) { type = Boat.Type.OAK; hasChest = true; }
            else if (item == Items.SPRUCE_BOAT) { type = Boat.Type.SPRUCE; }
            else if (item == Items.SPRUCE_CHEST_BOAT) { type = Boat.Type.SPRUCE; hasChest = true; }
            else if (item == Items.BIRCH_BOAT) { type = Boat.Type.BIRCH; }
            else if (item == Items.BIRCH_CHEST_BOAT) { type = Boat.Type.BIRCH; hasChest = true; }
            else if (item == Items.JUNGLE_BOAT) { type = Boat.Type.JUNGLE; }
            else if (item == Items.JUNGLE_CHEST_BOAT) { type = Boat.Type.JUNGLE; hasChest = true; }
            else if (item == Items.ACACIA_BOAT) { type = Boat.Type.ACACIA; }
            else if (item == Items.ACACIA_CHEST_BOAT) { type = Boat.Type.ACACIA; hasChest = true; }
            else if (item == Items.CHERRY_BOAT) { type = Boat.Type.CHERRY; }
            else if (item == Items.CHERRY_CHEST_BOAT) { type = Boat.Type.CHERRY; hasChest = true; }
            else if (item == Items.DARK_OAK_BOAT) { type = Boat.Type.DARK_OAK; }
            else if (item == Items.DARK_OAK_CHEST_BOAT) { type = Boat.Type.DARK_OAK; hasChest = true; }
            else if (item == Items.MANGROVE_BOAT) { type = Boat.Type.MANGROVE; }
            else if (item == Items.MANGROVE_CHEST_BOAT) { type = Boat.Type.MANGROVE; hasChest = true; }
            else if (item == Items.BAMBOO_RAFT) { type = Boat.Type.BAMBOO; }
            else if (item == Items.BAMBOO_CHEST_RAFT) { type = Boat.Type.BAMBOO; hasChest = true; }

            Boat boat = hasChest ? new ChestBoat(level, x, y, z) : new Boat(level, x, y, z);
            boat.setVariant(type);
            boat.setYRot(yRot);
            Player player = owner instanceof Player p ? p : null;
            EntityType.<Boat>createDefaultStackConfig(level, stack, player).accept(boat);
            return boat;
        }
    }

    // ==================== 8. 矿车与 TNT 矿车：命中铁轨上轨冲锋 ====================
    private static final class MinecartBehavior implements PayloadItemBehavior {
        @Override
        public boolean matches(ItemStack stack) {
            return stack.getItem() instanceof MinecartItem;
        }

        @Override
        public boolean primaryOnlyMultishot(ItemStack stack) {
            return true;
        }

        @Override
        public void onHitEntity(ThrownItemPayloadEntity projectile, ServerLevel level, EntityHitResult hit, ItemStack stack) {
            Vec3 pos = hit.getLocation();
            Entity owner = projectile.getOwner();
            if (stack.is(Items.TNT_MINECART)) {
                level.explode(projectile, pos.x, pos.y, pos.z, 3.5F, PayloadHelper.endgameExplosionMode());
                projectile.discard();
                return;
            }
            DamageSource src = projectile.damageSources().thrown(projectile, owner != null ? owner : projectile);
            hit.getEntity().hurt(src, projectile.scaleAndClampDamage(7.0F));
            level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.5F, 1.35F);
            PayloadHelper.dropItemSafely(projectile, level, stack, pos);
            projectile.discard();
        }

        @Override
        public void onHitBlock(ThrownItemPayloadEntity projectile, ServerLevel level, BlockHitResult hit, ItemStack stack) {
            BlockPos hitPos = hit.getBlockPos();
            BlockState state = level.getBlockState(hitPos);
            Entity owner = projectile.getOwner();
            Player player = owner instanceof Player p ? p : null;

            if (state.is(BlockTags.RAILS) && PayloadHelper.canInteractWorld(projectile, level, hitPos, owner)) {
                RailShape shape = state.getBlock() instanceof BaseRailBlock railBlock
                        ? railBlock.getRailDirection(state, level, hitPos, null)
                        : RailShape.NORTH_SOUTH;
                double yOff = shape.isAscending() ? 0.5D : 0.0D;
                AbstractMinecart.Type cartType = resolveMinecartType(stack.getItem());
                AbstractMinecart cart = AbstractMinecart.createMinecart(
                        level,
                        hitPos.getX() + 0.5D,
                        hitPos.getY() + 0.0625D + yOff,
                        hitPos.getZ() + 0.5D,
                        cartType,
                        stack,
                        player
                );
                Vec3 vel = projectile.getDeltaMovement();
                cart.setDeltaMovement(Mth.clamp(vel.x * 0.55D, -1.2D, 1.2D), 0.0D, Mth.clamp(vel.z * 0.55D, -1.2D, 1.2D));
                if (cart instanceof MinecartTNT tntCart) {
                    tntCart.primeFuse();
                }
                level.addFreshEntity(cart);
                level.playSound(null, hitPos, SoundEvents.METAL_PLACE, SoundSource.BLOCKS, 1.0F, 1.0F);
                projectile.discard();
                return;
            }

            Vec3 dropPos = hit.getLocation().add(Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(0.25D));
            PayloadHelper.dropItemSafely(projectile, level, stack, dropPos);
            projectile.discard();
        }

        private static AbstractMinecart.Type resolveMinecartType(Item item) {
            if (item == Items.CHEST_MINECART) { return AbstractMinecart.Type.CHEST; }
            if (item == Items.FURNACE_MINECART) { return AbstractMinecart.Type.FURNACE; }
            if (item == Items.TNT_MINECART) { return AbstractMinecart.Type.TNT; }
            if (item == Items.HOPPER_MINECART) { return AbstractMinecart.Type.HOPPER; }
            if (item == Items.COMMAND_BLOCK_MINECART) { return AbstractMinecart.Type.COMMAND_BLOCK; }
            return AbstractMinecart.Type.RIDEABLE;
        }
    }

    // ==================== 9. 钟：远程敲响并高亮周边敌怪（安全返还） ====================
    private static final class BellBehavior implements PayloadItemBehavior {
        @Override
        public boolean matches(ItemStack stack) {
            return stack.is(Items.BELL);
        }

        @Override
        public boolean primaryOnlyMultishot(ItemStack stack) {
            return true;
        }

        @Override
        public void onHitEntity(ThrownItemPayloadEntity projectile, ServerLevel level, EntityHitResult hit, ItemStack stack) {
            Entity owner = projectile.getOwner();
            DamageSource src = projectile.damageSources().thrown(projectile, owner != null ? owner : projectile);
            hit.getEntity().hurt(src, projectile.scaleAndClampDamage(6.5F));
            ringBellAndHighlight(projectile, level, hit.getLocation(), stack);
        }

        @Override
        public void onHitBlock(ThrownItemPayloadEntity projectile, ServerLevel level, BlockHitResult hit, ItemStack stack) {
            Vec3 pos = hit.getLocation().add(Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(0.25D));
            ringBellAndHighlight(projectile, level, pos, stack);
        }

        private static void ringBellAndHighlight(ThrownItemPayloadEntity projectile, ServerLevel level, Vec3 pos, ItemStack stack) {
            level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 2.0F, 1.0F);
            level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.BELL_RESONATE, SoundSource.BLOCKS, 1.2F, 1.0F);
            level.sendParticles(ParticleTypes.NOTE, pos.x, pos.y + 0.8D, pos.z, 12, 0.8D, 0.5D, 0.8D, 0.5D);

            AABB area = new AABB(pos, pos).inflate(16.0D);
            for (LivingEntity mob : level.getEntitiesOfClass(LivingEntity.class, area, LivingEntity::isAlive)) {
                if (mob instanceof Enemy) {
                    mob.addEffect(new MobEffectInstance(MobEffects.GLOWING, 160, 0));
                }
            }
            PayloadHelper.dropItemSafely(projectile, level, stack, pos);
            projectile.discard();
        }
    }

    // ==================== 10. 山羊角：按音色远程吹响震慑击退（安全返还） ====================
    private static final class GoatHornBehavior implements PayloadItemBehavior {
        @Override
        public boolean matches(ItemStack stack) {
            return stack.getItem() instanceof InstrumentItem;
        }

        @Override
        public boolean primaryOnlyMultishot(ItemStack stack) {
            return true;
        }

        @Override
        public void onHitEntity(ThrownItemPayloadEntity projectile, ServerLevel level, EntityHitResult hit, ItemStack stack) {
            soundHornPulse(projectile, level, hit.getLocation(), stack);
        }

        @Override
        public void onHitBlock(ThrownItemPayloadEntity projectile, ServerLevel level, BlockHitResult hit, ItemStack stack) {
            Vec3 pos = hit.getLocation().add(Vec3.atLowerCornerOf(hit.getDirection().getNormal()).scale(0.25D));
            soundHornPulse(projectile, level, pos, stack);
        }

        private static void soundHornPulse(ThrownItemPayloadEntity projectile, ServerLevel level, Vec3 pos, ItemStack stack) {
            Holder<Instrument> holder = stack.get(DataComponents.INSTRUMENT);
            if (holder != null) {
                Instrument inst = holder.value();
                level.playSound(null, pos.x, pos.y, pos.z, inst.soundEvent().value(),
                        SoundSource.RECORDS, Math.min(4.0F, inst.range() / 16.0F), 1.0F);
            } else {
                level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.GOAT_HORN_SOUND_VARIANTS.get(0).value(),
                        SoundSource.RECORDS, 2.0F, 1.0F);
            }
            level.sendParticles(ParticleTypes.NOTE, pos.x, pos.y + 0.6D, pos.z, 16, 1.0D, 0.6D, 1.0D, 0.8D);

            Entity owner = projectile.getOwner();
            AABB area = new AABB(pos, pos).inflate(6.0D);
            for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area, LivingEntity::isAlive)) {
                if (target.isSpectator() || PayloadHelper.isFriendlyTarget(owner, target)) {
                    continue;
                }
                target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 80, 0));
                Vec3 away = target.position().subtract(pos);
                if (away.lengthSqr() > 1.0E-4D) {
                    Vec3 dir = away.normalize();
                    target.push(dir.x * 0.9D, 0.3D, dir.z * 0.9D);
                    target.hurtMarked = true;
                }
            }
            PayloadHelper.dropItemSafely(projectile, level, stack, pos);
            projectile.discard();
        }
    }

    // ==================== 11. 饮用药水 / 蜂蜜瓶 / 谜之炖菜：单体远程生效 ====================
    private static final class DrinkableConsumableBehavior implements PayloadItemBehavior {
        @Override
        public boolean matches(ItemStack stack) {
            return stack.getItem() instanceof PotionItem
                    || stack.is(Items.HONEY_BOTTLE)
                    || stack.is(Items.SUSPICIOUS_STEW);
        }

        @Override
        public void onHitEntity(ThrownItemPayloadEntity projectile, ServerLevel level, EntityHitResult hit, ItemStack stack) {
            Vec3 pos = hit.getLocation();
            Entity owner = projectile.getOwner();
            if (hit.getEntity() instanceof LivingEntity living) {
                if (stack.getItem() instanceof PotionItem) {
                    PotionContents contents = stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
                    contents.forEachEffect(effect -> {
                        if (effect.getEffect().value().isInstantenous()) {
                            effect.getEffect().value().applyInstantenousEffect(
                                    projectile, owner, living, effect.getAmplifier(), 1.0D);
                        } else {
                            living.addEffect(new MobEffectInstance(effect), owner);
                        }
                    });
                    level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.SPLASH_POTION_BREAK, SoundSource.PLAYERS, 0.9F, 1.1F);
                } else if (stack.is(Items.HONEY_BOTTLE)) {
                    living.removeEffect(MobEffects.POISON);
                    if (living instanceof Player p) {
                        p.getFoodData().eat(6, 1.2F);
                    }
                    level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.7F, 1.2F);
                    level.sendParticles(ParticleTypes.FALLING_HONEY, pos.x, pos.y + 0.6D, pos.z, 18, 0.4D, 0.4D, 0.4D, 0.05D);
                } else if (stack.is(Items.SUSPICIOUS_STEW)) {
                    SuspiciousStewEffects stew = stack.getOrDefault(DataComponents.SUSPICIOUS_STEW_EFFECTS, SuspiciousStewEffects.EMPTY);
                    for (SuspiciousStewEffects.Entry entry : stew.effects()) {
                        living.addEffect(entry.createEffectInstance(), owner);
                    }
                    level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.GENERIC_SPLASH, SoundSource.PLAYERS, 0.8F, 1.05F);
                }
            }
            PayloadHelper.spawnItemShatterParticles(level, stack, pos, 12);
            projectile.discard();
        }

        @Override
        public void onHitBlock(ThrownItemPayloadEntity projectile, ServerLevel level, BlockHitResult hit, ItemStack stack) {
            Vec3 pos = hit.getLocation();
            if (stack.getItem() instanceof PotionItem || stack.is(Items.HONEY_BOTTLE)) {
                level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.75F, 1.15F);
            }
            PayloadHelper.spawnItemShatterParticles(level, stack, pos, 12);
            projectile.discard();
        }
    }

    // ==================== 12. 各类食物：远程喂动物繁殖 / 喂队友回饱食 / 毒食物挂 Debuff ====================
    private static final class FoodBehavior implements PayloadItemBehavior {
        @Override
        public boolean matches(ItemStack stack) {
            return stack.has(DataComponents.FOOD);
        }

        @Override
        public void onHitEntity(ThrownItemPayloadEntity projectile, ServerLevel level, EntityHitResult hit, ItemStack stack) {
            Entity target = hit.getEntity();
            Entity owner = projectile.getOwner();
            Player player = owner instanceof Player p ? p : null;
            Vec3 pos = hit.getLocation();
            FoodProperties food = stack.get(DataComponents.FOOD);

            // 1) 动物爱吃的食物 -> 远程投喂回血 / 进入繁殖求爱状态
            if (target instanceof Animal animal && animal.isFood(stack)) {
                animal.heal(2.0F);
                if (animal.isBaby()) {
                    animal.ageUp(200, true);
                } else if (animal.getAge() == 0 && animal.canFallInLove()) {
                    animal.setInLove(player);
                }
                level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.GENERIC_EAT, SoundSource.PLAYERS, 0.9F, 1.1F);
                level.sendParticles(ParticleTypes.HEART, pos.x, pos.y + animal.getBbHeight(), pos.z,
                        6, 0.35D, 0.25D, 0.35D, 0.04D);
                projectile.discard();
                return;
            }

            // 2) 命中队友玩家 -> 远程投喂恢复饱食度（不含负面剧毒类）
            if (food != null && target instanceof Player targetPlayer && PayloadHelper.isFriendlyTarget(owner, targetPlayer)) {
                boolean hasHarmful = food.effects().stream()
                        .anyMatch(e -> !e.effect().getEffect().value().isBeneficial());
                if (!hasHarmful && targetPlayer.canEat(food.canAlwaysEat())) {
                    targetPlayer.getFoodData().eat(food);
                    for (FoodProperties.PossibleEffect eff : food.effects()) {
                        if (level.random.nextFloat() < eff.probability()) {
                            targetPlayer.addEffect(eff.effect());
                        }
                    }
                    level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.GENERIC_EAT, SoundSource.PLAYERS, 0.9F, 1.0F);
                    level.sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.x, pos.y + 1.0D, pos.z,
                            8, 0.35D, 0.35D, 0.35D, 0.05D);
                    projectile.discard();
                    return;
                }
            }

            // 3) 命中敌对目标：轻度砸击，若食物带负面效果（河豚/毒马铃薯/蜘蛛眼/腐肉）则顺手施加给目标
            DamageSource src = projectile.damageSources().thrown(projectile, owner != null ? owner : projectile);
            target.hurt(src, projectile.scaleAndClampDamage(2.5F));
            if (food != null && target instanceof LivingEntity living) {
                for (FoodProperties.PossibleEffect eff : food.effects()) {
                    MobEffectInstance inst = eff.effect();
                    if (!inst.getEffect().value().isBeneficial() && level.random.nextFloat() < eff.probability()) {
                        living.addEffect(inst);
                    }
                }
            }
            PayloadHelper.spawnItemShatterParticles(level, stack, pos, 10);
            projectile.discard();
        }

        @Override
        public void onHitBlock(ThrownItemPayloadEntity projectile, ServerLevel level, BlockHitResult hit, ItemStack stack) {
            PayloadHelper.spawnItemShatterParticles(level, stack, hit.getLocation(), 10);
            projectile.discard();
        }
    }
}
