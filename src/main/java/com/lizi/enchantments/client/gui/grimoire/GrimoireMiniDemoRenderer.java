package com.lizi.enchantments.client.gui.grimoire;

import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * 星辉魔导书的【微型实时演武场】与【动态配置数值推演器】：
 * 1. 用纯程序化微光矢量动画直观演绎代表性附魔机制（零 GIF 体积负担）；
 * 2. 直接读取 LiziEnchantmentsConfig 实时计算不同附魔等级下的真实生效数值。
 */
@OnlyIn(Dist.CLIENT)
public final class GrimoireMiniDemoRenderer {
    private GrimoireMiniDemoRenderer() {
    }

    /**
     * 在演武预览框内渲染对应附魔的实时微缩动画与轮播适用物品。
     */
    public static void renderDemoStage(
            GuiGraphics graphics,
            String sectionKey,
            int x,
            int y,
            int w,
            int h,
            float timeSec,
            int previewLevel,
            List<ItemStack> supportedIcons
    ) {
        // 深邃演武场底座
        GrimoireRenderPipeline.drawArcanePanel(
                graphics, x, y, w, h, 4.0F,
                0xEE0B1022, 0xEE131B36, 0xA05A78B8, false
        );

        graphics.enableScissor(x + 1, y + 1, x + w - 1, y + h - 1);
        try {
            // 细微星域辅助网格线
            int gridColor = 0x1A6B8FD6;
            for (int gx = x + 16; gx < x + w; gx += 18) {
                graphics.fill(gx, y + 1, gx + 1, y + h - 1, gridColor);
            }
            for (int gy = y + 16; gy < y + h; gy += 18) {
                graphics.fill(x + 1, gy, x + w - 1, gy + 1, gridColor);
            }

            float cx = x + w * 0.44F;
            float cy = y + h * 0.52F;

            switch (sectionKey) {
                case "sword_immortal" -> renderSwordImmortalDemo(graphics, cx, cy, w, h, timeSec, previewLevel);
                case "sword_array" -> renderSwordArrayDemo(graphics, cx, cy, timeSec, previewLevel);
                case "ricochet" -> renderRicochetDemo(graphics, x, y, w, h, timeSec);
                case "gravity_well" -> renderGravityWellDemo(graphics, cx, cy, timeSec);
                case "homing" -> renderHomingDemo(graphics, x, y, w, h, timeSec);
                case "seismic_slam", "earth_wave" -> renderShockwaveDemo(graphics, cx, cy, timeSec, "earth_wave".equals(sectionKey));
                case "payload_shot", "_payload_showcase" -> renderPayloadAntimatterDemo(graphics, x, y, w, h, timeSec);
                case "medusa_gaze" -> renderMedusaDemo(graphics, x, y, w, h, timeSec);
                case "slime_bounce" -> renderSlimeBounceDemo(graphics, x, y, w, h, timeSec);
                case "parry" -> renderParryDemo(graphics, x, y, w, h, timeSec);
                case "transposition" -> renderTranspositionDemo(graphics, x, y, w, h, timeSec);
                case "blade_throw", "pickaxe_throw" -> renderBoomerangDemo(graphics, x, y, w, h, timeSec, "pickaxe_throw".equals(sectionKey));
                default -> renderArcaneRuneShowcase(graphics, cx, cy, timeSec, sectionKey);
            }

            // 右侧浮空适用装备轮播槽
            if (supportedIcons != null && !supportedIcons.isEmpty()) {
                int slotX = x + w - 26;
                int slotY = y + h / 2 - 8;
                float bob = Mth.sin(timeSec * 3.0F) * 2.0F;
                GrimoireRenderPipeline.drawGlowDisc(graphics, slotX + 8.0F, slotY + 8.0F + bob, 13.0F, 0x554CC9F0, true);
                GrimoireRenderPipeline.drawGlowArc(graphics, slotX + 8.0F, slotY + 8.0F + bob, 11.5F, 1.1F,
                        timeSec * 1.4F, (float) (Math.PI * 1.45D), 16, 0xBBE8C056, true);
                int idx = ((int) (timeSec * 0.85F)) % supportedIcons.size();
                ItemStack icon = supportedIcons.get(idx);
                graphics.pose().pushPose();
                graphics.pose().translate(slotX, slotY + bob, 0.0F);
                graphics.renderItem(icon, 0, 0);
                graphics.pose().popPose();
            }
        } finally {
            graphics.disableScissor();
        }
    }

    /**
     * 剑仙诀迷你演武：背后展开放射扇形光剑，周期性依次弧线突刺目标后归位。
     */
    private static void renderSwordImmortalDemo(GuiGraphics g, float cx, float cy, int w, int h, float t, int lv) {
        int count = Math.min(7, Math.max(3, 1 + lv * 2));
        float ox = cx - 22.0F;
        float oy = cy + 6.0F;
        float targetX = cx + 36.0F;
        float targetY = cy - 2.0F + Mth.sin(t * 2.2F) * 8.0F;

        // 施法者光核与目标红点
        GrimoireRenderPipeline.drawGlowDisc(g, ox, oy, 7.0F, 0x8864D8FF, true);
        GrimoireRenderPipeline.drawGlowDisc(g, targetX, targetY, 6.5F, 0x99FF5566, true);
        GrimoireRenderPipeline.drawGlowArc(g, targetX, targetY, 7.5F, 1.0F, t * 2.5F, (float) Math.PI * 1.5F, 14, 0xAAFF7788, true);

        int activeIdx = ((int) (t * 1.45F)) % count;
        float phase = (t * 1.45F) % 1.0F;

        for (int i = 0; i < count; i++) {
            float deg = -82.0F + (count == 1 ? 0.0F : i * (164.0F / (count - 1)));
            float rad = (float) Math.toRadians(deg - 90.0F);
            float bx = ox + Mth.cos(rad) * 16.0F;
            float by = oy + Mth.sin(rad) * 16.0F + Mth.sin(t * 3.0F + i) * 1.2F;

            if (i == activeIdx) {
                // 弧线突刺并返航
                float u = phase < 0.5F ? phase * 2.0F : (1.0F - phase) * 2.0F;
                float smooth = u * u * (3.0F - 2.0F * u);
                float mx = (bx + targetX) * 0.5F;
                float my = (by + targetY) * 0.5F - 14.0F;
                float px = (1 - smooth) * (1 - smooth) * bx + 2 * (1 - smooth) * smooth * mx + smooth * smooth * targetX;
                float py = (1 - smooth) * (1 - smooth) * by + 2 * (1 - smooth) * smooth * my + smooth * smooth * targetY;

                GrimoireRenderPipeline.drawGlowLine(g, bx, by, px, py, 2.0F, 0x104CC9F0, 0xDD8CF4FF, true);
                GrimoireRenderPipeline.drawStarburst(g, px, py, 5.5F, t * 5.0F, 0xFFE6FFFF);
                if (Math.abs(phase - 0.5F) < 0.12F) {
                    GrimoireRenderPipeline.drawGlowArc(g, targetX, targetY, 12.0F * (1.0F - Math.abs(phase - 0.5F) * 8.0F),
                            1.6F, 0.0F, (float) (Math.PI * 2.0D), 16, 0xCC99F6FF, true);
                }
            } else {
                float tx = bx + Mth.cos(rad) * 9.0F;
                float ty = by + Mth.sin(rad) * 9.0F;
                GrimoireRenderPipeline.drawGlowLine(g, bx, by, tx, ty, 2.1F, 0xAA4EA8FF, 0xFFE8FFFF, true);
            }
        }
    }

