package com.lizi.enchantments.client.renderer;

import com.lizi.enchantments.entity.ThrownBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.model.data.ModelData;

/**
 * 方块投射实体渲染器：使用 BlockRenderDispatcher.renderSingleBlock 渲染飞行中旋转的真实方块。
 */
@OnlyIn(Dist.CLIENT)
public final class ThrownBlockRenderer extends EntityRenderer<ThrownBlockEntity> {
    private final BlockRenderDispatcher blockRenderDispatcher;

    public ThrownBlockRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.blockRenderDispatcher = context.getBlockRenderDispatcher();
    }

    @Override
    public void render(
            ThrownBlockEntity entity,
            float entityYaw,
            float partialTicks,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight
    ) {
        BlockState state = entity.getBlockState();
        if (state.isAir()) {
            return;
        }

        poseStack.pushPose();
        poseStack.translate(0.0D, 0.375D, 0.0D);

        // 飞行过程中绕双轴平滑旋转
        float spin = (entity.tickCount + partialTicks) * 18.0F;
        poseStack.mulPose(Axis.YP.rotationDegrees(spin));
        poseStack.mulPose(Axis.XP.rotationDegrees(spin * 0.7F));

        poseStack.scale(0.85F, 0.85F, 0.85F);
        poseStack.translate(-0.5D, -0.5D, -0.5D);

        this.blockRenderDispatcher.renderSingleBlock(
                state,
                poseStack,
                buffer,
                packedLight,
                OverlayTexture.NO_OVERLAY,
                ModelData.EMPTY,
                null
        );
        poseStack.popPose();

        super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(ThrownBlockEntity entity) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}
