package com.lizi.enchantments.api;

import com.lizi.enchantments.network.EarthWaveRipplePayload;
import com.lizi.enchantments.network.SeismicRipplePayload;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 视觉特效服务端安全发包公共 API（双端/服务端安全）。
 * <p>
 * 复用本体已注册的 S2C 网络通道与客户端纯视觉方块涟漪渲染器，
 * 附属模组可在服务端一行代码触发同心圆地面震起涟漪或直线排块推进波浪，
 * 绝不修改或破坏真实世界方块，也无需引入任何客户端类。
 */
public final class LiziEffectApi {
    private static final int MAX_WAVE_BLOCKS_PER_PACKET = 128;

    private LiziEffectApi() {
    }

    /**
     * 在服务端向附近玩家广播同心圆地面方块震起涟漪特效（默认广播半径 {@code max(48, radius + 32)}）。
     *
     * @param level  服务端世界
     * @param center 震荡中心方块坐标（通常为落点脚下方块）
     * @param radius 震荡扩散半径（格，将被安全钳制在 {@code [1.0, 24.0]}）
     */
    public static void triggerSeismicRipple(ServerLevel level, BlockPos center, float radius) {
        float clampedRadius = Mth.clamp(radius, 1.0F, 24.0F);
        triggerSeismicRipple(level, center, clampedRadius, Math.max(48.0D, clampedRadius + 32.0D));
    }

    /**
     * 在服务端向指定范围内的玩家广播同心圆地面方块震起涟漪特效。
     *
     * @param level          服务端世界
     * @param center         震荡中心方块坐标
     * @param radius         震荡扩散半径（格，将被安全钳制在 {@code [1.0, 24.0]}）
     * @param broadcastRange 接收该特效数据包的玩家广播半径（格）
     */
    public static void triggerSeismicRipple(
            ServerLevel level,
            BlockPos center,
            float radius,
            double broadcastRange
    ) {
        if (level == null || center == null) {
            return;
        }
        float clampedRadius = Mth.clamp(radius, 1.0F, 24.0F);
        double range = Math.max(8.0D, broadcastRange);
        PacketDistributor.sendToPlayersNear(
                level,
                null,
                center.getX() + 0.5D,
                center.getY() + 0.5D,
                center.getZ() + 0.5D,
                range,
                new SeismicRipplePayload(center.immutable(), clampedRadius)
        );
    }

    /**
     * 在服务端向附近玩家广播指定地表方块组的瞬时波浪拱起特效（复用「翻江倒海」客户端波浪渲染器）。
     *
     * @param level      服务端世界
     * @param blocks     需要拱起的一组地表方块坐标（最多取前 128 格以保证发包轻量）
     * @param dirX       波浪推进方向 X 分量（用于计算方块倾斜角）
     * @param dirZ       波浪推进方向 Z 分量（用于计算方块倾斜角）
     * @param peakHeight 方块最高拱起高度（格，钳制在 {@code [0.1, 2.0]}）
     */
    public static void triggerWaveRowRipple(
            ServerLevel level,
            List<BlockPos> blocks,
            float dirX,
            float dirZ,
            float peakHeight
    ) {
        if (level == null || blocks == null || blocks.isEmpty()) {
            return;
        }
        BlockPos first = blocks.get(0);
        triggerWaveRowRipple(
                level,
                new Vec3(first.getX() + 0.5D, first.getY() + 0.5D, first.getZ() + 0.5D),
                blocks,
                dirX,
                dirZ,
                peakHeight,
                48.0D
        );
    }

    /**
     * 在服务端向指定范围内的玩家广播指定地表方块组的瞬时波浪拱起特效。
     *
     * @param level          服务端世界
     * @param origin         广播中心世界坐标
     * @param blocks         需要拱起的一组地表方块坐标（最多取前 128 格）
     * @param dirX           波浪推进方向 X 分量
     * @param dirZ           波浪推进方向 Z 分量
     * @param peakHeight     方块最高拱起高度（格，钳制在 {@code [0.1, 2.0]}）
     * @param broadcastRange 接收该特效数据包的玩家广播半径（格）
     */
    public static void triggerWaveRowRipple(
            ServerLevel level,
            Vec3 origin,
            List<BlockPos> blocks,
            float dirX,
            float dirZ,
            float peakHeight,
            double broadcastRange
    ) {
        if (level == null || origin == null || blocks == null || blocks.isEmpty()) {
            return;
        }
        int limit = Math.min(blocks.size(), MAX_WAVE_BLOCKS_PER_PACKET);
        List<BlockPos> snapshot = new ArrayList<>(limit);
        for (int i = 0; i < limit; i++) {
            BlockPos pos = blocks.get(i);
            if (pos != null) {
                snapshot.add(pos.immutable());
            }
        }
        if (snapshot.isEmpty()) {
            return;
        }
        float clampedPeak = Mth.clamp(peakHeight, 0.1F, 2.0F);
        double range = Math.max(8.0D, broadcastRange);
        PacketDistributor.sendToPlayersNear(
                level,
                null,
                origin.x,
                origin.y,
                origin.z,
                range,
                new EarthWaveRipplePayload(snapshot, dirX, dirZ, clampedPeak)
        );
    }
}