    /**
     * 剑阵迷你演武：多把青金光剑环绕旋转，周期性聚拢“万剑归一”绽放光环。
     */
    private static void renderSwordArrayDemo(GuiGraphics g, float cx, float cy, float t, int lv) {
        int count = Math.min(7, Math.max(3, 1 + lv * 2));
        float cycle = (t * 0.55F) % 1.0F;
        float radius = cycle < 0.72F ? 18.0F : 18.0F * (1.0F - (cycle - 0.72F) / 0.28F);

        GrimoireRenderPipeline.drawGlowArc(g, cx, cy, Math.max(4.0F, radius), 1.0F, 0.0F, (float) (Math.PI * 2.0D), 24, 0x554CC9F0, true);
        for (int i = 0; i < count; i++) {
            float a = t * 2.8F + (float) (i * Math.PI * 2.0D / count);
            float sx = cx + Mth.cos(a) * radius;
            float sy = cy + Mth.sin(a) * radius * 0.72F;
            float prevA = a - 0.45F;
            float px = cx + Mth.cos(prevA) * radius;
            float py = cy + Mth.sin(prevA) * radius * 0.72F;
            GrimoireRenderPipeline.drawGlowLine(g, px, py, sx, sy, 2.2F, 0x154CC9F0, 0xEEB8FCFF, true);
            GrimoireRenderPipeline.drawGlowDisc(g, sx, sy, 3.0F, 0xFFFFFFFF, true);
        }
        if (cycle >= 0.85F) {
            float burst = (cycle - 0.85F) / 0.15F;
            GrimoireRenderPipeline.drawGlowArc(g, cx, cy, 4.0F + burst * 20.0F, 2.0F * (1.0F - burst),
                    0.0F, (float) (Math.PI * 2.0D), 20, GrimoireRenderPipeline.withAlpha(0x88EEFF, 1.0F - burst), true);
            GrimoireRenderPipeline.drawStarburst(g, cx, cy, 9.0F * (1.0F - burst * 0.4F), t * 3.0F, 0xFFFFFFFF);
        }
    }

    /**
     * 弹跳箭迷你演武：光矢在墙面间连续 3 次法线反射弹跳并增亮。
     */
    private static void renderRicochetDemo(GuiGraphics g, int x, int y, int w, int h, float t) {
        float[] px = {x + 12.0F, x + w * 0.30F, x + w * 0.52F, x + w * 0.72F};
        float[] py = {y + h - 10.0F, y + 8.0F, y + h - 9.0F, y + 14.0F};
        int[] cols = {0x99F7D560, 0xBBFFA94D, 0xEEFF7043};

        float p = (t * 0.75F) % 1.0F;
        float scaled = p * 3.0F;
        for (int seg = 0; seg < 3; seg++) {
            float segT = Mth.clamp(scaled - seg, 0.0F, 1.0F);
            if (segT <= 0.0F) {
                continue;
            }
            float ex = Mth.lerp(segT, px[seg], px[seg + 1]);
            float ey = Mth.lerp(segT, py[seg], py[seg + 1]);
            GrimoireRenderPipeline.drawGlowLine(g, px[seg], py[seg], ex, ey, 1.8F + seg * 0.5F, 0x20FFD166, cols[seg], true);
            if (segT >= 0.99F) {
                GrimoireRenderPipeline.drawStarburst(g, px[seg + 1], py[seg + 1], 5.5F, t * 4.0F + seg, 0xFFFFE599);
            } else {
                GrimoireRenderPipeline.drawGlowDisc(g, ex, ey, 3.5F, 0xFFFFFFFF, true);
            }
        }
    }

    /**
     * 奇点漩涡迷你演武：虚空暗紫核心 + 螺旋向心坍缩星粒。
     */
    private static void renderGravityWellDemo(GuiGraphics g, float cx, float cy, float t) {
        GrimoireRenderPipeline.drawGlowDisc(g, cx, cy, 18.0F, 0x557B2CBF, true);
        GrimoireRenderPipeline.drawGlowArc(g, cx, cy, 15.0F, 1.4F, t * 2.2F, (float) (Math.PI * 1.6D), 20, 0xAAC77DFF, true);
        GrimoireRenderPipeline.drawGlowArc(g, cx, cy, 9.5F, 1.2F, -t * 3.4F, (float) (Math.PI * 1.4D), 16, 0xCC72EFDD, true);

        for (int i = 0; i < 12; i++) {
            float p = (t * 0.65F + i / 12.0F) % 1.0F;
            float r = (1.0F - p) * 24.0F;
            float a = i * 1.1F + p * 5.2F;
            float sx = cx + Mth.cos(a) * r;
            float sy = cy + Mth.sin(a) * r * 0.78F;
            GrimoireRenderPipeline.drawGlowDisc(g, sx, sy, 2.4F * (0.4F + p * 0.6F),
                    GrimoireRenderPipeline.withAlpha(i % 2 == 0 ? 0xC77DFF : 0x64DFDF, 1.0F - p * 0.25F), true);
        }
        GrimoireRenderPipeline.drawGlowDisc(g, cx, cy, 4.5F, 0xFF0A0618, false);
        GrimoireRenderPipeline.drawGlowArc(g, cx, cy, 5.2F, 1.2F, 0.0F, (float) (Math.PI * 2.0D), 16, 0xFFE0AAFF, true);
    }

