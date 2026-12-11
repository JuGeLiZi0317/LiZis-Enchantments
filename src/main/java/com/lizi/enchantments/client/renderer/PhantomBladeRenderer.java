package com.lizi.enchantments.client.renderer;

import com.lizi.enchantments.client.util.SwordTextureColorExtractor;
import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.entity.PhantomBladeEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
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
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * 剑仙诀虚影飞剑渲染器：渲染真实剑模型 + 剑纹理主题色可配置发光拖影。
 */
@OnlyIn(Dist.CLIENT)
public final class PhantomBladeRenderer extends EntityRenderer<PhantomBladeEntity> {
    private final ItemRenderer itemRenderer;

    public PhantomBladeRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.itemRenderer = context.getItemRenderer();
    }

    @Override
    public void render(
            PhantomBladeEntity entity,
            float entityYaw,
            float partialTicks,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight
    ) {
        ItemStack displayStack = entity.getDisplayStack();
        if (displayStack.isEmpty()) {
            return;
        }

        // 1. 先绘制剑纹理主题色发光拖影（世界空间偏移）
        int themeRgb = SwordTextureColorExtractor.getThemeRgb(displayStack);
        Vec3 lerpedPos = new Vec3(
                Mth.lerp(partialTicks, entity.xo, entity.getX()),
                Mth.lerp(partialTicks, entity.yo, entity.getY()),
                Mth.lerp(partialTicks, entity.zo, entity.getZ())
        );
        float trailHalfWidth = entity.isStriking() ? 0.22F : 0.14F;
        SwordTrailRenderer.renderTrail(
                entity.clientTrailPositions,
                lerpedPos,
                poseStack,
                buffer,
                themeRgb,
                trailHalfWidth,
                LiziEnchantmentsConfig.SWORD_ARRAY_TRAIL_LENGTH.get(),
                (float) LiziEnchantmentsConfig.SWORD_ARRAY_TRAIL_BRIGHTNESS.get().doubleValue()
        );

        // 2. 渲染真实剑模型（剑尖顺着飞行方向，突刺时微幅自旋）
        poseStack.pushPose();
        poseStack.translate(0.0D, 0.25D, 0.0D);

        float yaw = Mth.lerp(partialTicks, entity.yRotO, entity.getYRot());
        float pitch = Mth.lerp(partialTicks, entity.xRotO, entity.getXRot());
        poseStack.mulPose(Axis.YP.rotationDegrees(yaw - 90.0F));
        poseStack.mulPose(Axis.ZP.rotationDegrees(pitch - 45.0F));
        if (entity.isStriking()) {
            float roll = (entity.tickCount + partialTicks) * 32.0F;
            poseStack.mulPose(Axis.XP.rotationDegrees(roll));
        }

        poseStack.scale(1.15F, 1.15F, 1.15F);
        // 虚影飞剑略带自发光，暗处依然清晰可见
        this.itemRenderer.renderStatic(
                displayStack,
                ItemDisplayContext.FIXED,
                LightTexture.FULL_BRIGHT,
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
    public ResourceLocation getTextureLocation(PhantomBladeEntity entity) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}
