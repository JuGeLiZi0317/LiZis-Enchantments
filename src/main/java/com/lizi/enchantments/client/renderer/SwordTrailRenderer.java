package com.lizi.enchantments.client.renderer;

import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Matrix4f;

/**
 * 剑仙诀飞剑拖影渲染器。
 * 使用 RenderType.lightning() 绘制双交叉渐变发光丝带，拖尾颜色取自剑身纹理主题色，
 * 拖尾长度与亮度均由 LiziEnchantmentsConfig 实时控制。
 */
@OnlyIn(Dist.CLIENT)
public final class SwordTrailRenderer {
    private SwordTrailRenderer() {
    }

    public static void renderTrail(
            Deque<Vec3> trailHistory,
            Vec3 entityLerpedPos,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int themeRgb,
            float baseHalfWidth,
            int maxLength,
            float brightness
    ) {
        if (maxLength <= 1 || brightness <= 0.001F || trailHistory.size() < 2) {
            return;
        }

        List<Vec3> points = new ArrayList<>(Math.min(maxLength, trailHistory.size()) + 1);
        points.add(entityLerpedPos.add(0.0D, 0.25D, 0.0D));
        for (Vec3 p : trailHistory) {
            if (points.size() >= maxLength) {
                break;
            }
            points.add(p);
        }
        if (points.size() < 2) {
            return;
        }

        float baseR = ((themeRgb >> 16) & 0xFF) / 255.0F;
        float baseG = ((themeRgb >> 8) & 0xFF) / 255.0F;
        float baseB = (themeRgb & 0xFF) / 255.0F;

        // 亮度 <= 1.0 时按比例缩放颜色；> 1.0 时向炽白高亮过渡并提升透明度
        float colorScale = Math.min(1.0F, brightness);
        float whiteMix = Math.max(0.0F, brightness - 1.0F) * 0.55F;
        float r = Mth.clamp(Mth.lerp(whiteMix, baseR * colorScale, 1.0F), 0.0F, 1.0F);
        float g = Mth.clamp(Mth.lerp(whiteMix, baseG * colorScale, 1.0F), 0.0F, 1.0F);
        float b = Mth.clamp(Mth.lerp(whiteMix, baseB * colorScale, 1.0F), 0.0F, 1.0F);
        float maxAlpha = Mth.clamp(0.55F * brightness, 0.0F, 0.95F);

        VertexConsumer vc = buffer.getBuffer(RenderType.lightning());
        Matrix4f pose = poseStack.last().pose();

        int count = points.size();
        for (int i = 0; i < count - 1; i++) {
            Vec3 p0 = points.get(i).subtract(entityLerpedPos);
            Vec3 p1 = points.get(i + 1).subtract(entityLerpedPos);
            Vec3 seg = p1.subtract(p0);
            if (seg.lengthSqr() < 1.0E-6D) {
                continue;
            }

            float t0 = 1.0F - (float) i / (float) (count - 1);
            float t1 = 1.0F - (float) (i + 1) / (float) (count - 1);

            float w0 = baseHalfWidth * t0;
            float w1 = baseHalfWidth * t1;
            float a0 = maxAlpha * t0 * t0;
            float a1 = maxAlpha * t1 * t1;

            // 构建与轨迹切线垂直的两个正交基向量，绘制十字交叉发光丝带以适配任意视角
            Vec3 dir = seg.normalize();
            Vec3 upRef = Math.abs(dir.y) > 0.92D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
            Vec3 sideA = dir.cross(upRef).normalize();
            Vec3 sideB = dir.cross(sideA).normalize();

            emitDoubleSidedQuad(vc, pose, p0, p1, sideA, w0, w1, r, g, b, a0, a1);
            emitDoubleSidedQuad(vc, pose, p0, p1, sideB, w0, w1, r, g, b, a0, a1);
        }
    }

    private static void emitDoubleSidedQuad(
            VertexConsumer vc,
            Matrix4f pose,
            Vec3 p0,
            Vec3 p1,
            Vec3 side,
            float w0,
            float w1,
            float r,
            float g,
            float b,
            float a0,
            float a1
    ) {
        float x0a = (float) (p0.x + side.x * w0);
        float y0a = (float) (p0.y + side.y * w0);
        float z0a = (float) (p0.z + side.z * w0);

        float x0b = (float) (p0.x - side.x * w0);
        float y0b = (float) (p0.y - side.y * w0);
        float z0b = (float) (p0.z - side.z * w0);

        float x1a = (float) (p1.x + side.x * w1);
        float y1a = (float) (p1.y + side.y * w1);
        float z1a = (float) (p1.z + side.z * w1);

        float x1b = (float) (p1.x - side.x * w1);
        float y1b = (float) (p1.y - side.y * w1);
        float z1b = (float) (p1.z - side.z * w1);

        // 正面
        vc.addVertex(pose, x0a, y0a, z0a).setColor(r, g, b, a0);
        vc.addVertex(pose, x0b, y0b, z0b).setColor(r, g, b, a0);
        vc.addVertex(pose, x1b, y1b, z1b).setColor(r, g, b, a1);
        vc.addVertex(pose, x1a, y1a, z1a).setColor(r, g, b, a1);

        // 背面（保证任意角度观察都不消隐）
        vc.addVertex(pose, x0b, y0b, z0b).setColor(r, g, b, a0);
        vc.addVertex(pose, x0a, y0a, z0a).setColor(r, g, b, a0);
        vc.addVertex(pose, x1a, y1a, z1a).setColor(r, g, b, a1);
        vc.addVertex(pose, x1b, y1b, z1b).setColor(r, g, b, a1);
    }
}
