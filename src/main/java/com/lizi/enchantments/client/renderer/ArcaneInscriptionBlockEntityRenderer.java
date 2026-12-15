package com.lizi.enchantments.client.renderer;

import com.lizi.enchantments.block.entity.ArcaneInscriptionBlockEntity;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Matrix4f;

/**
 * 秘传铭刻台方块实体悬浮渲染器（仅 {@code Dist.CLIENT}）。
 * <p>
 * 当槽位 0 非空时：
 * <ol>
 *     <li>在台面上方约 {@code 1.15} 格处平滑自转并轻微上下浮动渲染该物品；</li>
 *     <li>在悬浮物品下方绘制一圈轻量的双层星辉发光符文环与星芒节点，结束后严格恢复所有 OpenGL 状态。</li>
 * </ol>
 */
@OnlyIn(Dist.CLIENT)
public final class ArcaneInscriptionBlockEntityRenderer
        implements BlockEntityRenderer<ArcaneInscriptionBlockEntity> {
    private static final float FLOAT_BASE_Y = 1.15F;
    private static final float RUNE_RING_Y = 0.785F;

    private final ItemRenderer itemRenderer;

    public ArcaneInscriptionBlockEntityRenderer(BlockEntityRendererProvider.Context context) {
        this.itemRenderer = context.getItemRenderer();
    }

    @Override
    public void render(
            ArcaneInscriptionBlockEntity blockEntity,
            float partialTick,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight,
            int packedOverlay
    ) {
        ItemStack stack = blockEntity.getTargetItem();
        if (stack.isEmpty()) {
            return;
        }
        Level level = blockEntity.getLevel();
        if (level == null) {
            return;
        }

        float time = (level.getGameTime() & 0xFFFF) + partialTick;
        float bob = Mth.sin(time * 0.085F) * 0.045F;

        // 1. 悬浮物品（台面上方约 1.15 格，平滑自转 + 呼吸上下浮动）
        poseStack.pushPose();
        poseStack.translate(0.5D, FLOAT_BASE_Y + bob, 0.5D);
        poseStack.mulPose(Axis.YP.rotationDegrees(time * 2.2F));
        poseStack.scale(1.05F, 1.05F, 1.05F);
        this.itemRenderer.renderStatic(
                stack,
                ItemDisplayContext.GROUND,
                packedLight,
                OverlayTexture.NO_OVERLAY,
                poseStack,
                bufferSource,
                level,
                0
        );
        poseStack.popPose();

        // 2. 悬浮物品下方的轻量星辉发光符文环（严格隔离与恢复 OpenGL 状态）
        renderArcaneRuneRing(poseStack, time, stack.isEnchanted());
    }

    private static void renderArcaneRuneRing(PoseStack poseStack, float time, boolean enchanted) {
        poseStack.pushPose();
        poseStack.translate(0.5D, RUNE_RING_Y, 0.5D);

        float pulse = 0.75F + 0.25F * Mth.sin(time * 0.12F);
        // 已附魔物品呈现更明亮的青金双色星辉，未附魔呈现温和冰蓝微光
        float outerR = enchanted ? 0.36F : 0.32F;
        float innerR = enchanted ? 0.24F : 0.21F;

        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        try {
            // 外环：青辉慢转
            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(time * 1.4F));
            Matrix4f outerMat = poseStack.last().pose();
            drawFlatRing(outerMat, outerR, 0.022F, 32, 0.38F, 0.90F, 1.00F, 0.52F * pulse);
            drawRuneNodes(outerMat, outerR, 8, 0.026F, 0.72F, 0.97F, 1.00F, 0.75F * pulse);
            poseStack.popPose();

            // 内环：烫金逆转
            poseStack.pushPose();
            poseStack.translate(0.0D, 0.012D, 0.0D);
            poseStack.mulPose(Axis.YP.rotationDegrees(-time * 2.1F));
            Matrix4f innerMat = poseStack.last().pose();
            float goldAlpha = (enchanted ? 0.58F : 0.36F) * pulse;
            drawFlatRing(innerMat, innerR, 0.016F, 24, 1.00F, 0.85F, 0.42F, goldAlpha);
            poseStack.popPose();
        } finally {
            RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
            RenderSystem.defaultBlendFunc();
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.disableBlend();
        }

        poseStack.popPose();
    }

    private static void drawFlatRing(
            Matrix4f mat,
            float radius,
            float halfWidth,
            int segments,
            float r,
            float g,
            float b,
            float a
    ) {
        float rOut = radius + halfWidth;
        float rIn = Math.max(0.01F, radius - halfWidth);
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i <= segments; i++) {
            float angle = (float) (i * (Math.PI * 2.0D / segments));
            float cos = Mth.cos(angle);
            float sin = Mth.sin(angle);
            bb.addVertex(mat, cos * rOut, 0.0F, sin * rOut).setColor(r, g, b, a);
            bb.addVertex(mat, cos * rIn, 0.0F, sin * rIn).setColor(r, g, b, a * 0.45F);
        }
        BufferUploader.drawWithShader(bb.buildOrThrow());
    }

    private static void drawRuneNodes(
            Matrix4f mat,
            float radius,
            int count,
            float size,
            float r,
            float g,
            float b,
            float a
    ) {
        BufferBuilder bb = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < count; i++) {
            float angle = (float) (i * (Math.PI * 2.0D / count));
            float cx = Mth.cos(angle) * radius;
            float cz = Mth.sin(angle) * radius;
            bb.addVertex(mat, cx, 0.004F, cz - size).setColor(r, g, b, a);
            bb.addVertex(mat, cx + size, 0.004F, cz).setColor(r, g, b, a);
            bb.addVertex(mat, cx, 0.004F, cz + size).setColor(r, g, b, a);
            bb.addVertex(mat, cx - size, 0.004F, cz).setColor(r, g, b, a);
        }
        BufferUploader.drawWithShader(bb.buildOrThrow());
    }
}
