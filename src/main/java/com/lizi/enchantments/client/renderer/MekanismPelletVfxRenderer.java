package com.lizi.enchantments.client.renderer;

import com.lizi.enchantments.client.AntimatterCinematicController;
import com.lizi.enchantments.compat.MekanismCompat;
import com.lizi.enchantments.config.LiziClientConfig;
import com.lizi.enchantments.network.AntimatterEraseVfxPayload;
import com.lizi.enchantments.network.MekanismPelletVfxPayload;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.joml.Matrix4f;

/**
 * Mekanism 核素球（钚球 / 钋球 / 反物质球）专属程序化 3D 光效几何渲染器（纯客户端）。
 * 100% 全光影兼容、零外部贴图与 mekanism.* 类依赖：
 * - 钚球：双层切伦科夫青蓝球壳 + 中子环 + 撞击链式裂变闪电弧
 * - 钋球：翡翠绿 α 螺旋光带 + 落点旋转三叶放射警示几何阵与上升电离光柱
 * - 反物质球（四段式高对比冷色调演出）：
 *   1) 坍缩内吸：纯黑奇点核（debugQuads）+ 纯白事件视界边 + 18 道向心吸入光丝 + 冷青/深紫潘宁阱三环加速收缩
 *   2) 打击帧留白：配合 AntimatterCinematicController 全屏真反色（黑底白影）的极亮白点
 *   3) 纯能几何爆发：纯白内核 + 切伦科夫青白/深紫高对比球壳 + 3 道倾斜扁平几何冲击波环 + 3 对 180° 严格对称锐利 γ 射线光束
 *   4) 洁净余波：零浓烟，仅残留缓缓上升的微弱电离光尘，并渲染实体化光擦除与光滑球形空洞的炽白发光切面
 */
@OnlyIn(Dist.CLIENT)
public final class MekanismPelletVfxRenderer {
    private static final int MAX_ACTIVE_VFX = 24;
    private static final int MAX_ERASE_VFX = 16;
    private static final float ANTIMATTER_POST_COLLAPSE_TICKS = 74.0F;

    // 3 对严格背向对称（180°）的 γ 射线主轴方向向量（正反物质湮灭产生背向双光子）
    private static final Vec3[] SYMMETRIC_GAMMA_AXES = {
            new Vec3(0.82D, 0.36D, 0.44D).normalize(),
            new Vec3(-0.48D, 0.62D, 0.62D).normalize(),
            new Vec3(0.24D, -0.52D, 0.82D).normalize()
    };

    private static final List<ActiveVfx> ACTIVE_VFX = new ArrayList<>();
    private static final List<ActiveEraseVfx> ACTIVE_ERASES = new ArrayList<>();

    private MekanismPelletVfxRenderer() {
    }

