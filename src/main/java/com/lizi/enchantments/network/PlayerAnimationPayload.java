package com.lizi.enchantments.network;

import com.lizi.enchantments.LiziEnchantments;
import io.netty.buffer.ByteBuf;
import java.util.Optional;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 玩家骨骼动画同步数据包（Server -> Client）。
 * <p>
 * 用于向玩家自身及周围追踪客户端下发 Bedrock 1.8.0 骨骼动画的播放或停止指令。
 * 通过客户端启动时注入的静态回调解耦渲染与动画管理器，确保独立服务端绝不加载任何客户端字节码。
 *
 * @param entityId    目标玩家的实体网络 ID
 * @param stop        {@code false} 表示开始/切换播放动画；{@code true} 表示停止动画
 * @param animationId 播放时为必选动画 ID（{@code <namespace>:<animation_key>}）；停止时若存在则仅当客户端当前动画匹配该 ID 时才停止
 * @param fadeSeconds 淡入/交叉过渡或淡出时长（秒，非负）
 */
public record PlayerAnimationPayload(
        int entityId,
        boolean stop,
        Optional<ResourceLocation> animationId,
        float fadeSeconds
) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<PlayerAnimationPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LiziEnchantments.MOD_ID, "player_animation"));

    public static final StreamCodec<ByteBuf, PlayerAnimationPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT,
            PlayerAnimationPayload::entityId,
            ByteBufCodecs.BOOL,
            PlayerAnimationPayload::stop,
            ByteBufCodecs.optional(ResourceLocation.STREAM_CODEC),
            PlayerAnimationPayload::animationId,
            ByteBufCodecs.FLOAT,
            PlayerAnimationPayload::fadeSeconds,
            PlayerAnimationPayload::new
    );

    @Nullable
    private static volatile Consumer<PlayerAnimationPayload> clientHandler;

    /**
     * 由客户端入口在启动阶段注入动画处理回调。
     */
    public static void setClientHandler(@Nullable Consumer<PlayerAnimationPayload> handler) {
        clientHandler = handler;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleOnClient(PlayerAnimationPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            Consumer<PlayerAnimationPayload> handler = clientHandler;
            if (handler != null) {
                handler.accept(payload);
            }
        });
    }
}