    /**
     * 寻踪箭迷你演武：两条平滑弯曲弧线绕弯精准锁定目标。
     */
    private static void renderHomingDemo(GuiGraphics g, int x, int y, int w, int h, float t) {
        float sx = x + 12.0F;
        float sy = y + h * 0.52F;
        float tx = x + w * 0.68F;
        float ty = y + h * 0.50F + Mth.sin(t * 2.1F) * 11.0F;

        GrimoireRenderPipeline.drawGlowDisc(g, tx, ty, 6.0F, 0xAAFF5E7E, true);
        GrimoireRenderPipeline.drawGlowArc(g, tx, ty, 8.0F, 1.0F, t * 2.0F, (float) (Math.PI * 1.5D), 16, 0xAAFF99AC, true);

        for (int k = 0; k < 2; k++) {
            float p = (t * 0.85F + k * 0.5F) % 1.0F;
            float ctrlX = (sx + tx) * 0.45F;
            float ctrlY = sy + (k == 0 ? -22.0F : 22.0F);
            float prevX = sx;
            float prevY = sy;
            int steps = 12;
            for (int i = 1; i <= steps; i++) {
                float u = p * ((float) i / steps);
                float nx = (1 - u) * (1 - u) * sx + 2 * (1 - u) * u * ctrlX + u * u * tx;
                float ny = (1 - u) * (1 - u) * sy + 2 * (1 - u) * u * ctrlY + u * u * ty;
                GrimoireRenderPipeline.drawGlowLine(g, prevX, prevY, nx, ny, 1.8F, 0x225CE1E6, 0xDD9EF7FF, true);
                prevX = nx;
                prevY = ny;
            }
            GrimoireRenderPipeline.drawStarburst(g, prevX, prevY, 4.5F, t * 6.0F, 0xFFFFFFFF);
        }
    }

    /**
     * 天降震荡 / 翻江倒海迷你演武：同心震荡涟漪波。
     */
    private static void renderShockwaveDemo(GuiGraphics g, float cx, float cy, float t, boolean linearWave) {
        if (linearWave) {
            float startX = cx - 42.0F;
            float baseY = cy + 8.0F;
            float wave = (t * 1.1F) % 1.0F;
            for (int i = 0; i < 8; i++) {
                float bx = startX + i * 11.0F;
                float dist = Math.abs(i / 7.0F - wave);
                float lift = Math.max(0.0F, 1.0F - dist * 4.5F) * 12.0F;
                int col = GrimoireRenderPipeline.lerpArgb(0x888B6F47, 0xFFF4C562, lift / 12.0F);
                g.fill((int) bx, (int) (baseY - lift), (int) bx + 7, (int) (baseY - lift) + 7, col);
                if (lift > 3.0F) {
                    GrimoireRenderPipeline.drawGlowDisc(g, bx + 3.5F, baseY - lift, 4.5F, 0x88FFE082, true);
                }
            }
            return;
        }
        for (int i = 0; i < 3; i++) {
            float p = (t * 0.8F + i * 0.33F) % 1.0F;
            float r = 4.0F + p * 26.0F;
            float alpha = 1.0F - p;
            GrimoireRenderPipeline.drawGlowArc(g, cx, cy + 4.0F, r, 2.0F * alpha + 0.5F,
                    0.0F, (float) (Math.PI * 2.0D), 24, GrimoireRenderPipeline.withAlpha(0xF6C453, alpha), true);
        }
        GrimoireRenderPipeline.drawStarburst(g, cx, cy + 4.0F, 7.0F, t * 2.0F, 0xFFFFF3B0);
    }

    /**
     * 万象投射 / 反物质湮灭迷你演武：内吸坍缩 -> 纯白交叉伽马射线 -> 切伦科夫青白冲击环。
     */
    private static void renderPayloadAntimatterDemo(GuiGraphics g, int x, int y, int w, int h, float t) {
        float cx = x + w * 0.44F;
        float cy = y + h * 0.50F;
        float cycle = (t * 0.52F) % 1.0F;

        if (cycle < 0.35F) {
            // 第一段：向心内吸坍缩
            float p = cycle / 0.35F;
            for (int i = 0; i < 10; i++) {
                float a = i * 0.628F + t * 2.0F;
                float r = (1.0F - p) * 24.0F;
                GrimoireRenderPipeline.drawGlowLine(
                        g, cx + Mth.cos(a) * (r + 5.0F), cy + Mth.sin(a) * (r + 5.0F),
                        cx + Mth.cos(a) * r, cy + Mth.sin(a) * r,
                        1.4F, 0x1078E8FF, 0xDDFFFFFF, true
                );
            }
            GrimoireRenderPipeline.drawGlowDisc(g, cx, cy, 4.0F + p * 4.0F, 0xEEFFFFFF, true);
        } else {
            // 第二/三段：交叉对称伽马射线 + 切伦科夫青白/紫光环
            float p = (cycle - 0.35F) / 0.65F;
            float fade = 1.0F - p;
            float r1 = 4.0F + p * 27.0F;
            float r2 = 3.0F + p * 20.0F;
            GrimoireRenderPipeline.drawGlowArc(g, cx, cy, r1, 2.2F * fade + 0.4F, 0.0F, (float) (Math.PI * 2.0D),
                    24, GrimoireRenderPipeline.withAlpha(0x70F3FF, fade), true);
            GrimoireRenderPipeline.drawGlowArc(g, cx, cy, r2, 1.6F * fade + 0.4F, t * 2.0F, (float) (Math.PI * 1.6D),
                    20, GrimoireRenderPipeline.withAlpha(0xB388FF, fade * 0.9F), true);
            float rayLen = (1.0F - p * 0.45F) * 28.0F;
            for (int k = 0; k < 2; k++) {
                float a = (float) (Math.PI * 0.25D + k * Math.PI * 0.5D + p * 0.35D);
                GrimoireRenderPipeline.drawGlowLine(g, cx - Mth.cos(a) * rayLen, cy - Mth.sin(a) * rayLen,
                        cx + Mth.cos(a) * rayLen, cy + Mth.sin(a) * rayLen,
                        2.0F * fade + 0.5F, 0x0070F3FF, GrimoireRenderPipeline.withAlpha(0xFFFFFF, fade), true);
            }
            GrimoireRenderPipeline.drawStarburst(g, cx, cy, 10.0F * fade, t * 3.0F, GrimoireRenderPipeline.withAlpha(0xFFFFFF, fade));
        }
    }

