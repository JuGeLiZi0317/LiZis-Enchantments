package com.lizi.enchantments.network;

import com.lizi.enchantments.LiziEnchantments;
import com.lizi.enchantments.entity.SwordArrayControllerEntity;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 剑仙诀主动召回数据包（Client -> Server）。
 * 当玩家潜行空手右键空气时发送至服务端，通知其名下处于激活状态的剑阵立刻合剑返还。
 */
public record RecallSwordArrayPayload() implements CustomPacketPayload {
    public static final RecallSwordArrayPayload INSTANCE = new RecallSwordArrayPayload();

    public static final CustomPacketPayload.Type<RecallSwordArrayPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LiziEnchantments.MOD_ID, "recall_sword_array"));

    public static final StreamCodec<ByteBuf, RecallSwordArrayPayload> STREAM_CODEC =
            StreamCodec.unit(INSTANCE);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleOnServer(RecallSwordArrayPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer serverPlayer
                    && serverPlayer.isShiftKeyDown()
                    && serverPlayer.getMainHandItem().isEmpty()) {
                SwordArrayControllerEntity.recallActiveArraysForPlayer(serverPlayer);
            }
        });
    }
}
