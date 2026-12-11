package com.lizi.enchantments.block;

import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.event.LavaWalkerHandler;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.HitResult;

/**
 * 裂纹岩浆块（lizi_enchantments:cracked_magma）。
 * 仿照原版 FrostedIceBlock 实现，含 AGE_3（0~3）四阶段碎裂状态：
 * - 通过 scheduleTick 按配置时间窗口推进碎裂阶段，达到上限或周围无支撑时还原为岩浆源方块。
 * - 无战利品掉落（精准采集也不掉落）且不加入创造栏，防止刷岩浆块。
 * - 穿戴带「熔岩行者」靴子的实体踩踏时免疫烫伤。
 */
public class CrackedMagmaBlock extends Block {
    public static final MapCodec<CrackedMagmaBlock> CODEC = simpleCodec(CrackedMagmaBlock::new);
    public static final int MAX_AGE = 3;
    public static final IntegerProperty AGE = BlockStateProperties.AGE_3;
    private static final int NEIGHBORS_TO_AGE = 4;
    private static final int NEIGHBORS_TO_MELT = 2;

    public CrackedMagmaBlock(BlockBehaviour.Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(AGE, 0));
    }

    @Override
    public MapCodec<CrackedMagmaBlock> codec() {
        return CODEC;
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        if (!level.isClientSide() && !oldState.is(this)) {
            level.scheduleTick(pos, this, nextMeltDelay(level.getRandom()));
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if ((random.nextInt(3) == 0 || fewerNeighborsThan(level, pos, NEIGHBORS_TO_AGE))
                && slightlyMelt(state, level, pos)) {
            BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
            for (Direction direction : Direction.values()) {
                cursor.setWithOffset(pos, direction);
                BlockState neighborState = level.getBlockState(cursor);
                if (neighborState.is(this) && !slightlyMelt(neighborState, level, cursor)) {
                    level.scheduleTick(cursor.immutable(), this, nextMeltDelay(random));
                }
            }
        } else {
            level.scheduleTick(pos, this, nextMeltDelay(random));
        }
    }

    private boolean slightlyMelt(BlockState state, Level level, BlockPos pos) {
        if (!state.hasProperty(AGE)) {
            meltToLava(level, pos);
            return true;
        }
        int age = state.getValue(AGE);
        if (age < MAX_AGE) {
            level.setBlock(pos, state.setValue(AGE, age + 1), Block.UPDATE_CLIENTS);
            return false;
        }
        meltToLava(level, pos);
        return true;
    }

    private void meltToLava(Level level, BlockPos pos) {
        level.setBlockAndUpdate(pos, Blocks.LAVA.defaultBlockState());
        level.neighborChanged(pos, Blocks.LAVA, pos);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock, BlockPos fromPos, boolean isMoving) {
        if (!level.isClientSide()
                && !level.getBlockState(fromPos).is(this)
                && fewerNeighborsThan(level, pos, NEIGHBORS_TO_MELT)) {
            meltToLava(level, pos);
        }
        super.neighborChanged(state, level, pos, neighborBlock, fromPos, isMoving);
    }

    private boolean fewerNeighborsThan(BlockGetter level, BlockPos pos, int requiredNeighbors) {
        int count = 0;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (Direction direction : Direction.values()) {
            cursor.setWithOffset(pos, direction);
            if (level.getBlockState(cursor).is(this)) {
                if (++count >= requiredNeighbors) {
                    return false;
                }
            }
        }
        return true;
    }

    private static int nextMeltDelay(RandomSource random) {
        int min = LiziEnchantmentsConfig.LAVA_WALKER_MELT_DELAY_MIN_TICKS.get();
        int max = Math.max(min, LiziEnchantmentsConfig.LAVA_WALKER_MELT_DELAY_MAX_TICKS.get());
        return Mth.nextInt(random, min, max);
    }

    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        if (entity instanceof LivingEntity living) {
            if (LavaWalkerHandler.hasActiveLavaWalkerBoots(living)) {
                return;
            }
            if (!entity.isSteppingCarefully()) {
                entity.hurt(level.damageSources().hotFloor(), 1.0F);
            }
        }
        super.stepOn(level, pos, state, entity);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(AGE);
    }

    @Override
    public ItemStack getCloneItemStack(BlockState state, HitResult target, LevelReader level, BlockPos pos, Player player) {
        return ItemStack.EMPTY;
    }
}