    /**
     * 木头人迷你演武：视线圆锥扫过目标将其冰蓝石化定格。
     */
    private static void renderMedusaDemo(GuiGraphics g, int x, int y, int w, int h, float t) {
        float ox = x + 16.0F;
        float oy = y + h * 0.52F;
        float sweep = Mth.sin(t * 1.6F) * 0.42F;
        GrimoireRenderPipeline.drawGlowCone(g, ox, oy, 54.0F, sweep, 0.28F, 0x77FFE082, 0x08FFE082);
        GrimoireRenderPipeline.drawGlowDisc(g, ox, oy, 5.0F, 0xEEFFE082, true);

        float tx = ox + 38.0F;
        float ty = oy + 2.0F;
        boolean frozen = Math.abs(sweep) < 0.28F;
        int col = frozen ? 0xDD90E0EF : 0xDDFF595E;
        float jitter = frozen ? 0.0F : Mth.sin(t * 14.0F) * 2.5F;
        GrimoireRenderPipeline.drawGlowDisc(g, tx, ty + jitter, 6.5F, col, true);
        if (frozen) {
            GrimoireRenderPipeline.drawGlowArc(g, tx, ty, 9.0F, 1.3F, 0.0F, (float) (Math.PI * 2.0D), 16, 0xCCCAF0F8, true);
        }
    }

    /**
     * 弹簧靴迷你演武：连续高弹抛物线连跳轨迹。
     */
    private static void renderSlimeBounceDemo(GuiGraphics g, int x, int y, int w, int h, float t) {
        float floorY = y + h - 8.0F;
        GrimoireRenderPipeline.drawGlowLine(g, x + 8.0F, floorY, x + w - 34.0F, floorY, 1.2F, 0x337AE582, 0x337AE582, true);
        float p = (t * 0.75F) % 1.0F;
        float span = w - 48.0F;
        float bx = x + 12.0F + p * span;
        float hop = Math.abs(Mth.sin(p * (float) Math.PI * 2.0F));
        float by = floorY - hop * 24.0F - 3.0F;

        for (int i = 1; i <= 6; i++) {
            float tp = Math.max(0.0F, p - i * 0.03F);
            float tx = x + 12.0F + tp * span;
            float ty = floorY - Math.abs(Mth.sin(tp * (float) Math.PI * 2.0F)) * 24.0F - 3.0F;
            GrimoireRenderPipeline.drawGlowDisc(g, tx, ty, 3.2F * (1.0F - i * 0.13F),
                    GrimoireRenderPipeline.withAlpha(0x80ED99, 0.65F - i * 0.09F), true);
        }
        GrimoireRenderPipeline.drawGlowDisc(g, bx, by, 5.0F, 0xFF80ED99, true);
    }

    /**
     * 完美弹反迷你演武：红矢袭来触及金色盾弧瞬间火花四溅加速反弹。
     */
    private static void renderParryDemo(GuiGraphics g, int x, int y, int w, int h, float t) {
        float shieldX = x + w * 0.34F;
        float cy = y + h * 0.52F;
        float p = (t * 1.05F) % 1.0F;

        GrimoireRenderPipeline.drawGlowArc(g, shieldX - 8.0F, cy, 14.0F, 2.2F, -0.75F, 1.5F, 14, 0xEEFFD166, true);
        if (p < 0.45F) {
            float u = p / 0.45F;
            float px = Mth.lerp(u, x + w * 0.74F, shieldX + 6.0F);
            GrimoireRenderPipeline.drawGlowLine(g, px + 10.0F, cy, px, cy, 2.0F, 0x10FF595E, 0xEEFF595E, true);
        } else {
            float u = (p - 0.45F) / 0.55F;
            float px = Mth.lerp(u, shieldX + 6.0F, x + w * 0.78F);
            GrimoireRenderPipeline.drawGlowLine(g, px - 14.0F, cy, px, cy, 2.5F, 0x2064DFDF, 0xFFCCFFFF, true);
            if (u < 0.35F) {
                GrimoireRenderPipeline.drawStarburst(g, shieldX + 6.0F, cy, 9.0F * (1.0F - u * 2.6F), t * 6.0F, 0xFFFFF3B0);
            }
        }
    }

    /**
     * 移形换影迷你演武：双星连线并周期闪光互换位置。
     */
    private static void renderTranspositionDemo(GuiGraphics g, int x, int y, int w, int h, float t) {
        float ax = x + w * 0.24F;
        float bx = x + w * 0.62F;
        float cy = y + h * 0.52F;
        float p = (t * 0.75F) % 1.0F;
        boolean swapped = p > 0.5F;
        int colA = swapped ? 0xFFFF6B9D : 0xFF56CFE1;
        int colB = swapped ? 0xFF56CFE1 : 0xFFFF6B9D;

        GrimoireRenderPipeline.drawGlowLine(g, ax, cy, bx, cy, 1.3F, 0x44B388FF, 0x44B388FF, true);
        GrimoireRenderPipeline.drawGlowDisc(g, ax, cy, 7.0F, colA, true);
        GrimoireRenderPipeline.drawGlowDisc(g, bx, cy, 7.0F, colB, true);
        float distEdge = Math.min(Math.abs(p - 0.5F), Math.min(p, 1.0F - p));
        if (distEdge < 0.14F) {
            float s = 1.0F - distEdge / 0.14F;
            GrimoireRenderPipeline.drawStarburst(g, ax, cy, 9.0F * s, t * 5.0F, 0xFFE0AAFF);
            GrimoireRenderPipeline.drawStarburst(g, bx, cy, 9.0F * s, -t * 5.0F, 0xFFE0AAFF);
        }
    }

