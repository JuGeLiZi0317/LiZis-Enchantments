package com.lizi.enchantments.network;

import com.lizi.enchantments.LiziEnchantments;
import io.netty.buffer.ByteBuf;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 「弹簧靴 (slime_bounce)」匠魂 2 同款客户端动量弹跳包（Server -> Client）。
 * 服务端完成坠落校验与免摔伤后发送至对应玩家客户端，由客户端基于真实未清零的水平速度执行弹跳与空中动量保持。
 */
public record SlimeBouncePayload(
        double bounceY,
        double horizontalBoost,
        double directionalKick,
        double maxHorizontalSpeed,
        boolean preserveAirMomentum
) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<SlimeBouncePayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LiziEnchantments.MOD_ID, "slime_bounce"));

    public static final StreamCodec<ByteBuf, SlimeBouncePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.DOUBLE,
            SlimeBouncePayload::bounceY,
            ByteBufCodecs.DOUBLE,
            SlimeBouncePayload::horizontalBoost,
            ByteBufCodecs.DOUBLE,
            SlimeBouncePayload::directionalKick,
            ByteBufCodecs.DOUBLE,
            SlimeBouncePayload::maxHorizontalSpeed,
            ByteBufCodecs.BOOL,
            SlimeBouncePayload::preserveAirMomentum,
            SlimeBouncePayload::new
    );

    @Nullable
    private static volatile Consumer<SlimeBouncePayload> clientHandler;

    public static void setClientHandler(Consumer<SlimeBouncePayload> handler) {
        clientHandler = handler;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleOnClient(SlimeBouncePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            Consumer<SlimeBouncePayload> handler = clientHandler;
            if (handler != null) {
                handler.accept(payload);
            }
        });
    }
}
