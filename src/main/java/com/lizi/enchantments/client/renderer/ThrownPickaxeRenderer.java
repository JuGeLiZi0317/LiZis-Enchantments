package com.lizi.enchantments.client.renderer;

import com.lizi.enchantments.entity.ThrownPickaxeEntity;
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
 * 投掷镐实体渲染器：使用 ItemRenderer.renderStatic 渲染真实镐模型，飞行时绕侧轴高速竖向旋转。
 */
@OnlyIn(Dist.CLIENT)
public final class ThrownPickaxeRenderer extends EntityRenderer<ThrownPickaxeEntity> {
    private final ItemRenderer itemRenderer;

    public ThrownPickaxeRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.itemRenderer = context.getItemRenderer();
    }

    @Override
    public void render(
            ThrownPickaxeEntity entity,
            float entityYaw,
            float partialTicks,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight
    ) {
        ItemStack pickaxeStack = entity.getPickaxeStack();
        if (pickaxeStack.isEmpty()) {
            return;
        }

        poseStack.pushPose();
        float yaw = Mth.lerp(partialTicks, entity.yRotO, entity.getYRot());
        float pitch = Mth.lerp(partialTicks, entity.xRotO, entity.getXRot());
        poseStack.mulPose(Axis.YP.rotationDegrees(yaw - 90.0F));
        poseStack.mulPose(Axis.ZP.rotationDegrees(pitch));

        // 沿飞行前进方向做高速竖向翻转（类似飞斧/回旋镐）
        float spinSpeed = entity.isReturning() ? 58.0F : 46.0F;
        float spinAngle = -(entity.tickCount + partialTicks) * spinSpeed;
        poseStack.mulPose(Axis.ZP.rotationDegrees(spinAngle));

        poseStack.scale(1.15F, 1.15F, 1.15F);
        this.itemRenderer.renderStatic(
                pickaxeStack,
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
    public ResourceLocation getTextureLocation(ThrownPickaxeEntity entity) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}