    /**
     * 飞剑 / 镐击回旋轨迹迷你演武。
     */
    private static void renderBoomerangDemo(GuiGraphics g, int x, int y, int w, int h, float t, boolean pickaxe) {
        float cx = x + w * 0.43F;
        float cy = y + h * 0.52F;
        int accent = pickaxe ? 0xF4A261 : 0x64DFDF;
        float a = t * 3.4F;
        float px = cx + Mth.cos(a) * 28.0F;
        float py = cy + Mth.sin(a) * 11.0F;
        float prevX = cx + Mth.cos(a - 0.55F) * 28.0F;
        float prevY = cy + Mth.sin(a - 0.55F) * 11.0F;
        GrimoireRenderPipeline.drawGlowLine(g, prevX, prevY, px, py, 2.3F,
                GrimoireRenderPipeline.withAlpha(accent, 0.1F), GrimoireRenderPipeline.withAlpha(accent, 0.95F), true);
        GrimoireRenderPipeline.drawStarburst(g, px, py, 6.0F, t * 9.0F, 0xFFFFFFFF);
    }

    /**
     * 通用星辉法阵呼吸展示（适用于其余全部附魔，按机制赋予主题光晕色）。
     */
    private static void renderArcaneRuneShowcase(GuiGraphics g, float cx, float cy, float t, String key) {
        int primary = switch (key) {
            case "auto_smelt", "lava_walker" -> 0xFF9F1C;
            case "beheading", "execution", "armor_piercing", "home_run" -> 0xFF5C77;
            case "weightless", "rapid_breach", "grappling" -> 0x64DFDF;
            case "discord", "boogie", "disarm", "bury_bonk" -> 0xC77DFF;
            default -> 0xE8C056;
        };
        float pulse = 1.0F + Mth.sin(t * 2.4F) * 0.08F;
        GrimoireRenderPipeline.drawGlowDisc(g, cx, cy, 20.0F * pulse, GrimoireRenderPipeline.withAlpha(primary, 0.25F), true);
        GrimoireRenderPipeline.drawGlowArc(g, cx, cy, 18.0F * pulse, 1.3F, t * 1.1F, (float) (Math.PI * 1.55D),
                20, GrimoireRenderPipeline.withAlpha(primary, 0.85F), true);
        GrimoireRenderPipeline.drawGlowArc(g, cx, cy, 11.5F, 1.0F, -t * 1.8F, (float) (Math.PI * 1.45D),
                16, 0xBBE8C056, true);
        GrimoireRenderPipeline.drawStarburst(g, cx, cy, 7.5F * pulse, t * 0.9F, 0xFFFFFFFF);

        for (int i = 0; i < 4; i++) {
            float a = t * 1.3F + i * (float) (Math.PI * 0.5D);
            GrimoireRenderPipeline.drawGlowDisc(g, cx + Mth.cos(a) * 18.0F, cy + Mth.sin(a) * 18.0F,
                    2.6F, GrimoireRenderPipeline.withAlpha(primary, 0.9F), true);
        }
    }

