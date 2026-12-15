package com.lizi.enchantments.block;

import com.lizi.enchantments.block.entity.ArcaneInscriptionBlockEntity;
import com.lizi.enchantments.menu.CreativeInscriptionMenu;
import com.lizi.enchantments.menu.SurvivalInscriptionMenu;
import com.mojang.serialization.MapCodec;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 秘传铭刻台方块（lizi_enchantments:arcane_inscription_table）。
 * <p>
 * 矮祭坛造型（高度 12/16 格）；右键时由服务端根据玩家游戏模式路由至对应独立 {@code MenuType}：
 * <ul>
 *     <li>创造模式 -> {@link CreativeInscriptionMenu}（全能附魔与开发者极限测试界面）；</li>
 *     <li>生存/冒险模式 -> {@link SurvivalInscriptionMenu}（4 槽生存铭刻骨架）。</li>
 * </ul>
 */
public class ArcaneInscriptionTableBlock extends BaseEntityBlock {
    public static final MapCodec<ArcaneInscriptionTableBlock> CODEC = simpleCodec(ArcaneInscriptionTableBlock::new);
    private static final VoxelShape SHAPE = Block.box(0.0D, 0.0D, 0.0D, 16.0D, 12.0D, 16.0D);

    public ArcaneInscriptionTableBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected boolean useShapeForLightOcclusion(BlockState state) {
        return true;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ArcaneInscriptionBlockEntity(pos, state);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof ArcaneInscriptionBlockEntity inscriptionBe) {
                inscriptionBe.dropContents(level, pos);
                level.updateNeighbourForOutputSignal(pos, this);
            }
            super.onRemove(state, level, pos, newState, movedByPiston);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            BlockHitResult hitResult
    ) {
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (player instanceof ServerPlayer serverPlayer
                && level.getBlockEntity(pos) instanceof ArcaneInscriptionBlockEntity blockEntity) {
            // 创造模式默认打开创造界面，非创造模式仅允许进入生存界面
            openModeMenu(serverPlayer, blockEntity, !serverPlayer.isCreative());
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }

    /**
     * 服务端统一打开指定模式的铭刻台容器菜单。
     *
     * @param player       目标服务端玩家
     * @param blockEntity  目标铭刻台方块实体
     * @param survivalMode {@code true} 打开生存视图；{@code false} 打开创造视图（若玩家非创造则强制回退为生存视图）
     */
    public static void openModeMenu(
            ServerPlayer player,
            ArcaneInscriptionBlockEntity blockEntity,
            boolean survivalMode
    ) {
        boolean openSurvival = survivalMode || !player.isCreative();
        BlockPos pos = blockEntity.getBlockPos();
        MenuProvider provider = openSurvival
                ? new SimpleMenuProvider(
                (containerId, inv, p) -> new SurvivalInscriptionMenu(containerId, inv, blockEntity),
                Component.translatable("container.lizi_enchantments.survival_inscription")
        )
                : new SimpleMenuProvider(
                (containerId, inv, p) -> new CreativeInscriptionMenu(containerId, inv, blockEntity),
                Component.translatable("container.lizi_enchantments.creative_inscription")
        );
        player.openMenu(provider, pos);
    }
}
