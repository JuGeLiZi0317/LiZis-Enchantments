package com.lizi.enchantments.network;

import com.lizi.enchantments.LiziEnchantments;
import io.netty.buffer.ByteBuf;
import java.util.function.BiConsumer;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 「天降震荡 (seismic_slam)」地面方块涟漪动效数据包（Server -> Client）。
 * 仅在客户端触发纯视觉方块震起渲染，绝不修改任何真实世界方块。
 * 通过客户端启动时注册的回调解耦客户端渲染类，保证专用服务端不触碰任何客户端字节码。
 */
public record SeismicRipplePayload(BlockPos center, float radius) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<SeismicRipplePayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LiziEnchantments.MOD_ID, "seismic_ripple"));

    public static final StreamCodec<ByteBuf, SeismicRipplePayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC,
            SeismicRipplePayload::center,
            ByteBufCodecs.FLOAT,
            SeismicRipplePayload::radius,
            SeismicRipplePayload::new
    );

    @Nullable
    private static volatile BiConsumer<BlockPos, Float> clientHandler;

    public static void setClientHandler(BiConsumer<BlockPos, Float> handler) {
        clientHandler = handler;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleOnClient(SeismicRipplePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            BiConsumer<BlockPos, Float> handler = clientHandler;
            if (handler != null) {
                handler.accept(payload.center(), payload.radius());
            }
        });
    }
}