    /**
     * 动态配置推演：读取当前生效配置，为指定附魔与等级实时生成 2~3 条精准参数摘要。
     */
    public static List<Component> buildDynamicStats(String sectionKey, int level) {
        List<Component> lines = new ArrayList<>();
        if (!LiziEnchantmentsConfig.isLoaded()) {
            return lines;
        }
        int lv = Math.max(1, level);
        switch (sectionKey) {
            case "auto_smelt" -> {
                lines.add(stat("lizi_enchantments.grimoire.stat.raw_only",
                        boolText(LiziEnchantmentsConfig.AUTO_SMELT_RAW_MATERIALS_ONLY.get())));
                lines.add(stat("lizi_enchantments.grimoire.stat.drop_xp",
                        boolText(LiziEnchantmentsConfig.AUTO_SMELT_DROP_XP.get())));
            }
            case "weightless" -> lines.add(stat("lizi_enchantments.grimoire.stat.duration_sec",
                    fmtSec(LiziEnchantmentsConfig.WEIGHTLESS_MAX_NO_GRAVITY_TICKS.get())));
            case "homing" -> {
                double range = LiziEnchantmentsConfig.HOMING_SEARCH_RANGE_BASE.get()
                        + (lv - 1) * LiziEnchantmentsConfig.HOMING_SEARCH_RANGE_PER_LEVEL.get();
                double turnRate = Mth.clamp(
                        LiziEnchantmentsConfig.HOMING_TURN_RATE_BASE.get()
                                + (lv - 1) * LiziEnchantmentsConfig.HOMING_TURN_RATE_PER_LEVEL.get(),
                        0.01D,
                        1.0D
                );
                lines.add(stat("lizi_enchantments.grimoire.stat.range_blocks", fmt1(range)));
                lines.add(stat("lizi_enchantments.grimoire.stat.turn_rate", fmtPct(turnRate)));
            }
            case "blade_throw" -> {
                double vel = LiziEnchantmentsConfig.BLADE_THROW_BASE_VELOCITY.get()
                        + (lv - 1) * LiziEnchantmentsConfig.BLADE_THROW_VELOCITY_PER_LEVEL.get();
                double ret = LiziEnchantmentsConfig.BLADE_THROW_RETURN_SPEED_BASE.get()
                        + (lv - 1) * LiziEnchantmentsConfig.BLADE_THROW_RETURN_SPEED_PER_LEVEL.get();
                lines.add(stat("lizi_enchantments.grimoire.stat.velocity", fmt2(vel)));
                lines.add(stat("lizi_enchantments.grimoire.stat.return_speed", fmt2(ret)));
            }
            case "rapid_breach" -> {
                int reduced = lv * LiziEnchantmentsConfig.RAPID_BREACH_TICKS_REDUCED_PER_LEVEL.get();
                lines.add(stat("lizi_enchantments.grimoire.stat.iframe_reduced",
                        reduced + " ticks (" + Math.min(100, reduced * 10) + "%)"));
            }
            case "payload_shot" -> {
                double velMult = 1.0D + (lv - 1) * LiziEnchantmentsConfig.PAYLOAD_SHOT_VELOCITY_BONUS_PER_LEVEL.get();
                double dmgMult = 1.0D + (lv - 1) * LiziEnchantmentsConfig.PAYLOAD_SHOT_DAMAGE_BONUS_PER_LEVEL.get();
                double capMult = 1.0D + (lv - 1) * LiziEnchantmentsConfig.PAYLOAD_SHOT_MAX_DAMAGE_BONUS_PER_LEVEL.get();
                double blockCap = LiziEnchantmentsConfig.PAYLOAD_SHOT_MAX_BLOCK_IMPACT_DAMAGE.get() * capMult;
                double itemCap = LiziEnchantmentsConfig.PAYLOAD_SHOT_MAX_ITEM_IMPACT_DAMAGE.get() * capMult;
                lines.add(stat("lizi_enchantments.grimoire.stat.speed_mult", fmtPct(velMult)));
                lines.add(stat("lizi_enchantments.grimoire.stat.damage_mult", fmtPct(dmgMult)));
                lines.add(stat("lizi_enchantments.grimoire.stat.payload_caps", fmt0(blockCap) + "/" + fmt0(itemCap)));
            }
            case "beheading" -> {
                double chance = Math.min(1.0D, LiziEnchantmentsConfig.BEHEADING_BASE_CHANCE.get()
                        + lv * LiziEnchantmentsConfig.BEHEADING_CHANCE_PER_LEVEL.get());
                lines.add(stat("lizi_enchantments.grimoire.stat.trigger_chance", fmtPct(chance)));
                lines.add(stat("lizi_enchantments.grimoire.stat.looting_bonus",
                        "+" + fmtPct(LiziEnchantmentsConfig.BEHEADING_LOOTING_BONUS_PER_LEVEL.get()) + "/Lv"));
            }
            case "armor_piercing" -> {
                double ratio = Math.min(LiziEnchantmentsConfig.ARMOR_PIERCING_MAX_RATIO.get(),
                        lv * LiziEnchantmentsConfig.ARMOR_PIERCING_RATIO_PER_LEVEL.get());
                lines.add(stat("lizi_enchantments.grimoire.stat.armor_ignore", fmtPct(ratio)));
            }
            case "execution" -> {
                double th = lv * LiziEnchantmentsConfig.EXECUTION_THRESHOLD_PER_LEVEL.get();
                lines.add(stat("lizi_enchantments.grimoire.stat.execute_hp", fmtPct(th)));
                lines.add(stat("lizi_enchantments.grimoire.stat.allow_bosses",
                        boolText(LiziEnchantmentsConfig.EXECUTION_ALLOW_BOSSES.get())));
            }
            case "lava_walker" -> {
                int r = LiziEnchantmentsConfig.LAVA_WALKER_BASE_RADIUS.get()
                        + lv * LiziEnchantmentsConfig.LAVA_WALKER_RADIUS_PER_LEVEL.get();
                lines.add(stat("lizi_enchantments.grimoire.stat.range_blocks", String.valueOf(r)));
            }
            case "sword_array" -> {
                int blades = LiziEnchantmentsConfig.SWORD_ARRAY_BLADES_BASE.get()
                        + lv * LiziEnchantmentsConfig.SWORD_ARRAY_BLADES_PER_LEVEL.get();
                int dur = LiziEnchantmentsConfig.SWORD_ARRAY_DURATION_BASE_TICKS.get()
                        + lv * LiziEnchantmentsConfig.SWORD_ARRAY_DURATION_PER_LEVEL_TICKS.get();
                lines.add(stat("lizi_enchantments.grimoire.stat.blade_count", String.valueOf(blades)));
                lines.add(stat("lizi_enchantments.grimoire.stat.duration_sec", fmtSec(dur)));
            }
            case "sword_immortal" -> {
                int blades = LiziEnchantmentsConfig.SWORD_IMMORTAL_BLADES_BASE.get()
                        + lv * LiziEnchantmentsConfig.SWORD_IMMORTAL_BLADES_PER_LEVEL.get();
                int dur = LiziEnchantmentsConfig.SWORD_IMMORTAL_DURATION_BASE_TICKS.get()
                        + lv * LiziEnchantmentsConfig.SWORD_IMMORTAL_DURATION_PER_LEVEL_TICKS.get();
                lines.add(stat("lizi_enchantments.grimoire.stat.blade_count", String.valueOf(blades)));
                lines.add(stat("lizi_enchantments.grimoire.stat.duration_sec", fmtSec(dur)));
            }
            case "pickaxe_throw" -> {
                double vel = LiziEnchantmentsConfig.PICKAXE_THROW_BASE_VELOCITY.get()
                        + (lv - 1) * LiziEnchantmentsConfig.PICKAXE_THROW_VELOCITY_PER_LEVEL.get();
                double ret = LiziEnchantmentsConfig.PICKAXE_THROW_RETURN_SPEED_BASE.get()
                        + (lv - 1) * LiziEnchantmentsConfig.PICKAXE_THROW_RETURN_SPEED_PER_LEVEL.get();
                lines.add(stat("lizi_enchantments.grimoire.stat.velocity", fmt2(vel)));
                lines.add(stat("lizi_enchantments.grimoire.stat.return_speed", fmt2(ret)));
            }
            case "parry" -> {
                int win = LiziEnchantmentsConfig.PARRY_BASE_WINDOW_TICKS.get()
                        + (lv - 1) * LiziEnchantmentsConfig.PARRY_WINDOW_TICKS_PER_LEVEL.get();
                double ref = LiziEnchantmentsConfig.PARRY_MELEE_REFLECT_DAMAGE_RATIO.get()
                        + (lv - 1) * LiziEnchantmentsConfig.PARRY_MELEE_REFLECT_PER_LEVEL.get();
                lines.add(stat("lizi_enchantments.grimoire.stat.parry_window", fmtSec(win)));
                lines.add(stat("lizi_enchantments.grimoire.stat.reflect_ratio", fmtPct(ref)));
            }
            case "transposition" -> {
                double range = LiziEnchantmentsConfig.TRANSPOSITION_BASE_MAX_RANGE.get()
                        + (lv - 1) * LiziEnchantmentsConfig.TRANSPOSITION_RANGE_PER_LEVEL.get();
                lines.add(stat("lizi_enchantments.grimoire.stat.range_blocks", fmt0(range)));
                lines.add(stat("lizi_enchantments.grimoire.stat.cooldown_sec",
                        fmtSec(LiziEnchantmentsConfig.TRANSPOSITION_COOLDOWN_TICKS.get())));
            }
            case "seismic_slam" -> {
                double r = LiziEnchantmentsConfig.SEISMIC_SLAM_BASE_RADIUS.get()
                        + (lv - 1) * LiziEnchantmentsConfig.SEISMIC_SLAM_RADIUS_PER_LEVEL.get();
                double fallRed = Math.min(0.85D, LiziEnchantmentsConfig.SEISMIC_SLAM_FALL_DAMAGE_REDUCTION_BASE.get()
                        + (lv - 1) * LiziEnchantmentsConfig.SEISMIC_SLAM_FALL_DAMAGE_REDUCTION_PER_LEVEL.get());
                double maxDmg = LiziEnchantmentsConfig.SEISMIC_SLAM_MAX_DAMAGE.get()
                        * (1.0D + (lv - 1) * LiziEnchantmentsConfig.SEISMIC_SLAM_MAX_DAMAGE_BONUS_PER_LEVEL.get());
                lines.add(stat("lizi_enchantments.grimoire.stat.range_blocks", fmt1(r)));
                lines.add(stat("lizi_enchantments.grimoire.stat.fall_reduce", fmtPct(fallRed)));
                lines.add(stat("lizi_enchantments.grimoire.stat.max_dmg", fmt1(maxDmg)));
            }
            case "discord" -> {
                int dur = LiziEnchantmentsConfig.DISCORD_DURATION_BASE_TICKS.get()
                        + (lv - 1) * LiziEnchantmentsConfig.DISCORD_DURATION_PER_LEVEL_TICKS.get();
                double r = LiziEnchantmentsConfig.DISCORD_SEARCH_RADIUS_BASE.get()
                        + (lv - 1) * LiziEnchantmentsConfig.DISCORD_SEARCH_RADIUS_PER_LEVEL.get();
                lines.add(stat("lizi_enchantments.grimoire.stat.duration_sec", fmtSec(dur)));
                lines.add(stat("lizi_enchantments.grimoire.stat.range_blocks", fmt0(r)));
            }
            case "home_run" -> {
                double spd = LiziEnchantmentsConfig.HOME_RUN_LAUNCH_SPEED_BASE.get()
                        + (lv - 1) * LiziEnchantmentsConfig.HOME_RUN_LAUNCH_SPEED_PER_LEVEL.get();
                double dmg = LiziEnchantmentsConfig.HOME_RUN_IMPACT_DAMAGE_BASE.get()
                        + (lv - 1) * LiziEnchantmentsConfig.HOME_RUN_IMPACT_DAMAGE_PER_LEVEL.get();
                lines.add(stat("lizi_enchantments.grimoire.stat.velocity", fmt2(spd)));
                lines.add(stat("lizi_enchantments.grimoire.stat.impact_dmg", fmt1(dmg)));
            }
            case "grappling" -> {
                double pull = LiziEnchantmentsConfig.GRAPPLING_PULL_SPEED_BASE.get()
                        + (lv - 1) * LiziEnchantmentsConfig.GRAPPLING_PULL_SPEED_PER_LEVEL.get();
                lines.add(stat("lizi_enchantments.grimoire.stat.velocity", fmt2(pull)));
                lines.add(stat("lizi_enchantments.grimoire.stat.cooldown_sec",
                        fmtSec(LiziEnchantmentsConfig.GRAPPLING_COOLDOWN_TICKS.get())));
            }
            case "ricochet" -> {
                int bounces = LiziEnchantmentsConfig.RICOCHET_BOUNCES_BASE.get()
                        + lv * LiziEnchantmentsConfig.RICOCHET_BOUNCES_PER_LEVEL.get();
                lines.add(stat("lizi_enchantments.grimoire.stat.bounces", String.valueOf(bounces)));
                lines.add(stat("lizi_enchantments.grimoire.stat.bounce_bonus",
                        "+" + fmtPct(LiziEnchantmentsConfig.RICOCHET_DAMAGE_BONUS_PER_BOUNCE.get())));
            }
            case "gravity_well" -> {
                int dur = LiziEnchantmentsConfig.GRAVITY_WELL_DURATION_BASE_TICKS.get()
                        + (lv - 1) * LiziEnchantmentsConfig.GRAVITY_WELL_DURATION_PER_LEVEL_TICKS.get();
                double r = LiziEnchantmentsConfig.GRAVITY_WELL_RADIUS_BASE.get()
                        + (lv - 1) * LiziEnchantmentsConfig.GRAVITY_WELL_RADIUS_PER_LEVEL.get();
                lines.add(stat("lizi_enchantments.grimoire.stat.duration_sec", fmtSec(dur)));
                lines.add(stat("lizi_enchantments.grimoire.stat.range_blocks", fmt1(r)));
            }
            case "slime_bounce" -> {
                double ret = Math.min(0.95D, LiziEnchantmentsConfig.SLIME_BOUNCE_RETENTION_BASE.get()
                        + (lv - 1) * LiziEnchantmentsConfig.SLIME_BOUNCE_RETENTION_PER_LEVEL.get());
                double boost = LiziEnchantmentsConfig.SLIME_BOUNCE_HORIZONTAL_BOOST_BASE.get()
                        + (lv - 1) * LiziEnchantmentsConfig.SLIME_BOUNCE_HORIZONTAL_BOOST_PER_LEVEL.get();
                lines.add(stat("lizi_enchantments.grimoire.stat.bounce_retain", fmtPct(ret)));
                lines.add(stat("lizi_enchantments.grimoire.stat.horiz_boost", fmt2(boost) + "x"));
            }
            case "bury_bonk" -> {
                int dur = LiziEnchantmentsConfig.BURY_BONK_DURATION_BASE_TICKS.get()
                        + (lv - 1) * LiziEnchantmentsConfig.BURY_BONK_DURATION_PER_LEVEL_TICKS.get();
                lines.add(stat("lizi_enchantments.grimoire.stat.duration_sec", fmtSec(dur)));
                lines.add(stat("lizi_enchantments.grimoire.stat.cooldown_sec",
                        fmtSec(LiziEnchantmentsConfig.BURY_BONK_COOLDOWN_TICKS.get())));
            }
            case "earth_wave" -> {
                int len = LiziEnchantmentsConfig.EARTH_WAVE_RANGE_BASE.get()
                        + (lv - 1) * LiziEnchantmentsConfig.EARTH_WAVE_RANGE_PER_LEVEL.get();
                double dmg = LiziEnchantmentsConfig.EARTH_WAVE_DAMAGE_BASE.get()
                        + (lv - 1) * LiziEnchantmentsConfig.EARTH_WAVE_DAMAGE_PER_LEVEL.get();
                lines.add(stat("lizi_enchantments.grimoire.stat.range_blocks", String.valueOf(len)));
                lines.add(stat("lizi_enchantments.grimoire.stat.impact_dmg", fmt1(dmg)));
            }
            case "boogie" -> {
                int dur = LiziEnchantmentsConfig.BOOGIE_DURATION_BASE_TICKS.get()
                        + (lv - 1) * LiziEnchantmentsConfig.BOOGIE_DURATION_PER_LEVEL_TICKS.get();
                lines.add(stat("lizi_enchantments.grimoire.stat.duration_sec", fmtSec(dur)));
                lines.add(stat("lizi_enchantments.grimoire.stat.allow_bosses",
                        boolText(LiziEnchantmentsConfig.BOOGIE_ALLOW_BOSSES.get())));
            }
            case "disarm" -> {
                double swordP = Math.min(1.0D, LiziEnchantmentsConfig.DISARM_SWORD_CHANCE_BASE.get()
                        + (lv - 1) * LiziEnchantmentsConfig.DISARM_SWORD_CHANCE_PER_LEVEL.get());
                double rodP = Math.min(1.0D, LiziEnchantmentsConfig.DISARM_ROD_CHANCE_BASE.get()
                        + (lv - 1) * LiziEnchantmentsConfig.DISARM_ROD_CHANCE_PER_LEVEL.get());
                lines.add(stat("lizi_enchantments.grimoire.stat.sword_chance", fmtPct(swordP)));
                lines.add(stat("lizi_enchantments.grimoire.stat.rod_chance", fmtPct(rodP)));
            }
            case "medusa_gaze" -> {
                double range = LiziEnchantmentsConfig.MEDUSA_GAZE_RANGE_BASE.get()
                        + (lv - 1) * LiziEnchantmentsConfig.MEDUSA_GAZE_RANGE_PER_LEVEL.get();
                int maxT = LiziEnchantmentsConfig.MEDUSA_GAZE_MAX_TARGETS_BASE.get()
                        + (lv - 1) * LiziEnchantmentsConfig.MEDUSA_GAZE_MAX_TARGETS_PER_LEVEL.get();
                lines.add(stat("lizi_enchantments.grimoire.stat.range_blocks", fmt0(range)));
                lines.add(stat("lizi_enchantments.grimoire.stat.max_targets", String.valueOf(maxT)));
            }
            default -> {
            }
        }
        return lines;
    }

