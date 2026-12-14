package com.lizi.enchantments.api.client;

import com.lizi.enchantments.client.gui.grimoire.GrimoireRenderPipeline;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * 栗子的附魔轻量 2D 自定义 GUI 渲染工具 API（<strong>仅限客户端调用</strong>）。
 * <p>
 * <strong>双端隔离警告</strong>：本类引用 {@code net.minecraft.client.*}，严禁在通用/服务端代码中直接加载或调用。
 * 附属模组可在客户端自定义界面中调用本类绘制与本体一致的
 * 深空星辉切角面板、流光渐变、加法混合圆环/轨迹/星芒以及平滑缓动曲线。
 */
@OnlyIn(Dist.CLIENT)
public final class LiziGuiRenderApi {
    private LiziGuiRenderApi() {
    }

    /**
     * 绘制带斜角与描边的星辉渐变面板（与本体魔导书完全一致的视觉风格）。
     *
     * @param graphics      当前帧 {@link GuiGraphics}
     * @param x             左上角 X 坐标
     * @param y             左上角 Y 坐标
     * @param width         宽度
     * @param height        高度
     * @param bevel         四角切角像素长度
     * @param topColor      顶部 ARGB 颜色
     * @param bottomColor   底部 ARGB 颜色
     * @param borderColor   描边 ARGB 颜色（Alpha 为 0 时不绘制描边）
     * @param cornerAccents 是否在四角点缀星辉微光节点
     */
    public static void drawArcanePanel(
            GuiGraphics graphics,
            float x,
            float y,
            float width,
            float height,
            float bevel,
            int topColor,
            int bottomColor,
            int borderColor,
            boolean cornerAccents
    ) {
        GrimoireRenderPipeline.drawArcanePanel(
                graphics, x, y, width, height, bevel, topColor, bottomColor, borderColor, cornerAccents
        );
    }

    /**
     * 绘制横向双色渐变矩形（支持普通混合或加法发光混合）。
     *
     * @param graphics   当前帧 {@link GuiGraphics}
     * @param x          左上角 X
     * @param y          左上角 Y
     * @param width      宽度
     * @param height     高度
     * @param leftColor  左侧 ARGB 颜色
     * @param rightColor 右侧 ARGB 颜色
     * @param additive   是否启用加法发光混合（{@code SRC_ALPHA, ONE}）
     */
    public static void drawHorizontalGradient(
            GuiGraphics graphics,
            float x,
            float y,
            float width,
            float height,
            int leftColor,
            int rightColor,
            boolean additive
    ) {
        GrimoireRenderPipeline.drawHorizontalGradient(graphics, x, y, width, height, leftColor, rightColor, additive);
    }

    /**
     * 绘制径向衰减光晕圆点（适合星尘粒子、能量核心与目标指示点）。
     *
     * @param graphics 当前帧 {@link GuiGraphics}
     * @param cx       圆心 X
     * @param cy       圆心 Y
     * @param radius   外沿衰减半径
     * @param argb     中心 ARGB 颜色
     * @param additive 是否启用加法发光混合
     */
    public static void drawGlowDisc(
            GuiGraphics graphics,
            float cx,
            float cy,
            float radius,
            int argb,
            boolean additive
    ) {
        GrimoireRenderPipeline.drawGlowDisc(graphics, cx, cy, radius, argb, additive);
    }

