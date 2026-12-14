package com.lizi.enchantments.client.gui.grimoire;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Matrix4f;

/**
 * 星辉魔导书自定义 2D 矢量与微光渲染管线：
 * 基于 Blaze3D 原生顶点流与加法混合（Additive Blending）绘制切角书页、烫金细边、
 * 发光轨迹、魔法阵圆环与星芒，绝不依赖外置静态大图，并严格恢复所有 OpenGL 状态。
 */
@OnlyIn(Dist.CLIENT)
public final class GrimoireRenderPipeline {
    private GrimoireRenderPipeline() {
    }

    /**
     * 绘制带平滑斜角的深空星辉面板（填充 + 内嵌烫金细边 + 可选四角星辉亮点）。
     */
    public static void drawArcanePanel(
            GuiGraphics graphics,
            float x,
            float y,
            float w,
            float h,
            float bevel,
            int topColor,
            int bottomColor,
            int borderColor,
            boolean cornerAccents
    ) {
        if (w <= 2.0F || h <= 2.0F) {
            return;
        }
        float b = Mth.clamp(bevel, 0.0F, Math.min(w, h) * 0.25F);
        Matrix4f mat = graphics.pose().last().pose();

        begin2D(graphics, false);
        try {
            // 使用三角形扇形绘制八边形切角面板，实现垂直渐变填充
            BufferBuilder fill = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);
            float cx = x + w * 0.5F;
            float cy = y + h * 0.5F;
            int midColor = lerpArgb(topColor, bottomColor, 0.5F);
            putVertex(fill, mat, cx, cy, midColor);

            float[][] pts = {
                    {x + b, y},
                    {x + w - b, y},
                    {x + w, y + b},
                    {x + w, y + h - b},
                    {x + w - b, y + h},
                    {x + b, y + h},
                    {x, y + h - b},
                    {x, y + b},
                    {x + b, y}
            };
            for (float[] p : pts) {
                float t = Mth.clamp((p[1] - y) / h, 0.0F, 1.0F);
                putVertex(fill, mat, p[0], p[1], lerpArgb(topColor, bottomColor, t));
            }
            BufferUploader.drawWithShader(fill.buildOrThrow());

            // 绘制纤细描边
            if (((borderColor >>> 24) & 0xFF) > 0) {
                drawPolylineStrip(mat, pts, 1.0F, borderColor);
            }
        } finally {
            end2D();
        }

