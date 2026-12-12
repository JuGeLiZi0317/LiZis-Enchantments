package com.lizi.enchantments.client;

import com.lizi.enchantments.config.LiziClientConfig;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.joml.Matrix4f;

/**
 * 反物质湮灭电影级视听演出控制器（纯客户端，100% 全光影兼容）：
 * 1. 前置真空死寂音效抽空（Audio Ducking）：临界前 ~0.25s 压低环境/方块/怪物轨道运行增益，绝不修改 options.txt，爆发瞬间精准恢复。
 * 2. 打击帧真反色（1~2 帧黑底白影）：使用 GL_ONE_MINUS_DST_COLOR 混合模式反转全屏 RGB，零自定义 Shader 依赖。
 * 3. 镜头压迫控制：坍缩末段 FOV 向内收紧、爆发瞬间 FOV 猛张回弹 + 距离衰减短促高质感微震。
 */
@OnlyIn(Dist.CLIENT)
public final class AntimatterCinematicController {
    private static final SoundSource[] DUCKED_SOURCES = {
            SoundSource.AMBIENT,
            SoundSource.WEATHER,
            SoundSource.BLOCKS,
            SoundSource.HOSTILE,
            SoundSource.NEUTRAL,
            SoundSource.MUSIC,
            SoundSource.RECORDS
    };

    private static final double MAX_EFFECT_RANGE = 56.0D;
    private static final double MAX_INVERT_RANGE = 48.0D;

    private static final List<CinematicPulse> ACTIVE_PULSES = new ArrayList<>();
    private static boolean audioCurrentlyDucked = false;

    private AntimatterCinematicController() {
    }

