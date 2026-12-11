package com.lizi.enchantments.client.renderer;

import com.lizi.enchantments.entity.ThrownSwordEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * 飞剑实体渲染器。
 * 直接调用 ItemRenderer.renderStatic 渲染真实剑物品模型，天然兼容原版与模组剑贴图及附魔光效，
 * 飞行过程中沿速度方向倾斜并伴随高速旋转。
 */
@OnlyIn(Dist.CLIENT)
public final class ThrownSwordRenderer extends EntityRenderer<ThrownSwordEntity> {
    private final ItemRenderer itemRenderer;

    public ThrownSwordRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.itemRenderer = context.getItemRenderer();
    }

    @Override
    public void render(
            ThrownSwordEntity entity,
            float entityYaw,
            float partialTicks,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight
    ) {
        ItemStack swordStack = entity.getSwordStack();
        if (swordStack.isEmpty()) {
            return;
        }

        poseStack.pushPose();
        // 沿飞行方向对齐偏航角与俯仰角
        float yaw = Mth.lerp(partialTicks, entity.yRotO, entity.getYRot());
        float pitch = Mth.lerp(partialTicks, entity.xRotO, entity.getXRot());
        poseStack.mulPose(Axis.YP.rotationDegrees(yaw - 90.0F));
        poseStack.mulPose(Axis.ZP.rotationDegrees(pitch));

        // 飞行与返还时绕刃面轴高速旋转，返还时转速更快
        float spinSpeed = entity.isReturning() ? 56.0F : 42.0F;
        float spinAngle = (entity.tickCount + partialTicks) * spinSpeed;
        poseStack.mulPose(Axis.ZP.rotationDegrees(spinAngle));

        poseStack.scale(1.15F, 1.15F, 1.15F);

        this.itemRenderer.renderStatic(
                swordStack,
                ItemDisplayContext.FIXED,
                packedLight,
                OverlayTexture.NO_OVERLAY,
                poseStack,
                buffer,
                entity.level(),
                entity.getId()
        );
        poseStack.popPose();

        super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(ThrownSwordEntity entity) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}