        if (cornerAccents && b >= 2.0F) {
            int accent = (borderColor & 0x00FFFFFF) | 0xD0000000;
            drawGlowDisc(graphics, x + b + 2.0F, y + b + 2.0F, 2.2F, accent, true);
            drawGlowDisc(graphics, x + w - b - 2.0F, y + b + 2.0F, 2.2F, accent, true);
            drawGlowDisc(graphics, x + b + 2.0F, y + h - b - 2.0F, 2.2F, accent, true);
            drawGlowDisc(graphics, x + w - b - 2.0F, y + h - b - 2.0F, 2.2F, accent, true);
        }
    }

    /**
     * 绘制横向四色/双色渐变矩形（可用于书脊立体阴影、选中流光条）。
     */
    public static void drawHorizontalGradient(
            GuiGraphics graphics,
            float x,
            float y,
            float w,
            float h,
            int leftColor,
            int rightColor,
            boolean additive
    ) {
        if (w <= 0.0F || h <= 0.0F) {
            return;
        }
        Matrix4f mat = graphics.pose().last().pose();
        begin2D(graphics, additive);
        try {
            BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            putVertex(bb, mat, x, y + h, leftColor);
            putVertex(bb, mat, x + w, y + h, rightColor);
            putVertex(bb, mat, x + w, y, rightColor);
            putVertex(bb, mat, x, y, leftColor);
            BufferUploader.drawWithShader(bb.buildOrThrow());
        } finally {
            end2D();
        }
    }

    /**
     * 绘制径向衰减光晕圆点（适合粒子、奇点核心、魔法节点）。
     */
    public static void drawGlowDisc(
            GuiGraphics graphics,
            float cx,
            float cy,
            float radius,
            int argb,
            boolean additive
    ) {
        if (radius <= 0.1F || ((argb >>> 24) & 0xFF) == 0) {
            return;
        }
        Matrix4f mat = graphics.pose().last().pose();
        int edgeColor = argb & 0x00FFFFFF;
        int segments = 16;

        begin2D(graphics, additive);
        try {
            BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);
            putVertex(bb, mat, cx, cy, argb);
            for (int i = 0; i <= segments; i++) {
                float angle = (float) (i * (Math.PI * 2.0D / segments));
                putVertex(bb, mat, cx + Mth.cos(angle) * radius, cy + Mth.sin(angle) * radius, edgeColor);
            }
            BufferUploader.drawWithShader(bb.buildOrThrow());
        } finally {
            end2D();
        }
    }

    /**
     * 绘制发光圆环 / 弧线（可用于法阵、冲击波涟漪、反物质几何光环）。
     */
    public static void drawGlowArc(
            GuiGraphics graphics,
            float cx,
            float cy,
            float radius,
            float thickness,
            float startRad,
            float sweepRad,
            int segments,
            int argb,
            boolean additive
    ) {
        if (radius <= 0.2F || thickness <= 0.1F || segments < 3 || ((argb >>> 24) & 0xFF) == 0) {
            return;
        }
        Matrix4f mat = graphics.pose().last().pose();
        float innerR = Math.max(0.0F, radius - thickness * 0.5F);
        float outerR = radius + thickness * 0.5F;

        begin2D(graphics, additive);
        try {
            BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
            for (int i = 0; i <= segments; i++) {
                float angle = startRad + sweepRad * ((float) i / segments);
                float cos = Mth.cos(angle);
                float sin = Mth.sin(angle);
                putVertex(bb, mat, cx + cos * outerR, cy + sin * outerR, argb);
                putVertex(bb, mat, cx + cos * innerR, cy + sin * innerR, argb);
            }
            BufferUploader.drawWithShader(bb.buildOrThrow());
        } finally {
            end2D();
        }
    }

    /**
     * 绘制带宽度和颜色渐变的发光线段（用于剑气、箭矢轨迹、跳弹折线、伽马射线）。
     */
    public static void drawGlowLine(
            GuiGraphics graphics,
            float x1,
            float y1,
            float x2,
            float y2,
            float thickness,
            int startArgb,
            int endArgb,
            boolean additive
    ) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float len = Mth.sqrt(dx * dx + dy * dy);
        if (len < 0.001F || thickness <= 0.05F) {
            return;
        }
        float nx = -dy / len * (thickness * 0.5F);
        float ny = dx / len * (thickness * 0.5F);
        Matrix4f mat = graphics.pose().last().pose();

        begin2D(graphics, additive);
        try {
            BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            putVertex(bb, mat, x1 - nx, y1 - ny, startArgb);
            putVertex(bb, mat, x1 + nx, y1 + ny, startArgb);
            putVertex(bb, mat, x2 + nx, y2 + ny, endArgb);
            putVertex(bb, mat, x2 - nx, y2 - ny, endArgb);
            BufferUploader.drawWithShader(bb.buildOrThrow());
        } finally {
            end2D();
        }
    }

    /**
     * 绘制锐利四角星辉徽章（可用于宝藏标徽、星尘闪光、魔法阵星点）。
     */
    public static void drawStarburst(
            GuiGraphics graphics,
            float cx,
            float cy,
            float radius,
            float rotationRad,
            int coreArgb
    ) {
        if (radius <= 0.5F) {
            return;
        }
        int tipArgb = coreArgb & 0x00FFFFFF;
        float cos = Mth.cos(rotationRad);
        float sin = Mth.sin(rotationRad);
        drawGlowLine(graphics, cx - cos * radius, cy - sin * radius, cx, cy, 1.3F, tipArgb, coreArgb, true);
        drawGlowLine(graphics, cx, cy, cx + cos * radius, cy + sin * radius, 1.3F, coreArgb, tipArgb, true);
        drawGlowLine(graphics, cx + sin * radius, cy - cos * radius, cx, cy, 1.3F, tipArgb, coreArgb, true);
        drawGlowLine(graphics, cx, cy, cx - sin * radius, cy + cos * radius, 1.3F, coreArgb, tipArgb, true);
        drawGlowDisc(graphics, cx, cy, radius * 0.42F, coreArgb, true);
    }

    /**
     * 绘制轻盈发光扇形光锥（可用于木头人凝视视野、寻踪索敌锥）。
     */
    public static void drawGlowCone(
            GuiGraphics graphics,
            float ox,
            float oy,
            float length,
            float centerRad,
            float halfAngleRad,
            int originArgb,
            int edgeArgb
    ) {
        Matrix4f mat = graphics.pose().last().pose();
        int segments = 12;
        begin2D(graphics, true);
        try {
            BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_FAN, DefaultVertexFormat.POSITION_COLOR);
            putVertex(bb, mat, ox, oy, originArgb);
            for (int i = 0; i <= segments; i++) {
                float a = centerRad - halfAngleRad + (2.0F * halfAngleRad) * ((float) i / segments);
                putVertex(bb, mat, ox + Mth.cos(a) * length, oy + Mth.sin(a) * length, edgeArgb);
            }
            BufferUploader.drawWithShader(bb.buildOrThrow());
        } finally {
            end2D();
        }
    }

    private static void drawPolylineStrip(Matrix4f mat, float[][] pts, float thickness, int argb) {
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float half = thickness * 0.5F;
        for (int i = 0; i < pts.length - 1; i++) {
            float x1 = pts[i][0];
            float y1 = pts[i][1];
            float x2 = pts[i + 1][0];
            float y2 = pts[i + 1][1];
            float dx = x2 - x1;
            float dy = y2 - y1;
            float len = Mth.sqrt(dx * dx + dy * dy);
            if (len < 0.001F) {
                continue;
            }
            float nx = -dy / len * half;
            float ny = dx / len * half;
            putVertex(bb, mat, x1 - nx, y1 - ny, argb);
            putVertex(bb, mat, x1 + nx, y1 + ny, argb);
            putVertex(bb, mat, x2 + nx, y2 + ny, argb);
            putVertex(bb, mat, x2 - nx, y2 - ny, argb);
        }
        BufferUploader.drawWithShader(bb.buildOrThrow());
    }

    private static void begin2D(GuiGraphics graphics, boolean additive) {
        // 先提交 GuiGraphics 缓冲中的前序批次，防止立即绘制与批处理文字/面板层级错位
        graphics.flush();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.enableBlend();
        if (additive) {
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        } else {
            RenderSystem.defaultBlendFunc();
        }
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
    }

    private static void end2D() {
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
    }

    private static void putVertex(BufferBuilder bb, Matrix4f mat, float x, float y, int argb) {
        float a = ((argb >>> 24) & 0xFF) / 255.0F;
        float r = ((argb >>> 16) & 0xFF) / 255.0F;
        float g = ((argb >>> 8) & 0xFF) / 255.0F;
        float b = (argb & 0xFF) / 255.0F;
        bb.addVertex(mat, x, y, 0.0F).setColor(r, g, b, a);
    }

    public static int lerpArgb(int c1, int c2, float t) {
        float k = Mth.clamp(t, 0.0F, 1.0F);
        int a = (int) Mth.lerp(k, (c1 >>> 24) & 0xFF, (c2 >>> 24) & 0xFF);
        int r = (int) Mth.lerp(k, (c1 >>> 16) & 0xFF, (c2 >>> 16) & 0xFF);
        int g = (int) Mth.lerp(k, (c1 >>> 8) & 0xFF, (c2 >>> 8) & 0xFF);
        int b = (int) Mth.lerp(k, c1 & 0xFF, c2 & 0xFF);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static int withAlpha(int rgb, float alpha) {
        int a = Mth.clamp((int) (alpha * 255.0F), 0, 255);
        return (a << 24) | (rgb & 0x00FFFFFF);
    }
}