    public static void clear() {
        ACTIVE_PULSES.clear();
        restoreAudioIfDucked();
    }

    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            clear();
        }
    }

    public static void trigger(Vec3 center, int collapseTicks) {
        if (ACTIVE_PULSES.size() >= 8) {
            ACTIVE_PULSES.remove(0);
        }
        int safeCollapse = Math.max(5, collapseTicks);
        // 总控制窗口：坍缩期 + 2 刻打击帧 + 18 刻爆发震屏与回弹
        ACTIVE_PULSES.add(new CinematicPulse(center, safeCollapse, safeCollapse + 20));
    }

    public static void onClientTickPost(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused() || mc.level == null || mc.player == null) {
            restoreAudioIfDucked();
            return;
        }
        if (ACTIVE_PULSES.isEmpty()) {
            restoreAudioIfDucked();
            return;
        }

        Vec3 eyePos = mc.player.getEyePosition();
        float strongestDuck = 0.0F;

        Iterator<CinematicPulse> it = ACTIVE_PULSES.iterator();
        while (it.hasNext()) {
            CinematicPulse pulse = it.next();
            pulse.ageTicks++;
            if (pulse.ageTicks >= pulse.totalTicks) {
                it.remove();
                continue;
            }

            if (LiziClientConfig.isAudioDuckingEnabled()) {
                double dist = eyePos.distanceTo(pulse.center);
                if (dist < MAX_EFFECT_RANGE) {
                    float distWeight = (float) Mth.clamp(1.0D - dist / MAX_EFFECT_RANGE, 0.0D, 1.0D);
                    // 临界最后 5 刻至打击帧结束（collapseTicks - 5 .. collapseTicks + 1）进入真空死寂
                    int duckStart = Math.max(0, pulse.collapseTicks - 5);
                    int duckEnd = pulse.collapseTicks + 1;
                    if (pulse.ageTicks >= duckStart && pulse.ageTicks <= duckEnd) {
                        float ramp = Mth.clamp((pulse.ageTicks - duckStart + 1) / 3.0F, 0.45F, 1.0F);
                        strongestDuck = Math.max(strongestDuck, ramp * distWeight);
                    }
                }
            }
        }

        if (strongestDuck > 0.05F) {
            applyAudioDuck(mc, strongestDuck);
        } else {
            restoreAudioIfDucked();
        }
    }

    private static void applyAudioDuck(Minecraft mc, float duckStrength) {
        SoundManager soundManager = mc.getSoundManager();
        // 最低压低至原音量的 4%，保留 PLAYERS 频道让高频电流拉升音与延迟重击破空而出
        float gainFactor = Mth.lerp(Mth.clamp(duckStrength, 0.0F, 1.0F), 1.0F, 0.04F);
        for (SoundSource source : DUCKED_SOURCES) {
            float base = mc.options.getSoundSourceVolume(source);
            soundManager.updateSourceVolume(source, base * gainFactor);
        }
        audioCurrentlyDucked = true;
    }

    private static void restoreAudioIfDucked() {
        if (!audioCurrentlyDucked) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.options != null && mc.getSoundManager() != null) {
            SoundManager soundManager = mc.getSoundManager();
            for (SoundSource source : DUCKED_SOURCES) {
                soundManager.updateSourceVolume(source, mc.options.getSoundSourceVolume(source));
            }
        }
        audioCurrentlyDucked = false;
    }

    // ==================== 1~2 帧真反色打击帧（黑底白影） + 蓝白闪帧 ====================

    public static void onRenderGuiPre(RenderGuiEvent.Pre event) {
        if (ACTIVE_PULSES.isEmpty() || !LiziClientConfig.isImpactInvertEnabled()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }

        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        Vec3 eyePos = mc.player.getEyePosition(partialTick);

        boolean doInvert = false;
        float flashAlpha = 0.0F;

        for (CinematicPulse pulse : ACTIVE_PULSES) {
            double dist = eyePos.distanceTo(pulse.center);
            if (dist > MAX_INVERT_RANGE) {
                continue;
            }
            float distFactor = (float) Mth.clamp(1.0D - dist / MAX_INVERT_RANGE, 0.0D, 1.0D);
            float t = pulse.ageTicks + partialTick;
            float dt = t - pulse.collapseTicks;

            // 打击帧 0.0 ~ 1.65 刻（约 1~3 帧）：高距离权重时触发真画面反色（黑底白影）
            float intensity = LiziClientConfig.getFlashIntensity();
            if (dt >= 0.0F && dt < 1.65F && distFactor > 0.22F && intensity > 0.01F) {
                doInvert = true;
            } else if (dt >= 1.65F && dt < 3.6F && intensity > 0.01F) {
                // 反色后紧接极短促的冷青白高能闪白收尾（受 flashIntensity 缩放）
                float fade = 1.0F - (dt - 1.65F) / 1.95F;
                flashAlpha = Math.max(flashAlpha, Mth.clamp(fade * fade * 0.48F * distFactor * intensity, 0.0F, 0.85F));
            }
        }

        if (!doInvert && flashAlpha <= 0.005F) {
            return;
        }

        GuiGraphics guiGraphics = event.getGuiGraphics();
        int screenW = guiGraphics.guiWidth();
        int screenH = guiGraphics.guiHeight();
        Matrix4f matrix = guiGraphics.pose().last().pose();

        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        try {
            if (doInvert) {
                // GL_ONE_MINUS_DST_COLOR, GL_ZERO：直接将帧缓冲 RGB 精确反转为 (1 - RGB)，零 Shader 依赖、极高光影兼容性
                RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE_MINUS_DST_COLOR, GlStateManager.DestFactor.ZERO);
                drawFullscreenQuad(matrix, screenW, screenH, 1.0F, 1.0F, 1.0F, 1.0F);
            } else {
                RenderSystem.defaultBlendFunc();
                drawFullscreenQuad(matrix, screenW, screenH, 0.82F, 0.96F, 1.0F, flashAlpha);
            }
        } finally {
            RenderSystem.defaultBlendFunc();
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
        }
    }

    private static void drawFullscreenQuad(
            Matrix4f matrix,
            int width,
            int height,
            float r,
            float g,
            float b,
            float a
    ) {
        BufferBuilder builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        builder.addVertex(matrix, 0.0F, height, 0.0F).setColor(r, g, b, a);
        builder.addVertex(matrix, width, height, 0.0F).setColor(r, g, b, a);
        builder.addVertex(matrix, width, 0.0F, 0.0F).setColor(r, g, b, a);
        builder.addVertex(matrix, 0.0F, 0.0F, 0.0F).setColor(r, g, b, a);
        BufferUploader.drawWithShader(builder.buildOrThrow());
    }

    // ==================== 镜头微震 & FOV 压迫收放 ====================

    public static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (ACTIVE_PULSES.isEmpty() || !LiziClientConfig.isCameraShakeAndFovEnabled()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }

        float partialTick = (float) event.getPartialTick();
        Vec3 camPos = event.getCamera().getPosition();
        float totalShake = 0.0F;
        float phase = 0.0F;

        for (CinematicPulse pulse : ACTIVE_PULSES) {
            double dist = camPos.distanceTo(pulse.center);
            if (dist >= MAX_EFFECT_RANGE) {
                continue;
            }
            float distFactor = (float) Mth.clamp(1.0D - dist / MAX_EFFECT_RANGE, 0.0D, 1.0D);
            float t = pulse.ageTicks + partialTick;
            float dt = t - (pulse.collapseTicks + 1.5F);
            if (dt >= 0.0F && dt < 16.0F) {
                float decay = 1.0F - dt / 16.0F;
                float amp = 3.2F * distFactor * decay * decay;
                totalShake = Math.max(totalShake, amp);
                phase = dt * 3.8F;
            } else if (t >= pulse.collapseTicks - 8.0F && t < pulse.collapseTicks) {
                // 坍缩最后几刻极轻微高频颤动
                float p = (t - (pulse.collapseTicks - 8.0F)) / 8.0F;
                totalShake = Math.max(totalShake, 0.45F * distFactor * p * p);
                phase = t * 5.2F;
            }
        }

        if (totalShake > 0.01F) {
            float shakeYaw = Mth.sin(phase * 1.37F) * totalShake * 0.75F;
            float shakePitch = Mth.cos(phase * 1.83F) * totalShake * 0.65F;
            float shakeRoll = Mth.sin(phase * 2.41F) * totalShake * 1.1F;
            event.setYaw(event.getYaw() + shakeYaw);
            event.setPitch(event.getPitch() + shakePitch);
            event.setRoll(event.getRoll() + shakeRoll);
        }
    }

    public static void onComputeFov(ViewportEvent.ComputeFov event) {
        if (ACTIVE_PULSES.isEmpty() || !LiziClientConfig.isCameraShakeAndFovEnabled()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }

        float partialTick = (float) event.getPartialTick();
        Vec3 camPos = event.getCamera().getPosition();
        double fovDelta = 0.0D;

        for (CinematicPulse pulse : ACTIVE_PULSES) {
            double dist = camPos.distanceTo(pulse.center);
            if (dist >= MAX_EFFECT_RANGE) {
                continue;
            }
            double distFactor = Mth.clamp(1.0D - dist / MAX_EFFECT_RANGE, 0.0D, 1.0D);
            double t = pulse.ageTicks + partialTick;

            if (t < pulse.collapseTicks) {
                // 坍缩末段 10 刻：视野轻微向内收紧，营造光线被吸入的压迫感
                double window = Math.min(10.0D, pulse.collapseTicks);
                double start = pulse.collapseTicks - window;
                if (t >= start) {
                    double p = (t - start) / window;
                    fovDelta -= 4.2D * distFactor * p * p;
                }
            } else {
                // 爆发瞬间视野猛张后快速弹性回弹
                double dt = t - pulse.collapseTicks;
                if (dt >= 1.5D && dt < 14.0D) {
                    double q = (dt - 1.5D) / 12.5D;
                    double snap = (1.0D - q) * (1.0D - q);
                    fovDelta += 6.5D * distFactor * snap;
                }
            }
        }

        if (Math.abs(fovDelta) > 0.01D) {
            event.setFOV(Mth.clamp(event.getFOV() + fovDelta, 30.0D, 130.0D));
        }
    }

    private static final class CinematicPulse {
        final Vec3 center;
        final int collapseTicks;
        final int totalTicks;
        int ageTicks = 0;

        CinematicPulse(Vec3 center, int collapseTicks, int totalTicks) {
            this.center = center;
            this.collapseTicks = collapseTicks;
            this.totalTicks = totalTicks;
        }
    }
}
