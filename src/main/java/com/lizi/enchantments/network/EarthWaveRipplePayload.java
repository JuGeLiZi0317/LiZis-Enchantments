package com.lizi.enchantments.network;

import com.lizi.enchantments.LiziEnchantments;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 「翻江倒海 (earth_wave)」直线地面波浪排块涟漪包（Server -> Client）。
 * 复用 SeismicRippleRenderer，仅在客户端对指定一排地表方块触发即时拱起与落下的视觉波浪。
 */
public record EarthWaveRipplePayload(
        List<BlockPos> blocks,
        float dirX,
        float dirZ,
        float peakHeight
) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<EarthWaveRipplePayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LiziEnchantments.MOD_ID, "earth_wave_ripple"));

    public static final StreamCodec<ByteBuf, EarthWaveRipplePayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC.apply(ByteBufCodecs.collection(ArrayList::new)),
            EarthWaveRipplePayload::blocks,
            ByteBufCodecs.FLOAT,
            EarthWaveRipplePayload::dirX,
            ByteBufCodecs.FLOAT,
            EarthWaveRipplePayload::dirZ,
            ByteBufCodecs.FLOAT,
            EarthWaveRipplePayload::peakHeight,
            EarthWaveRipplePayload::new
    );

    @Nullable
    private static volatile Consumer<EarthWaveRipplePayload> clientHandler;

    public static void setClientHandler(Consumer<EarthWaveRipplePayload> handler) {
        clientHandler = handler;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleOnClient(EarthWaveRipplePayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            Consumer<EarthWaveRipplePayload> handler = clientHandler;
            if (handler != null) {
                handler.accept(payload);
            }
        });
    }
}