    /**
     * 当无法从注册表解析物品集合时，为常见附魔提供回退演示物品图标。
     */
    public static List<ItemStack> fallbackIcons(String sectionKey) {
        return switch (sectionKey) {
            case "auto_smelt", "pickaxe_throw" -> List.of(new ItemStack(Items.NETHERITE_PICKAXE), new ItemStack(Items.DIAMOND_PICKAXE));
            case "bury_bonk" -> List.of(new ItemStack(Items.NETHERITE_SHOVEL));
            case "earth_wave" -> List.of(new ItemStack(Items.NETHERITE_HOE));
            case "parry" -> List.of(new ItemStack(Items.SHIELD));
            case "grappling" -> List.of(new ItemStack(Items.FISHING_ROD));
            case "medusa_gaze" -> List.of(new ItemStack(Items.NETHERITE_HELMET));
            case "lava_walker", "seismic_slam", "slime_bounce" -> List.of(new ItemStack(Items.NETHERITE_BOOTS));
            case "blade_throw", "sword_array", "sword_immortal", "beheading", "home_run" -> List.of(new ItemStack(Items.NETHERITE_SWORD));
            case "disarm" -> List.of(new ItemStack(Items.NETHERITE_SWORD), new ItemStack(Items.FISHING_ROD));
            case "armor_piercing", "execution" -> List.of(new ItemStack(Items.NETHERITE_SWORD), new ItemStack(Items.BOW));
            case "_payload_showcase" -> List.of(new ItemStack(Items.BOW), new ItemStack(Items.ANVIL), new ItemStack(Items.TNT), new ItemStack(Items.NETHER_STAR));
            default -> List.of(new ItemStack(Items.BOW), new ItemStack(Items.CROSSBOW));
        };
    }

    private static Component stat(String key, Object value) {
        return Component.translatable(key, value);
    }

    private static Component boolText(boolean v) {
        return Component.translatable(v ? "lizi_enchantments.grimoire.bool.yes" : "lizi_enchantments.grimoire.bool.no");
    }

    private static String fmtSec(int ticks) {
        return String.format(Locale.ROOT, "%.1fs", ticks / 20.0F);
    }

    private static String fmt0(double v) {
        return String.format(Locale.ROOT, "%.0f", v);
    }

    private static String fmt1(double v) {
        return String.format(Locale.ROOT, "%.1f", v);
    }

    private static String fmt2(double v) {
        return String.format(Locale.ROOT, "%.2f", v);
    }

    private static String fmtPct(double v) {
        return String.format(Locale.ROOT, "%.0f%%", v * 100.0D);
    }
}
