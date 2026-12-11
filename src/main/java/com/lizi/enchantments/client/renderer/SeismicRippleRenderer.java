package com.lizi.enchantments.client.renderer;

import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.event.level.LevelEvent;

/**
 * 「天降震荡 (seismic_slam)」同心圆地面方块涟漪纯客户端渲染器。
 * 绝不修改或破坏任何真实世界方块，仅在客户端记录轻量视觉条目，
 * 在 AFTER_ENTITIES 渲染阶段按正弦弹起曲线与轻微向外倾角绘制震起的地面方块。
 */
@OnlyIn(Dist.CLIENT)
public final class SeismicRippleRenderer {
    private static final int MAX_ACTIVE_ENTRIES = 640;
    private static final int DEFAULT_DURATION_TICKS = 10;
    private static final int[] SURFACE_Y_OFFSETS = {1, 0, -1};

    private static final List<RippleEntry> ACTIVE_ENTRIES = new ArrayList<>();

    private SeismicRippleRenderer() {
    }

    public static void clear() {
        ACTIVE_ENTRIES.clear();
    }

    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            ACTIVE_ENTRIES.clear();
        }
    }

    /**
     * 供「翻江倒海 (earth_wave)」复用：对服务端指定的一排地表方块触发即时拱起波浪，形成直线推进地面浪涌。
     */
    public static void triggerWaveRow(List<BlockPos> blocks, float dirX, float dirZ, float peakHeight) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || blocks.isEmpty() || peakHeight <= 0.0F) {
            return;
        }

        float tiltX = dirZ * 10.0F;
        float tiltZ = -dirX * 10.0F;
        for (BlockPos pos : blocks) {
            BlockState state = level.getBlockState(pos);
            if (state.isAir()
                    || !state.getFluidState().isEmpty()
                    || state.hasBlockEntity()
                    || state.getCollisionShape(level, pos).isEmpty()) {
                continue;
            }
            if (ACTIVE_ENTRIES.size() >= MAX_ACTIVE_ENTRIES) {
                ACTIVE_ENTRIES.remove(0);
            }
            ACTIVE_ENTRIES.add(new RippleEntry(
                    pos.immutable(),
                    state,
                    0,
                    9,
                    peakHeight,
                    tiltX,
                    tiltZ
            ));
        }
    }

    /**
     * 收到服务端 S2C SeismicRipplePayload 后，在客户端扫描落点附近地表实心方块并生成按距离递增延迟的涟漪条目。
     */
    public static void triggerRipple(BlockPos center, float radius) {
        if (!LiziEnchantmentsConfig.SEISMIC_SLAM_ENABLE_BLOCK_RIPPLE_EFFECT.get()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || radius <= 0.0F) {
            return;
        }

        int maxR = Mth.clamp(Mth.ceil(radius), 1, 12);
        for (int dx = -maxR; dx <= maxR; dx++) {
            for (int dz = -maxR; dz <= maxR; dz++) {
                double dist = Math.hypot(dx, dz);
                if (dist > radius + 0.35D) {
                    continue;
                }

                // 在 y+1 / y / y-1 中自上而下寻找暴露在地表的实心方块（排除空气、流体与 BlockEntity）
                for (int dy : SURFACE_Y_OFFSETS) {
                    BlockPos pos = center.offset(dx, dy, dz);
                    BlockState state = level.getBlockState(pos);
                    if (state.isAir()
                            || !state.getFluidState().isEmpty()
                            || state.hasBlockEntity()
                            || state.getCollisionShape(level, pos).isEmpty()) {
                        continue;
                    }
                    BlockState above = level.getBlockState(pos.above());
                    if (!above.getCollisionShape(level, pos.above()).isEmpty()) {
                        continue;
                    }

                    int delayTicks = (int) Math.round(dist * 2.0D);
                    float normDist = (float) Mth.clamp(dist / Math.max(0.5D, radius), 0.0D, 1.0D);
                    float peakHeight = Mth.lerp(normDist, 0.45F, 0.20F);

                    float tiltX = 0.0F;
                    float tiltZ = 0.0F;
                    if (dist > 0.05D) {
                        float nx = (float) (dx / dist);
                        float nz = (float) (dz / dist);
                        float tiltDeg = Mth.lerp(normDist, 11.0F, 5.0F);
                        // 沿径向向外微倾，模拟冲击波掀翻地表波浪感
                        tiltX = nz * tiltDeg;
                        tiltZ = -nx * tiltDeg;
                    }

                    if (ACTIVE_ENTRIES.size() >= MAX_ACTIVE_ENTRIES) {
                        ACTIVE_ENTRIES.remove(0);
                    }
                    ACTIVE_ENTRIES.add(new RippleEntry(
                            pos.immutable(),
                            state,
                            delayTicks,
                            DEFAULT_DURATION_TICKS,
                            peakHeight,
                            tiltX,
                            tiltZ
                    ));
                    break;
                }
            }
        }
    }

    public static void onClientTickPost(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            ACTIVE_ENTRIES.clear();
            return;
        }
        if (mc.isPaused() || ACTIVE_ENTRIES.isEmpty()) {
            return;
        }

        Iterator<RippleEntry> it = ACTIVE_ENTRIES.iterator();
        while (it.hasNext()) {
            RippleEntry entry = it.next();
            if (entry.delayTicks > 0) {
                entry.delayTicks--;
            } else {
                entry.ageTicks++;
                if (entry.ageTicks >= entry.durationTicks) {
                    it.remove();
                }
            }
        }
    }

    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || ACTIVE_ENTRIES.isEmpty()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return;
        }

        PoseStack poseStack = event.getPoseStack();
        Vec3 camPos = event.getCamera().getPosition();
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        BlockRenderDispatcher blockRenderer = mc.getBlockRenderer();
        MultiBufferSource.BufferSource bufferSource = mc.renderBuffers().bufferSource();

        boolean renderedAny = false;
        for (RippleEntry entry : ACTIVE_ENTRIES) {
            if (entry.delayTicks > 0) {
                continue;
            }
            float progress = Mth.clamp((entry.ageTicks + partialTick) / (float) entry.durationTicks, 0.0F, 1.0F);
            float wave = Mth.sin(progress * Mth.PI);
            if (wave <= 0.001F) {
                continue;
            }

            float offsetY = wave * entry.peakHeight;
            // 原位置被真实实心方块占据，取上方一格光照以避免震起方块发黑
            int packedLight = LevelRenderer.getLightColor(level, entry.pos.above());

            poseStack.pushPose();
            poseStack.translate(
                    entry.pos.getX() - camPos.x,
                    entry.pos.getY() + offsetY - camPos.y,
                    entry.pos.getZ() - camPos.z
            );
            poseStack.translate(0.5D, 0.5D, 0.5D);
            if (entry.tiltX != 0.0F) {
                poseStack.mulPose(Axis.XP.rotationDegrees(entry.tiltX * wave));
            }
            if (entry.tiltZ != 0.0F) {
                poseStack.mulPose(Axis.ZP.rotationDegrees(entry.tiltZ * wave));
            }
            poseStack.translate(-0.5D, -0.5D, -0.5D);

            blockRenderer.renderSingleBlock(
                    entry.state,
                    poseStack,
                    bufferSource,
                    packedLight,
                    OverlayTexture.NO_OVERLAY,
                    ModelData.EMPTY,
                    null
            );
            poseStack.popPose();
            renderedAny = true;
        }

        if (renderedAny) {
            bufferSource.endBatch();
        }
    }

    private static final class RippleEntry {
        final BlockPos pos;
        final BlockState state;
        int delayTicks;
        int ageTicks = 0;
        final int durationTicks;
        final float peakHeight;
        final float tiltX;
        final float tiltZ;

        RippleEntry(
                BlockPos pos,
                BlockState state,
                int delayTicks,
                int durationTicks,
                float peakHeight,
                float tiltX,
                float tiltZ
        ) {
            this.pos = pos;
            this.state = state;
            this.delayTicks = delayTicks;
            this.durationTicks = durationTicks;
            this.peakHeight = peakHeight;
            this.tiltX = tiltX;
            this.tiltZ = tiltZ;
        }
    }
}