    /**
     * 绘制发光圆环或弧线（适合魔法阵、冲击波涟漪与冷却弧条）。
     *
     * @param graphics  当前帧 {@link GuiGraphics}
     * @param cx        圆心 X
     * @param cy        圆心 Y
     * @param radius    半径
     * @param thickness 环带宽度
     * @param startRad  起始弧度
     * @param sweepRad  扫过弧度（整圆为 {@code 2 * PI}）
     * @param segments  分段数（建议 12~32）
     * @param argb      ARGB 颜色
     * @param additive  是否启用加法发光混合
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
        GrimoireRenderPipeline.drawGlowArc(
                graphics, cx, cy, radius, thickness, startRad, sweepRad, segments, argb, additive
        );
    }

    /**
     * 绘制带宽度和起止颜色渐变的发光线段（适合剑气拖尾、弹道轨迹、光束与流光边）。
     *
     * @param graphics  当前帧 {@link GuiGraphics}
     * @param x1        起点 X
     * @param y1        起点 Y
     * @param x2        终点 X
     * @param y2        终点 Y
     * @param thickness 线段宽度
     * @param startArgb 起点 ARGB 颜色
     * @param endArgb   终点 ARGB 颜色
     * @param additive  是否启用加法发光混合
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
        GrimoireRenderPipeline.drawGlowLine(graphics, x1, y1, x2, y2, thickness, startArgb, endArgb, additive);
    }

    /**
     * 绘制锐利四角星辉闪光。
     *
     * @param graphics    当前帧 {@link GuiGraphics}
     * @param cx          中心 X
     * @param cy          中心 Y
     * @param radius      星芒半径
     * @param rotationRad 旋转弧度
     * @param coreArgb    核心 ARGB 颜色
     */
    public static void drawStarburst(
            GuiGraphics graphics,
            float cx,
            float cy,
            float radius,
            float rotationRad,
            int coreArgb
    ) {
        GrimoireRenderPipeline.drawStarburst(graphics, cx, cy, radius, rotationRad, coreArgb);
    }

    /**
     * 绘制轻盈发光扇形光锥（适合视野锥、扇形攻击范围示意）。
     *
     * @param graphics     当前帧 {@link GuiGraphics}
     * @param ox           顶点 X
     * @param oy           顶点 Y
     * @param length       光锥长度
     * @param centerRad    中心朝向弧度
     * @param halfAngleRad 半张角弧度
     * @param originArgb   顶点处 ARGB 颜色
     * @param edgeArgb     外沿 ARGB 颜色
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
        GrimoireRenderPipeline.drawGlowCone(graphics, ox, oy, length, centerRad, halfAngleRad, originArgb, edgeArgb);
    }

    /**
     * 在两个 ARGB 颜色间执行线性插值。
     *
     * @param startArgb 起始 ARGB
     * @param endArgb   结束 ARGB
     * @param t         插值系数（自动钳制在 {@code [0, 1]}）
     * @return 插值后的 ARGB 颜色
     */
    public static int lerpArgb(int startArgb, int endArgb, float t) {
        return GrimoireRenderPipeline.lerpArgb(startArgb, endArgb, t);
    }

    /**
     * 为不带透明通道的 RGB 颜色附加指定 Alpha 透明度。
     *
     * @param rgb   24 位 RGB 颜色（如 {@code 0x70F3FF}）
     * @param alpha 透明度（{@code [0.0, 1.0]}）
     * @return 组合后的 ARGB 颜色
     */
    public static int withAlpha(int rgb, float alpha) {
        return GrimoireRenderPipeline.withAlpha(rgb, alpha);
    }

    /**
     * 经典弹簧回弹缓动函数（Ease-Out-Back，适合窗口与弹窗缩放展开动效）。
     *
     * @param t 归一化进度（自动钳制在 {@code [0, 1]}）
     * @return 缓动输出值（末段略微过冲至 {@code > 1.0} 后平滑收敛至 {@code 1.0}）
     */
    public static float easeOutBack(float t) {
        float clamped = Mth.clamp(t, 0.0F, 1.0F);
        if (clamped >= 1.0F) {
            return 1.0F;
        }
        float c1 = 1.70158F;
        float c3 = c1 + 1.0F;
        float u = clamped - 1.0F;
        return 1.0F + c3 * u * u * u + c1 * u * u;
    }

    /**
     * 三次方减速缓动函数（Ease-Out-Cubic，适合滑入、淡入与进度条收敛）。
     *
     * @param t 归一化进度（自动钳制在 {@code [0, 1]}）
     * @return 缓动输出值（{@code [0, 1]}）
     */
    public static float easeOutCubic(float t) {
        float clamped = Mth.clamp(t, 0.0F, 1.0F);
        float inv = 1.0F - clamped;
        return 1.0F - inv * inv * inv;
    }
}
