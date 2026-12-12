package com.lizi.enchantments.network;

import com.lizi.enchantments.LiziEnchantments;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 反物质湮灭「实体化光擦除」与「光滑球形气化空洞炽白切面」视觉广播包（Server -> Client）。
 * 通过客户端回调解耦渲染类，保证独立服务端安全。
 */
public record AntimatterEraseVfxPayload(
        double centerX,
        double centerY,
        double centerZ,
        List<ErasedEntityBox> erasedEntities,
        List<BlockPos> craterShellBlocks
) implements CustomPacketPayload {
    public record ErasedEntityBox(double x, double y, double z, float width, float height) {
    }

    public static final CustomPacketPayload.Type<AntimatterEraseVfxPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LiziEnchantments.MOD_ID, "antimatter_erase_vfx"));

    public static final StreamCodec<FriendlyByteBuf, AntimatterEraseVfxPayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public AntimatterEraseVfxPayload decode(FriendlyByteBuf buf) {
            double cx = buf.readDouble();
            double cy = buf.readDouble();
            double cz = buf.readDouble();

            int entityCount = Math.min(32, Math.max(0, buf.readVarInt()));
            List<ErasedEntityBox> entities = new ArrayList<>(entityCount);
            for (int i = 0; i < entityCount; i++) {
                entities.add(new ErasedEntityBox(
                        buf.readDouble(),
                        buf.readDouble(),
                        buf.readDouble(),
                        buf.readFloat(),
                        buf.readFloat()
                ));
            }

            int shellCount = Math.min(256, Math.max(0, buf.readVarInt()));
            List<BlockPos> shells = new ArrayList<>(shellCount);
            for (int i = 0; i < shellCount; i++) {
                shells.add(buf.readBlockPos());
            }

            return new AntimatterEraseVfxPayload(cx, cy, cz, entities, shells);
        }

        @Override
        public void encode(FriendlyByteBuf buf, AntimatterEraseVfxPayload payload) {
            buf.writeDouble(payload.centerX);
            buf.writeDouble(payload.centerY);
            buf.writeDouble(payload.centerZ);

            int entityCount = Math.min(32, payload.erasedEntities.size());
            buf.writeVarInt(entityCount);
            for (int i = 0; i < entityCount; i++) {
                ErasedEntityBox e = payload.erasedEntities.get(i);
                buf.writeDouble(e.x);
                buf.writeDouble(e.y);
                buf.writeDouble(e.z);
                buf.writeFloat(e.width);
                buf.writeFloat(e.height);
            }

            int shellCount = Math.min(256, payload.craterShellBlocks.size());
            buf.writeVarInt(shellCount);
            for (int i = 0; i < shellCount; i++) {
                buf.writeBlockPos(payload.craterShellBlocks.get(i));
            }
        }
    };

    @Nullable
    private static volatile Consumer<AntimatterEraseVfxPayload> clientHandler;

    public static void setClientHandler(Consumer<AntimatterEraseVfxPayload> handler) {
        clientHandler = handler;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleOnClient(AntimatterEraseVfxPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            Consumer<AntimatterEraseVfxPayload> handler = clientHandler;
            if (handler != null) {
                handler.accept(payload);
            }
        });
    }
}