    public static void clear() {
        ACTIVE_VFX.clear();
        ACTIVE_ERASES.clear();
    }

    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            ACTIVE_VFX.clear();
            ACTIVE_ERASES.clear();
        }
    }

    public static void spawnVfx(MekanismPelletVfxPayload payload) {
        if (ACTIVE_VFX.size() >= MAX_ACTIVE_VFX) {
            ACTIVE_VFX.remove(0);
        }
        Vec3 center = new Vec3(payload.x(), payload.y(), payload.z());
        int duration = Math.max(1, payload.durationTicks());
        ACTIVE_VFX.add(new ActiveVfx(
                payload.effectType(),
                center,
                payload.radius(),
                duration,
                payload.chainTargets()
        ));

        // 同步触发反物质全屏真反色打击帧、镜头震动/FOV 与真空死寂音效抽空控制器
        if (payload.effectType() == MekanismPelletVfxPayload.TYPE_ANTIMATTER_ANNIHILATION) {
            int collapseTicks = Math.max(5, Math.round(duration - ANTIMATTER_POST_COLLAPSE_TICKS));
            float timeScale = LiziClientConfig.getVisualDurationScale();
            // 坍缩阶段与服务端严格同步，爆发与余波阶段按 visualDurationScale 平滑拉长实现内置慢镜观赏
            int scaledPost = Math.max(12, Math.round(ANTIMATTER_POST_COLLAPSE_TICKS * timeScale));
            ACTIVE_VFX.set(ACTIVE_VFX.size() - 1, new ActiveVfx(
                    payload.effectType(),
                    center,
                    payload.radius(),
                    collapseTicks + scaledPost,
                    collapseTicks,
                    timeScale,
                    payload.chainTargets()
            ));
            AntimatterCinematicController.trigger(center, collapseTicks);
        }
    }

    public static void spawnEraseVfx(AntimatterEraseVfxPayload payload) {
        if (ACTIVE_ERASES.size() >= MAX_ERASE_VFX) {
            ACTIVE_ERASES.remove(0);
        }
        float timeScale = LiziClientConfig.getVisualDurationScale();
        ACTIVE_ERASES.add(new ActiveEraseVfx(
                new Vec3(payload.centerX(), payload.centerY(), payload.centerZ()),
                payload.erasedEntities(),
                payload.craterShellBlocks(),
                Math.max(16, Math.round(36 * timeScale)),
                timeScale
        ));
    }

    public static void onClientTickPost(ClientTickEvent.Post event) {
        if (ACTIVE_VFX.isEmpty() && ACTIVE_ERASES.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused()) {
            return;
        }
        Iterator<ActiveVfx> it = ACTIVE_VFX.iterator();
        while (it.hasNext()) {
            ActiveVfx vfx = it.next();
            vfx.ageTicks++;
            if (vfx.ageTicks >= vfx.durationTicks) {
                it.remove();
            }
        }
        Iterator<ActiveEraseVfx> eraseIt = ACTIVE_ERASES.iterator();
        while (eraseIt.hasNext()) {
            ActiveEraseVfx erase = eraseIt.next();
            erase.ageTicks++;
            if (erase.ageTicks >= erase.durationTicks) {
                eraseIt.remove();
            }
        }
    }

    // ==================== 飞行中 3D 约束光环（供 ThrownItemPayloadRenderer 调用） ====================

    public static void renderInFlightAura(
            ItemStack stack,
            float age,
            PoseStack poseStack,
            MultiBufferSource buffer
    ) {
        boolean isPlutonium = MekanismCompat.isPlutoniumPellet(stack);
        boolean isPolonium = !isPlutonium && MekanismCompat.isPoloniumPellet(stack);
        boolean isAntimatter = !isPlutonium && !isPolonium && MekanismCompat.isAntimatterPellet(stack);
        if (!isPlutonium && !isPolonium && !isAntimatter) {
            return;
        }

        VertexConsumer vc = buffer.getBuffer(RenderType.lightning());
        poseStack.pushPose();
        if (isPlutonium) {
            // 青蓝切伦科夫核心球壳 + 2 条正交中子轨道环
            float pulse = 1.0F + 0.1F * Mth.sin(age * 0.55F);
            drawEnergySphere(vc, poseStack.last().pose(), 0.28F * pulse, 8, 12, 0.15F, 0.85F, 1.0F, 0.34F);
            drawEnergySphere(vc, poseStack.last().pose(), 0.42F * pulse, 8, 12, 0.05F, 0.52F, 0.95F, 0.18F);

            poseStack.pushPose();
            poseStack.mulPose(Axis.XP.rotationDegrees(age * 16.0F));
            poseStack.mulPose(Axis.ZP.rotationDegrees(35.0F));
            drawRibbonRing(vc, poseStack.last().pose(), 0.44F, 0.52F, 24, 0.35F, 0.95F, 1.0F, 0.58F, 0.12F);
            poseStack.popPose();

            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(-age * 20.0F));
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
            drawRibbonRing(vc, poseStack.last().pose(), 0.38F, 0.45F, 24, 0.15F, 0.72F, 1.0F, 0.48F, 0.10F);
            poseStack.popPose();
        } else if (isPolonium) {
            // 翡翠绿 α 电离核芯 + 3 条倾斜高速螺旋光带
            float pulse = 1.0F + 0.12F * Mth.sin(age * 0.7F);
            drawEnergySphere(vc, poseStack.last().pose(), 0.26F * pulse, 8, 12, 0.35F, 1.0F, 0.55F, 0.36F);
            for (int i = 0; i < 3; i++) {
                poseStack.pushPose();
                poseStack.mulPose(Axis.YP.rotationDegrees(i * 60.0F + age * 18.0F));
                poseStack.mulPose(Axis.XP.rotationDegrees(58.0F));
                drawRibbonRing(vc, poseStack.last().pose(), 0.36F, 0.44F, 22, 0.25F, 1.0F, 0.48F, 0.52F, 0.08F);
                poseStack.popPose();
            }
        } else {
            // 反物质球飞行形态：纯黑奇点核（debugQuads）+ 纯白/电光青白/深紫潘宁阱三轴陀螺约束环
            float pulse = 1.0F + 0.12F * Mth.sin(age * 0.45F);
            VertexConsumer darkVc = buffer.getBuffer(RenderType.debugQuads());
            drawEnergySphere(darkVc, poseStack.last().pose(), 0.21F * pulse, 8, 12, 0.01F, 0.0F, 0.04F, 0.94F);
            vc = buffer.getBuffer(RenderType.lightning());
            drawEnergySphere(vc, poseStack.last().pose(), 0.28F * pulse, 8, 12, 0.85F, 0.96F, 1.0F, 0.40F);
            drawEnergySphere(vc, poseStack.last().pose(), 0.40F * pulse, 8, 12, 0.32F, 0.42F, 1.0F, 0.20F);

            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(age * 14.0F));
            poseStack.mulPose(Axis.XP.rotationDegrees(22.0F));
            drawRibbonRing(vc, poseStack.last().pose(), 0.48F, 0.56F, 28, 0.55F, 0.92F, 1.0F, 0.72F, 0.12F);
            poseStack.popPose();

            poseStack.pushPose();
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F + age * 19.0F));
            poseStack.mulPose(Axis.ZP.rotationDegrees(age * 11.0F));
            drawRibbonRing(vc, poseStack.last().pose(), 0.42F, 0.49F, 28, 0.58F, 0.22F, 1.0F, 0.62F, 0.10F);
            poseStack.popPose();

            poseStack.pushPose();
            poseStack.mulPose(Axis.ZP.rotationDegrees(60.0F - age * 23.0F));
            poseStack.mulPose(Axis.YP.rotationDegrees(age * 15.0F));
            drawRibbonRing(vc, poseStack.last().pose(), 0.35F, 0.41F, 24, 0.96F, 0.98F, 1.0F, 0.58F, 0.08F);
            poseStack.popPose();
        }
        poseStack.popPose();
    }

    // ==================== 世界阶段 3D 爆发与领域渲染 ====================

    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES
                || (ACTIVE_VFX.isEmpty() && ACTIVE_ERASES.isEmpty())) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }

        Vec3 camPos = event.getCamera().getPosition();
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(true);
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource bufferSource = mc.renderBuffers().bufferSource();

        // 第一遍：先绘制纯黑奇点核等非叠加遮罩几何（debugQuads），形成黑核白边强视觉反差
        boolean drewDark = false;
        for (ActiveVfx vfx : ACTIVE_VFX) {
            if (vfx.effectType != MekanismPelletVfxPayload.TYPE_ANTIMATTER_ANNIHILATION) {
                continue;
            }
            float t = vfx.ageTicks + partialTick;
            if (t >= vfx.durationTicks) {
                continue;
            }
            poseStack.pushPose();
            poseStack.translate(vfx.center.x - camPos.x, vfx.center.y - camPos.y, vfx.center.z - camPos.z);
            if (renderAntimatterDarkCore(bufferSource.getBuffer(RenderType.debugQuads()), poseStack, vfx, t)) {
                drewDark = true;
            }
            poseStack.popPose();
        }
        if (drewDark) {
            bufferSource.endBatch(RenderType.debugQuads());
        }

        // 第二遍：绘制全部高能电离叠加发光几何（RenderType.lightning()）
        VertexConsumer vc = bufferSource.getBuffer(RenderType.lightning());
        for (ActiveVfx vfx : ACTIVE_VFX) {
            float t = vfx.ageTicks + partialTick;
            if (t >= vfx.durationTicks) {
                continue;
            }
            poseStack.pushPose();
            poseStack.translate(vfx.center.x - camPos.x, vfx.center.y - camPos.y, vfx.center.z - camPos.z);

            switch (vfx.effectType) {
                case MekanismPelletVfxPayload.TYPE_PLUTONIUM_FLASH ->
                        renderPlutoniumFlash(vc, poseStack, vfx, t);
                case MekanismPelletVfxPayload.TYPE_POLONIUM_DECAY_ZONE ->
                        renderPoloniumDecayZone(vc, poseStack, vfx, t);
                case MekanismPelletVfxPayload.TYPE_ANTIMATTER_ANNIHILATION ->
                        renderAntimatterAnnihilation(vc, poseStack, vfx, t);
                default -> {
                }
            }
            poseStack.popPose();
        }

        // 第三遍：实体蓝白电离化光擦除 & 光滑球形气化空洞炽白切面发光
        for (ActiveEraseVfx erase : ACTIVE_ERASES) {
            float t = erase.ageTicks + partialTick;
            if (t >= erase.durationTicks) {
                continue;
            }
            if (LiziClientConfig.isEntityEraseVfxEnabled()
                    && !erase.erasedEntities.isEmpty()
                    && t < 16.0F * erase.timeScale) {
                renderEntityDissolveErase(vc, poseStack, camPos, erase, t / erase.timeScale);
            }
            if (LiziClientConfig.isVaporizedShellGlowEnabled() && !erase.craterShellBlocks.isEmpty()) {
                renderVaporizedShellGlow(vc, poseStack, camPos, erase, t);
            }
        }
        bufferSource.endBatch(RenderType.lightning());
    }

    /**
     * 钚球：切伦科夫临界闪光球 + 水平辐射冲击环 + 链式裂变闪电弧。
     */
    private static void renderPlutoniumFlash(VertexConsumer vc, PoseStack poseStack, ActiveVfx vfx, float t) {
        float p = Mth.clamp(t / vfx.durationTicks, 0.0F, 1.0F);
        float ease = 1.0F - (1.0F - p) * (1.0F - p) * (1.0F - p);
        float fade = (1.0F - p) * (1.0F - p * 0.35F);

        // 内核白青闪光 + 外层电离切伦科夫蓝球
        float innerR = Mth.lerp(ease, 0.3F, vfx.radius * 0.55F);
        float outerR = Mth.lerp(ease, 0.6F, vfx.radius * 1.15F);
        drawEnergySphere(vc, poseStack.last().pose(), innerR, 12, 18, 0.78F, 0.98F, 1.0F, 0.62F * fade);
        drawEnergySphere(vc, poseStack.last().pose(), outerR, 14, 20, 0.08F, 0.68F, 1.0F, 0.38F * fade);

        // 水平切伦科夫冲击波环 + 倾斜中子环
        float ringOuter = Mth.lerp(ease, 0.5F, vfx.radius * 1.38F);
        float ringInner = Math.max(0.1F, ringOuter - 0.85F * fade);
        drawRibbonRing(vc, poseStack.last().pose(), ringInner, ringOuter, 36, 0.22F, 0.92F, 1.0F, 0.75F * fade, 0.05F);

        poseStack.pushPose();
        poseStack.mulPose(Axis.XP.rotationDegrees(32.0F));
        poseStack.mulPose(Axis.YP.rotationDegrees(t * 14.0F));
        drawRibbonRing(vc, poseStack.last().pose(), ringInner * 0.82F, ringOuter * 0.88F, 32, 0.1F, 0.62F, 1.0F, 0.55F * fade, 0.04F);
        poseStack.popPose();

        // 中子链式裂变闪电弧（从中心连向最多 3 个次级目标）
        if (p < 0.75F && !vfx.chainTargets.isEmpty()) {
            float arcFade = Mth.clamp(1.0F - p / 0.75F, 0.0F, 1.0F);
            int seed = (int) (t * 0.5F);
            Matrix4f pose = poseStack.last().pose();
            for (int i = 0; i < vfx.chainTargets.size(); i++) {
                Vec3 relTarget = vfx.chainTargets.get(i).subtract(vfx.center);
                drawJaggedArc(vc, pose, Vec3.ZERO, relTarget, 0.13F * arcFade, 9, seed + i * 31, 0.12F, 0.82F, 1.0F, 0.75F * arcFade);
                drawJaggedArc(vc, pose, Vec3.ZERO, relTarget, 0.05F * arcFade, 9, seed + i * 31, 0.88F, 0.99F, 1.0F, 0.92F * arcFade);
            }
        }
    }

    /**
     * 钋球：旋转三叶放射警示几何法阵 + 上升翠绿电离光柱 + 周期热衰变脉动波纹。
     */
    private static void renderPoloniumDecayZone(VertexConsumer vc, PoseStack poseStack, ActiveVfx vfx, float t) {
        float fadeIn = Mth.clamp(t / 6.0F, 0.0F, 1.0F);
        float fadeOut = Mth.clamp((vfx.durationTicks - t) / 18.0F, 0.0F, 1.0F);
        float alphaScale = fadeIn * fadeOut;
        float radius = vfx.radius;

        // 1) 贴地旋转三叶辐射警示几何阵
        poseStack.pushPose();
        poseStack.translate(0.0D, 0.06D, 0.0D);
        poseStack.mulPose(Axis.YP.rotationDegrees(t * 2.4F));
        drawTrefoilRadiationSigil(vc, poseStack.last().pose(), radius, 0.22F, 1.0F, 0.45F, 0.48F * alphaScale);
        poseStack.popPose();

        // 2) 外圈反向旋转的警戒环
        poseStack.pushPose();
        poseStack.translate(0.0D, 0.12D, 0.0D);
        poseStack.mulPose(Axis.YP.rotationDegrees(-t * 3.8F));
        drawRibbonRing(vc, poseStack.last().pose(), radius * 0.92F, radius * 1.02F, 40, 0.45F, 1.0F, 0.62F, 0.62F * alphaScale, 0.08F);
        poseStack.popPose();

        // 3) 每 20 Tick 周期向外扩散的热衰变波纹
        float pulseCycle = (t % 20.0F) / 20.0F;
        float pulseR = Mth.lerp(pulseCycle, 0.4F, radius * 1.08F);
        float pulseAlpha = (1.0F - pulseCycle) * 0.55F * alphaScale;
        poseStack.pushPose();
        poseStack.translate(0.0D, 0.18D + pulseCycle * 0.45D, 0.0D);
        drawRibbonRing(vc, poseStack.last().pose(), Math.max(0.1F, pulseR - 0.35F), pulseR, 32, 0.55F, 1.0F, 0.4F, pulseAlpha, 0.04F);
        poseStack.popPose();

        // 4) 柔和上升的翡翠绿电离光柱与脉动高热核心
        float breathe = 0.85F + 0.15F * Mth.sin(t * 0.35F);
        drawEnergyPillar(vc, poseStack.last().pose(), radius * 0.42F, radius * 0.22F, 3.4F * breathe, 20,
                0.2F, 0.98F, 0.48F, 0.24F * alphaScale, 0.02F);
        drawEnergySphere(vc, poseStack.last().pose(), 0.42F * breathe, 10, 14, 0.68F, 1.0F, 0.72F, 0.46F * alphaScale);
    }

    /**
     * 反物质纯黑奇点核（非叠加 debugQuads）：坍缩阶段制造极深黑洞内核，爆发初始 5 刻保留瞬间黑边反差。
     */
    private static boolean renderAntimatterDarkCore(VertexConsumer darkVc, PoseStack poseStack, ActiveVfx vfx, float t) {
        float collapseDuration = vfx.collapseTicks > 0
                ? vfx.collapseTicks
                : Math.max(5.0F, vfx.durationTicks - ANTIMATTER_POST_COLLAPSE_TICKS);
        if (t < collapseDuration) {
            float p = Mth.clamp(t / collapseDuration, 0.0F, 1.0F);
            float darkR = Mth.lerp(p * p, 1.05F, 0.14F);
            drawEnergySphere(darkVc, poseStack.last().pose(), darkR, 12, 16, 0.01F, 0.0F, 0.03F, 0.96F);
            return true;
        }
        float dt = (t - collapseDuration) / Math.max(0.5F, vfx.timeScale);
        if (dt >= 0.0F && dt < 6.0F) {
            float q = dt / 6.0F;
            float blackFlashR = Mth.lerp(q, 0.35F, Math.max(2.2F, vfx.radius * 0.25F));
            float alpha = (1.0F - q) * 0.85F;
            drawEnergySphere(darkVc, poseStack.last().pose(), blackFlashR, 12, 16, 0.01F, 0.0F, 0.03F, alpha);
            return true;
        }
        return false;
    }

    /**
     * 反物质球四段式电影级演出（冷色调高对比 · 零火药浓烟）：
     * 1) 坍缩与内吸（0..collapse）：18 道向心吸入光丝 + 纯白事件视界边 + 潘宁阱三环加速收缩
     * 2) 打击帧留白（collapse..collapse+2）：压缩至极限的炽白奇点（同步全屏真反色）
     * 3) 高能几何爆发（collapse+2..collapse+34）：纯白核 + 电光青白/深紫高对比球壳 + 3 道倾斜扁平几何光环 + 3 对 180° 严格对称锐利 γ 射线光束
     * 4) 洁净余波（collapse+34..end）：零黑烟，仅缓慢上升的微弱电离光尘与柔和消散光环
     */
    private static void renderAntimatterAnnihilation(VertexConsumer vc, PoseStack poseStack, ActiveVfx vfx, float t) {
        float collapseDuration = vfx.collapseTicks > 0
                ? vfx.collapseTicks
                : Math.max(5.0F, vfx.durationTicks - ANTIMATTER_POST_COLLAPSE_TICKS);
        float timeScale = Math.max(0.5F, vfx.timeScale);
        Matrix4f basePose = poseStack.last().pose();

        // ===== 阶段 1：坍缩与内吸 =====
        if (t < collapseDuration) {
            float p = Mth.clamp(t / collapseDuration, 0.0F, 1.0F);
            float accel = 1.0F + 5.2F * p * p;
            float coreR = Mth.lerp(p * p, 1.15F, 0.18F) + 0.04F * Mth.sin(t * 2.4F);

            // 紧贴纯黑奇点核外的极亮纯白事件视界边 + 冷电光青蓝外晕
            drawEnergySphere(vc, basePose, coreR, 12, 16, 0.96F, 0.99F, 1.0F, 0.62F + 0.35F * p);
            drawEnergySphere(vc, basePose, coreR * 1.35F, 12, 16, 0.28F, 0.72F, 1.0F, 0.28F + 0.25F * p);

            // 18 道向心疾驰的吸入光丝（仿佛光线与空气全部被抽进中心白点）
            for (int i = 0; i < 18; i++) {
                float cycle = ((p * 2.4F + i * 0.173F) % 1.0F);
                float outerDist = Mth.lerp(cycle, 6.4F, 0.22F);
                float innerDist = Math.max(0.12F, outerDist - (1.4F * (1.0F - cycle * 0.55F)));
                Vec3 dir = fibonacciSphereDirection(i, 18);
                Vec3 pStart = dir.scale(outerDist);
                Vec3 pEnd = dir.scale(innerDist);
                float streakAlpha = Mth.sin(cycle * Mth.PI) * (0.45F + 0.5F * p);
                drawStraightBeam(vc, basePose, pStart, pEnd, 0.045F * (1.0F - cycle * 0.4F),
                        0.78F, 0.96F, 1.0F, streakAlpha);
            }

            // 3 道冷青白/深紫潘宁阱电磁约束环高速收缩
            float trapScale = Mth.lerp(p, 2.7F, 0.42F);
            float spin = t * 8.5F * accel;

            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(spin));
            poseStack.mulPose(Axis.XP.rotationDegrees(25.0F + p * 45.0F));
            drawRibbonRing(vc, poseStack.last().pose(), trapScale * 0.86F, trapScale, 36, 0.42F, 0.92F, 1.0F, 0.85F, 0.10F);
            poseStack.popPose();

            poseStack.pushPose();
            poseStack.mulPose(Axis.XP.rotationDegrees(90.0F - spin * 1.15F));
            poseStack.mulPose(Axis.ZP.rotationDegrees(spin * 0.42F));
            drawRibbonRing(vc, poseStack.last().pose(), trapScale * 0.74F, trapScale * 0.88F, 36, 0.55F, 0.24F, 1.0F, 0.76F, 0.10F);
            poseStack.popPose();

            poseStack.pushPose();
            poseStack.mulPose(Axis.ZP.rotationDegrees(60.0F + spin * 1.4F));
            poseStack.mulPose(Axis.YP.rotationDegrees(-spin * 0.65F));
            drawRibbonRing(vc, poseStack.last().pose(), trapScale * 0.62F, trapScale * 0.74F, 32, 0.98F, 0.99F, 1.0F, 0.72F, 0.08F);
            poseStack.popPose();
            return;
        }

        // ===== 阶段 2：打击帧留白（2 Tick 临界极亮白点，同步全屏真反色） =====
        float postT = t - collapseDuration;
        if (postT < 2.0F) {
            float k = postT / 2.0F;
            float pinR = Mth.lerp(k, 0.18F, 0.95F);
            drawEnergySphere(vc, basePose, pinR, 12, 16, 1.0F, 1.0F, 1.0F, 0.98F);
            // 极短的对称 γ 预触发闪线
            for (Vec3 axis : SYMMETRIC_GAMMA_AXES) {
                float len = Mth.lerp(k, 1.5F, vfx.radius * 0.9F);
                drawStraightBeam(vc, basePose, axis.scale(-len), axis.scale(len), 0.06F, 1.0F, 1.0F, 1.0F, 0.95F);
            }
            return;
        }

        // ===== 阶段 3：纯能几何爆发（按 visualDurationScale 平滑展开，无火球无浓烟） =====
        float burstT = (postT - 2.0F) / timeScale;
        if (burstT < 32.0F) {
            float q = Mth.clamp(burstT / 32.0F, 0.0F, 1.0F);
            float ease = 1.0F - (1.0F - q) * (1.0F - q) * (1.0F - q);
            float fade = (1.0F - q) * (1.0F - q * 0.35F);

            // 冷色调高对比三层嵌套球体：纯白高能核心 → 切伦科夫电光青白 → 深紫电离外晕
            float whiteR = Mth.lerp(ease, 0.45F, vfx.radius * 0.56F);
            float cyanR = Mth.lerp(ease, 0.85F, vfx.radius * 0.88F);
            float violetR = Mth.lerp(ease, 1.25F, vfx.radius * 1.12F);

            drawEnergySphere(vc, basePose, whiteR, 14, 20, 0.98F, 0.99F, 1.0F, 0.82F * fade);
            drawEnergySphere(vc, basePose, cyanR, 16, 24, 0.25F, 0.88F, 1.0F, 0.48F * fade);
            drawEnergySphere(vc, basePose, violetR, 16, 24, 0.42F, 0.16F, 0.98F, 0.28F * fade);

            // 3 道不同倾角、干净利落的扁平几何冲击波光环（0° / +34° / -28°）
            float waveOuter = Mth.lerp(ease, 0.9F, vfx.radius * 1.48F);
            float waveInner = Math.max(0.15F, waveOuter - 1.35F * fade);
            drawRibbonRing(vc, basePose, waveInner, waveOuter, 48, 0.85F, 0.97F, 1.0F, 0.90F * fade, 0.04F);

            poseStack.pushPose();
            poseStack.mulPose(Axis.XP.rotationDegrees(34.0F));
            poseStack.mulPose(Axis.YP.rotationDegrees(burstT * 4.5F));
            drawRibbonRing(vc, poseStack.last().pose(), waveInner * 0.88F, waveOuter * 0.95F, 44, 0.28F, 0.88F, 1.0F, 0.72F * fade, 0.03F);
            poseStack.popPose();

            poseStack.pushPose();
            poseStack.mulPose(Axis.ZP.rotationDegrees(-28.0F));
            poseStack.mulPose(Axis.YP.rotationDegrees(-burstT * 5.2F));
            drawRibbonRing(vc, poseStack.last().pose(), waveInner * 0.78F, waveOuter * 0.86F, 40, 0.56F, 0.25F, 1.0F, 0.64F * fade, 0.03F);
            poseStack.popPose();

            // 3 对严格 180° 背向对称的锐利高能 γ 射线光束（呼应正负电子湮灭双光子射出）
            float rayFade = Mth.clamp(1.0F - q * 1.12F, 0.0F, 1.0F);
            if (rayFade > 0.01F) {
                float rayLen = Mth.lerp(ease, 2.0F, vfx.radius * 2.15F);
                float outerHalfW = 0.22F * rayFade;
                float coreHalfW = 0.08F * rayFade;
                for (Vec3 axis : SYMMETRIC_GAMMA_AXES) {
                    Vec3 negEnd = axis.scale(-rayLen);
                    Vec3 posEnd = axis.scale(rayLen);
                    drawStraightBeam(vc, basePose, negEnd, posEnd, outerHalfW, 0.26F, 0.85F, 1.0F, 0.58F * rayFade);
                    drawStraightBeam(vc, basePose, negEnd, posEnd, coreHalfW, 1.0F, 1.0F, 1.0F, 0.92F * rayFade);
                }

                // 竖直高能电离主轴光柱（冷青白核 + 深紫边缘，迅速收束）
                float beamR = 0.25F + 1.15F * rayFade * rayFade;
                poseStack.pushPose();
                poseStack.translate(0.0D, -2.0D, 0.0D);
                drawEnergyPillar(vc, poseStack.last().pose(), beamR, beamR * 0.45F, 26.0F, 20,
                        0.32F, 0.72F, 1.0F, 0.48F * rayFade, 0.03F);
                drawEnergyPillar(vc, poseStack.last().pose(), beamR * 0.38F, beamR * 0.16F, 26.0F, 16,
                        0.98F, 0.99F, 1.0F, 0.78F * rayFade, 0.06F);
                poseStack.popPose();
            }
            return;
        }

        // ===== 阶段 4：洁净余波（40 Tick，零浓烟，仅微弱电离光尘缓慢升腾） =====
        float afterT = burstT - 32.0F;
        float r = Mth.clamp(afterT / 40.0F, 0.0F, 1.0F);
        float dustFade = (1.0F - r) * (1.0F - r);
        if (dustFade > 0.01F) {
            // 逐渐消散的微弱空间电离残环
            float calmR = vfx.radius * (0.65F + 0.15F * r);
            drawRibbonRing(vc, basePose, Math.max(0.2F, calmR - 0.35F), calmR, 32,
                    0.35F, 0.82F, 1.0F, 0.18F * dustFade, 0.01F);

            // 24 粒缓缓向上飘散的蓝白电离光尘
            for (int i = 0; i < 24; i++) {
                float angle = i * 2.39996F; // 黄金角均匀分布
                float dist = vfx.radius * 0.78F * Mth.sqrt((i + 0.5F) / 24.0F);
                float driftY = -0.6F + (i % 5) * 0.35F + r * (1.6F + (i % 3) * 0.45F);
                float mx = Mth.cos(angle) * dist;
                float mz = Mth.sin(angle) * dist;
                Vec3 p0 = new Vec3(mx, driftY, mz);
                Vec3 p1 = new Vec3(mx, driftY + 0.22F, mz);
                drawStraightBeam(vc, basePose, p0, p1, 0.045F * dustFade, 0.62F, 0.92F, 1.0F, 0.65F * dustFade);
            }
        }
    }

    /**
     * 目标“化光擦除”特效：被反物质击杀的实体跳过歪倒红闪与白烟，从接触点方向向外扩散蓝白电离光片瞬间擦除。
     */
    private static void renderEntityDissolveErase(
            VertexConsumer vc,
            PoseStack poseStack,
            Vec3 camPos,
            ActiveEraseVfx erase,
            float t
    ) {
        float p = Mth.clamp(t / 16.0F, 0.0F, 1.0F);
        float fade = (1.0F - p) * (1.0F - p * 0.3F);

        for (int idx = 0; idx < erase.erasedEntities.size(); idx++) {
            AntimatterEraseVfxPayload.ErasedEntityBox box = erase.erasedEntities.get(idx);
            Vec3 entityCenter = new Vec3(box.x(), box.y() + box.height() * 0.5D, box.z());
            Vec3 awayDir = entityCenter.subtract(erase.center);
            awayDir = awayDir.lengthSqr() > 1.0E-4D ? awayDir.normalize() : new Vec3(0.0D, 1.0D, 0.0D);

            poseStack.pushPose();
            poseStack.translate(box.x() - camPos.x, box.y() - camPos.y, box.z() - camPos.z);
            Matrix4f pose = poseStack.last().pose();

            // 1) 迅速向上收缩蒸发的蓝白电离轮廓光柱
            float shellR = Math.max(0.18F, box.width() * 0.55F) * (1.0F - p * 0.78F);
            float shellH = Math.max(0.5F, box.height()) * (1.0F + p * 0.45F);
            drawEnergyPillar(vc, pose, shellR, shellR * 0.35F, shellH, 12,
                    0.52F, 0.95F, 1.0F, 0.72F * fade, 0.12F * fade);

            // 2) 14 片沿远离湮灭中心方向扩散消散的炽白/电光蓝溶解微片
            for (int s = 0; s < 14; s++) {
                float a = s * 2.39996F + idx * 1.1F;
                float hFrac = (s + 0.5F) / 14.0F;
                float spread = (box.width() * 0.4F) + p * 1.35F;
                double sx = Mth.cos(a) * spread + awayDir.x * p * 0.85D;
                double sy = box.height() * hFrac + p * (0.45D + (s % 3) * 0.25D);
                double sz = Mth.sin(a) * spread + awayDir.z * p * 0.85D;
                Vec3 p0 = new Vec3(sx, sy, sz);
                Vec3 p1 = p0.add(awayDir.x * 0.22D, 0.18D, awayDir.z * 0.22D);
                drawStraightBeam(vc, pose, p0, p1, 0.065F * fade, 0.82F, 0.98F, 1.0F, 0.88F * fade);
            }
            poseStack.popPose();
        }
    }

    /**
     * 光滑球形气化空洞的短暂炽白切面光晕（36 Tick 冷却消散）。
     */
    private static void renderVaporizedShellGlow(
            VertexConsumer vc,
            PoseStack poseStack,
            Vec3 camPos,
            ActiveEraseVfx erase,
            float t
    ) {
        float p = Mth.clamp(t / erase.durationTicks, 0.0F, 1.0F);
        float glowAlpha = (1.0F - p) * (1.0F - p) * 0.46F;
        if (glowAlpha <= 0.008F) {
            return;
        }
        // 炽白逐渐冷却为切伦科夫淡蓝
        float r = Mth.lerp(p, 0.95F, 0.22F);
        float g = Mth.lerp(p, 0.98F, 0.78F);
        float b = 1.0F;

        poseStack.pushPose();
        poseStack.translate(-camPos.x, -camPos.y, -camPos.z);
        Matrix4f pose = poseStack.last().pose();

        for (BlockPos pos : erase.craterShellBlocks) {
            // 在每个切面方块朝向空洞球心的表面贴近绘制微膨炽白光框
            double bx = pos.getX() + 0.5D;
            double by = pos.getY() + 0.5D;
            double bz = pos.getZ() + 0.5D;
            Vec3 toCenter = erase.center.subtract(bx, by, bz);
            double ax = Math.abs(toCenter.x);
            double ay = Math.abs(toCenter.y);
            double az = Math.abs(toCenter.z);

            float minX = pos.getX() + 0.02F;
            float maxX = pos.getX() + 0.98F;
            float minY = pos.getY() + 0.02F;
            float maxY = pos.getY() + 0.98F;
            float minZ = pos.getZ() + 0.02F;
            float maxZ = pos.getZ() + 0.98F;

            if (ay >= ax && ay >= az) {
                float y = toCenter.y >= 0.0D ? pos.getY() + 1.005F : pos.getY() - 0.005F;
                emitFlatQuad(vc, pose, minX, y, minZ, maxX, y, minZ, maxX, y, maxZ, minX, y, maxZ, r, g, b, glowAlpha);
            } else if (ax >= az) {
                float x = toCenter.x >= 0.0D ? pos.getX() + 1.005F : pos.getX() - 0.005F;
                emitFlatQuad(vc, pose, x, minY, minZ, x, maxY, minZ, x, maxY, maxZ, x, minY, maxZ, r, g, b, glowAlpha);
            } else {
                float z = toCenter.z >= 0.0D ? pos.getZ() + 1.005F : pos.getZ() - 0.005F;
                emitFlatQuad(vc, pose, minX, minY, z, maxX, minY, z, maxX, maxY, z, minX, maxY, z, r, g, b, glowAlpha);
            }
        }
        poseStack.popPose();
    }

    private static void drawStraightBeam(
            VertexConsumer vc,
            Matrix4f pose,
            Vec3 start,
            Vec3 end,
            float halfWidth,
            float r,
            float g,
            float b,
            float alpha
    ) {
        if (halfWidth <= 0.001F || alpha <= 0.005F) {
            return;
        }
        Vec3 diff = end.subtract(start);
        if (diff.lengthSqr() < 1.0E-6D) {
            return;
        }
        Vec3 dir = diff.normalize();
        Vec3 upRef = Math.abs(dir.y) > 0.9D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 sideA = dir.cross(upRef).normalize();
        Vec3 sideB = dir.cross(sideA).normalize();
        emitArcQuad(vc, pose, start, end, sideA, halfWidth, r, g, b, alpha);
        emitArcQuad(vc, pose, start, end, sideB, halfWidth, r, g, b, alpha);
    }

    private static void emitFlatQuad(
            VertexConsumer vc,
            Matrix4f pose,
            float x0, float y0, float z0,
            float x1, float y1, float z1,
            float x2, float y2, float z2,
            float x3, float y3, float z3,
            float r, float g, float b, float a
    ) {
        vc.addVertex(pose, x0, y0, z0).setColor(r, g, b, a);
        vc.addVertex(pose, x1, y1, z1).setColor(r, g, b, a);
        vc.addVertex(pose, x2, y2, z2).setColor(r, g, b, a);
        vc.addVertex(pose, x3, y3, z3).setColor(r, g, b, a);

        vc.addVertex(pose, x0, y0, z0).setColor(r, g, b, a);
        vc.addVertex(pose, x3, y3, z3).setColor(r, g, b, a);
        vc.addVertex(pose, x2, y2, z2).setColor(r, g, b, a);
        vc.addVertex(pose, x1, y1, z1).setColor(r, g, b, a);
    }

    private static Vec3 fibonacciSphereDirection(int index, int total) {
        double y = 1.0D - ((index + 0.5D) / total) * 2.0D;
        double radiusAtY = Math.sqrt(Math.max(0.0D, 1.0D - y * y));
        double theta = index * 2.399963229728653D;
        return new Vec3(Math.cos(theta) * radiusAtY, y, Math.sin(theta) * radiusAtY);
    }

    // ==================== 程序化 3D 几何原语库 ====================

    private static void drawEnergySphere(
            VertexConsumer vc,
            Matrix4f pose,
            float radius,
            int latSteps,
            int lonSteps,
            float r,
            float g,
            float b,
            float alpha
    ) {
        if (radius <= 0.005F || alpha <= 0.005F) {
            return;
        }
        for (int lat = 0; lat < latSteps; lat++) {
            float theta0 = (float) Math.PI * lat / latSteps;
            float theta1 = (float) Math.PI * (lat + 1) / latSteps;
            float sin0 = Mth.sin(theta0);
            float cos0 = Mth.cos(theta0);
            float sin1 = Mth.sin(theta1);
            float cos1 = Mth.cos(theta1);

            for (int lon = 0; lon < lonSteps; lon++) {
                float phi0 = Mth.TWO_PI * lon / lonSteps;
                float phi1 = Mth.TWO_PI * (lon + 1) / lonSteps;
                float cPhi0 = Mth.cos(phi0);
                float sPhi0 = Mth.sin(phi0);
                float cPhi1 = Mth.cos(phi1);
                float sPhi1 = Mth.sin(phi1);

                float x00 = radius * sin0 * cPhi0;
                float y00 = radius * cos0;
                float z00 = radius * sin0 * sPhi0;

                float x01 = radius * sin0 * cPhi1;
                float y01 = radius * cos0;
                float z01 = radius * sin0 * sPhi1;

                float x11 = radius * sin1 * cPhi1;
                float y11 = radius * cos1;
                float z11 = radius * sin1 * sPhi1;

                float x10 = radius * sin1 * cPhi0;
                float y10 = radius * cos1;
                float z10 = radius * sin1 * sPhi0;

                vc.addVertex(pose, x00, y00, z00).setColor(r, g, b, alpha);
                vc.addVertex(pose, x10, y10, z10).setColor(r, g, b, alpha);
                vc.addVertex(pose, x11, y11, z11).setColor(r, g, b, alpha);
                vc.addVertex(pose, x01, y01, z01).setColor(r, g, b, alpha);
            }
        }
    }

    private static void drawRibbonRing(
            VertexConsumer vc,
            Matrix4f pose,
            float innerRadius,
            float outerRadius,
            int segments,
            float r,
            float g,
            float b,
            float innerAlpha,
            float outerAlpha
    ) {
        if (outerRadius <= innerRadius || (innerAlpha <= 0.005F && outerAlpha <= 0.005F)) {
            return;
        }
        for (int i = 0; i < segments; i++) {
            float a0 = Mth.TWO_PI * i / segments;
            float a1 = Mth.TWO_PI * (i + 1) / segments;
            float c0 = Mth.cos(a0);
            float s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1);
            float s1 = Mth.sin(a1);

            float ix0 = innerRadius * c0;
            float iz0 = innerRadius * s0;
            float ox0 = outerRadius * c0;
            float oz0 = outerRadius * s0;

            float ix1 = innerRadius * c1;
            float iz1 = innerRadius * s1;
            float ox1 = outerRadius * c1;
            float oz1 = outerRadius * s1;

            // 上表面
            vc.addVertex(pose, ix0, 0.0F, iz0).setColor(r, g, b, innerAlpha);
            vc.addVertex(pose, ox0, 0.0F, oz0).setColor(r, g, b, outerAlpha);
            vc.addVertex(pose, ox1, 0.0F, oz1).setColor(r, g, b, outerAlpha);
            vc.addVertex(pose, ix1, 0.0F, iz1).setColor(r, g, b, innerAlpha);

            // 下表面（确保仰视可见）
            vc.addVertex(pose, ix0, 0.0F, iz0).setColor(r, g, b, innerAlpha);
            vc.addVertex(pose, ix1, 0.0F, iz1).setColor(r, g, b, innerAlpha);
            vc.addVertex(pose, ox1, 0.0F, oz1).setColor(r, g, b, outerAlpha);
            vc.addVertex(pose, ox0, 0.0F, oz0).setColor(r, g, b, outerAlpha);
        }
    }

    /**
     * 三叶放射警示几何法阵（3 片间隔 120° 的 60° 扇叶 + 中心核心圆环）。
     */
    private static void drawTrefoilRadiationSigil(
            VertexConsumer vc,
            Matrix4f pose,
            float radius,
            float r,
            float g,
            float b,
            float alpha
    ) {
        if (alpha <= 0.005F) {
            return;
        }
        // 中心内核圆环
        drawRibbonRing(vc, pose, radius * 0.08F, radius * 0.22F, 24, 0.72F, 1.0F, 0.78F, alpha * 1.25F, alpha * 0.85F);

        // 三叶 60° 辐射扇叶
        float innerR = radius * 0.30F;
        float outerR = radius * 0.86F;
        int stepsPerBlade = 8;
        float bladeArc = Mth.TWO_PI / 6.0F; // 60°

        for (int blade = 0; blade < 3; blade++) {
            float startAngle = blade * (Mth.TWO_PI / 3.0F);
            for (int s = 0; s < stepsPerBlade; s++) {
                float a0 = startAngle + bladeArc * s / stepsPerBlade;
                float a1 = startAngle + bladeArc * (s + 1) / stepsPerBlade;
                float c0 = Mth.cos(a0);
                float s0 = Mth.sin(a0);
                float c1 = Mth.cos(a1);
                float s1 = Mth.sin(a1);

                float ix0 = innerR * c0;
                float iz0 = innerR * s0;
                float ox0 = outerR * c0;
                float oz0 = outerR * s0;
                float ix1 = innerR * c1;
                float iz1 = innerR * s1;
                float ox1 = outerR * c1;
                float oz1 = outerR * s1;

                vc.addVertex(pose, ix0, 0.0F, iz0).setColor(r, g, b, alpha);
                vc.addVertex(pose, ox0, 0.0F, oz0).setColor(r, g, b, alpha * 0.55F);
                vc.addVertex(pose, ox1, 0.0F, oz1).setColor(r, g, b, alpha * 0.55F);
                vc.addVertex(pose, ix1, 0.0F, iz1).setColor(r, g, b, alpha);

                vc.addVertex(pose, ix0, 0.0F, iz0).setColor(r, g, b, alpha);
                vc.addVertex(pose, ix1, 0.0F, iz1).setColor(r, g, b, alpha);
                vc.addVertex(pose, ox1, 0.0F, oz1).setColor(r, g, b, alpha * 0.55F);
                vc.addVertex(pose, ox0, 0.0F, oz0).setColor(r, g, b, alpha * 0.55F);
            }
        }
    }

    private static void drawEnergyPillar(
            VertexConsumer vc,
            Matrix4f pose,
            float bottomRadius,
            float topRadius,
            float height,
            int segments,
            float r,
            float g,
            float b,
            float bottomAlpha,
            float topAlpha
    ) {
        if (height <= 0.05F || (bottomAlpha <= 0.005F && topAlpha <= 0.005F)) {
            return;
        }
        for (int i = 0; i < segments; i++) {
            float a0 = Mth.TWO_PI * i / segments;
            float a1 = Mth.TWO_PI * (i + 1) / segments;
            float c0 = Mth.cos(a0);
            float s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1);
            float s1 = Mth.sin(a1);

            float bx0 = bottomRadius * c0;
            float bz0 = bottomRadius * s0;
            float bx1 = bottomRadius * c1;
            float bz1 = bottomRadius * s1;

            float tx0 = topRadius * c0;
            float tz0 = topRadius * s0;
            float tx1 = topRadius * c1;
            float tz1 = topRadius * s1;

            vc.addVertex(pose, bx0, 0.0F, bz0).setColor(r, g, b, bottomAlpha);
            vc.addVertex(pose, bx1, 0.0F, bz1).setColor(r, g, b, bottomAlpha);
            vc.addVertex(pose, tx1, height, tz1).setColor(r, g, b, topAlpha);
            vc.addVertex(pose, tx0, height, tz0).setColor(r, g, b, topAlpha);

            vc.addVertex(pose, bx0, 0.0F, bz0).setColor(r, g, b, bottomAlpha);
            vc.addVertex(pose, tx0, height, tz0).setColor(r, g, b, topAlpha);
            vc.addVertex(pose, tx1, height, tz1).setColor(r, g, b, topAlpha);
            vc.addVertex(pose, bx1, 0.0F, bz1).setColor(r, g, b, bottomAlpha);
        }
    }

    private static void drawJaggedArc(
            VertexConsumer vc,
            Matrix4f pose,
            Vec3 start,
            Vec3 end,
            float halfWidth,
            int segments,
            int seed,
            float r,
            float g,
            float b,
            float alpha
    ) {
        if (halfWidth <= 0.002F || alpha <= 0.005F) {
            return;
        }
        Vec3 diff = end.subtract(start);
        if (diff.lengthSqr() < 1.0E-5D) {
            return;
        }
        Vec3 dir = diff.normalize();
        Vec3 upRef = Math.abs(dir.y) > 0.9D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 sideA = dir.cross(upRef).normalize();
        Vec3 sideB = dir.cross(sideA).normalize();

        Vec3 prev = start;
        for (int i = 1; i <= segments; i++) {
            float frac = (float) i / segments;
            Vec3 next = start.lerp(end, frac);
            if (i < segments) {
                float jitterA = hashSigned(seed * 97 + i * 17) * 0.42F;
                float jitterB = hashSigned(seed * 131 + i * 29) * 0.42F;
                next = next.add(sideA.scale(jitterA)).add(sideB.scale(jitterB));
            }
            emitArcQuad(vc, pose, prev, next, sideA, halfWidth, r, g, b, alpha);
            emitArcQuad(vc, pose, prev, next, sideB, halfWidth, r, g, b, alpha);
            prev = next;
        }
    }

    private static void emitArcQuad(
            VertexConsumer vc,
            Matrix4f pose,
            Vec3 p0,
            Vec3 p1,
            Vec3 side,
            float w,
            float r,
            float g,
            float b,
            float alpha
    ) {
        float x0a = (float) (p0.x + side.x * w);
        float y0a = (float) (p0.y + side.y * w);
        float z0a = (float) (p0.z + side.z * w);

        float x0b = (float) (p0.x - side.x * w);
        float y0b = (float) (p0.y - side.y * w);
        float z0b = (float) (p0.z - side.z * w);

        float x1a = (float) (p1.x + side.x * w);
        float y1a = (float) (p1.y + side.y * w);
        float z1a = (float) (p1.z + side.z * w);

        float x1b = (float) (p1.x - side.x * w);
        float y1b = (float) (p1.y - side.y * w);
        float z1b = (float) (p1.z - side.z * w);

        vc.addVertex(pose, x0a, y0a, z0a).setColor(r, g, b, alpha);
        vc.addVertex(pose, x0b, y0b, z0b).setColor(r, g, b, alpha);
        vc.addVertex(pose, x1b, y1b, z1b).setColor(r, g, b, alpha);
        vc.addVertex(pose, x1a, y1a, z1a).setColor(r, g, b, alpha);

        vc.addVertex(pose, x0a, y0a, z0a).setColor(r, g, b, alpha);
        vc.addVertex(pose, x1a, y1a, z1a).setColor(r, g, b, alpha);
        vc.addVertex(pose, x1b, y1b, z1b).setColor(r, g, b, alpha);
        vc.addVertex(pose, x0b, y0b, z0b).setColor(r, g, b, alpha);
    }

    private static float hashSigned(int n) {
        int x = (n ^ 61) ^ (n >>> 16);
        x = x + (x << 3);
        x = x ^ (x >>> 4);
        x = x * 0x27d4eb2d;
        x = x ^ (x >>> 15);
        return ((x & 0xFFFF) / 32767.5F) - 1.0F;
    }

    private static final class ActiveVfx {
        final int effectType;
        final Vec3 center;
        final float radius;
        final int durationTicks;
        final int collapseTicks;
        final float timeScale;
        final List<Vec3> chainTargets;
        int ageTicks = 0;

        ActiveVfx(int effectType, Vec3 center, float radius, int durationTicks, List<Vec3> chainTargets) {
            this(effectType, center, radius, durationTicks, 0, 1.0F, chainTargets);
        }

        ActiveVfx(
                int effectType,
                Vec3 center,
                float radius,
                int durationTicks,
                int collapseTicks,
                float timeScale,
                List<Vec3> chainTargets
        ) {
            this.effectType = effectType;
            this.center = center;
            this.radius = radius;
            this.durationTicks = durationTicks;
            this.collapseTicks = collapseTicks;
            this.timeScale = timeScale;
            this.chainTargets = chainTargets;
        }
    }

    private static final class ActiveEraseVfx {
        final Vec3 center;
        final List<AntimatterEraseVfxPayload.ErasedEntityBox> erasedEntities;
        final List<BlockPos> craterShellBlocks;
        final int durationTicks;
        final float timeScale;
        int ageTicks = 0;

        ActiveEraseVfx(
                Vec3 center,
                List<AntimatterEraseVfxPayload.ErasedEntityBox> erasedEntities,
                List<BlockPos> craterShellBlocks,
                int durationTicks,
                float timeScale
        ) {
            this.center = center;
            this.erasedEntities = erasedEntities;
            this.craterShellBlocks = craterShellBlocks;
            this.durationTicks = durationTicks;
            this.timeScale = timeScale;
        }
    }
}
