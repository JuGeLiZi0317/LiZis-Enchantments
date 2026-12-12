package com.lizi.enchantments.network;

import com.lizi.enchantments.LiziEnchantments;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Mekanism 核素球（钚球 / 钋球 / 反物质球）专属 3D 视觉特效广播包（Server -> Client）。
 * 通过客户端回调解耦渲染类，确保专用服务端不触碰任何客户端字节码。
 */
public record MekanismPelletVfxPayload(
        int effectType,
        double x,
        double y,
        double z,
        float radius,
        int durationTicks,
        List<Vec3> chainTargets
) implements CustomPacketPayload {
    public static final int TYPE_PLUTONIUM_FLASH = 0;
    public static final int TYPE_POLONIUM_DECAY_ZONE = 1;
    public static final int TYPE_ANTIMATTER_ANNIHILATION = 2;

    public static final CustomPacketPayload.Type<MekanismPelletVfxPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(LiziEnchantments.MOD_ID, "mekanism_pellet_vfx"));

    public static final StreamCodec<FriendlyByteBuf, MekanismPelletVfxPayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public MekanismPelletVfxPayload decode(FriendlyByteBuf buf) {
            int effectType = buf.readVarInt();
            double x = buf.readDouble();
            double y = buf.readDouble();
            double z = buf.readDouble();
            float radius = buf.readFloat();
            int duration = buf.readVarInt();
            int count = Math.min(16, Math.max(0, buf.readVarInt()));
            List<Vec3> targets = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                targets.add(new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()));
            }
            return new MekanismPelletVfxPayload(effectType, x, y, z, radius, duration, targets);
        }

        @Override
        public void encode(FriendlyByteBuf buf, MekanismPelletVfxPayload payload) {
            buf.writeVarInt(payload.effectType);
            buf.writeDouble(payload.x);
            buf.writeDouble(payload.y);
            buf.writeDouble(payload.z);
            buf.writeFloat(payload.radius);
            buf.writeVarInt(payload.durationTicks);
            List<Vec3> targets = payload.chainTargets;
            int count = Math.min(16, targets.size());
            buf.writeVarInt(count);
            for (int i = 0; i < count; i++) {
                Vec3 t = targets.get(i);
                buf.writeDouble(t.x);
                buf.writeDouble(t.y);
                buf.writeDouble(t.z);
            }
        }
    };

    @Nullable
    private static volatile Consumer<MekanismPelletVfxPayload> clientHandler;

    public static void setClientHandler(Consumer<MekanismPelletVfxPayload> handler) {
        clientHandler = handler;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleOnClient(MekanismPelletVfxPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            Consumer<MekanismPelletVfxPayload> handler = clientHandler;
            if (handler != null) {
                handler.accept(payload);
            }
        });
    }
}
