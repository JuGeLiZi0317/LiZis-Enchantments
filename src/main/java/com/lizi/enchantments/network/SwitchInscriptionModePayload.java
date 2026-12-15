package com.lizi.enchantments.network;

import com.lizi.enchantments.LiziEnchantments;
import com.lizi.enchantments.block.ArcaneInscriptionTableBlock;
import com.lizi.enchantments.block.entity.ArcaneInscriptionBlockEntity;
import com.lizi.enchantments.registry.ModBlocks;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 秘传铭刻台视图模式切换包（Client -> Server）。
 * <p>
 * 仅允许创造模式玩家在创造界面与生存界面之间一键切换；
 * 服务端强制校验 {@code player.isCreative()} 与方块距离合法性（<= 8.0 格）。
 */
public record SwitchInscriptionModePayload(BlockPos pos, boolean toSurvival) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<SwitchInscriptionModePayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(
                    LiziEnchantments.MOD_ID, "switch_inscription_mode"));

    public static final StreamCodec<ByteBuf, SwitchInscriptionModePayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC,
            SwitchInscriptionModePayload::pos,
            ByteBufCodecs.BOOL,
            SwitchInscriptionModePayload::toSurvival,
            SwitchInscriptionModePayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleOnServer(SwitchInscriptionModePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer serverPlayer)) {
                return;
            }
            // 强制鉴权：仅创造模式玩家允许切换视图
            if (!serverPlayer.isCreative() || !serverPlayer.getAbilities().instabuild) {
                return;
            }
            BlockPos pos = payload.pos();
            if (pos == null || serverPlayer.distanceToSqr(Vec3.atCenterOf(pos)) > 64.0D) {
                return;
            }
            ServerLevel level = serverPlayer.serverLevel();
            if (!level.isLoaded(pos) || !level.getBlockState(pos).is(ModBlocks.ARCANE_INSCRIPTION_TABLE.get())) {
                return;
            }
            if (level.getBlockEntity(pos) instanceof ArcaneInscriptionBlockEntity blockEntity) {
                ArcaneInscriptionTableBlock.openModeMenu(serverPlayer, blockEntity, payload.toSurvival());
            }
        });
    }
}
