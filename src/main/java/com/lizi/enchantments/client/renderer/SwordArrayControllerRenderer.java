package com.lizi.enchantments.client.renderer;

import com.lizi.enchantments.client.util.SwordTextureColorExtractor;
import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.entity.SwordArrayControllerEntity;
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
 * 剑阵主控实体渲染器：
 * - DEPLOYING 与 RETURNING 阶段渲染真实剑飞行与主题色发光拖影。
 * - ACTIVE 阶段呈现竖立缓旋的剑阵核心光印；MERGING 阶段随合剑进度加速旋转并蓄能放大，呼应“万剑归一”。
 */
@OnlyIn(Dist.CLIENT)
public final class SwordArrayControllerRenderer extends EntityRenderer<SwordArrayControllerEntity> {
    private final ItemRenderer itemRenderer;

    public SwordArrayControllerRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.itemRenderer = context.getItemRenderer();
    }

    @Override
    public void render(
            SwordArrayControllerEntity entity,
            float entityYaw,
            float partialTicks,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight
    ) {
        ItemStack swordStack = entity.getDisplaySwordStack();
        if (swordStack.isEmpty()) {
            return;
        }

        int state = entity.getArrayState();
        int themeRgb = SwordTextureColorExtractor.getThemeRgb(swordStack);

        if (state == SwordArrayControllerEntity.STATE_DEPLOYING || state == SwordArrayControllerEntity.STATE_RETURNING) {
            Vec3 lerpedPos = new Vec3(
                    Mth.lerp(partialTicks, entity.xo, entity.getX()),
                    Mth.lerp(partialTicks, entity.yo, entity.getY()),
                    Mth.lerp(partialTicks, entity.zo, entity.getZ())
            );
            SwordTrailRenderer.renderTrail(
                    entity.clientTrailPositions,
                    lerpedPos,
                    poseStack,
                    buffer,
                    themeRgb,
                    0.22F,
                    LiziEnchantmentsConfig.SWORD_ARRAY_TRAIL_LENGTH.get(),
                    (float) LiziEnchantmentsConfig.SWORD_ARRAY_TRAIL_BRIGHTNESS.get().doubleValue()
            );

            poseStack.pushPose();
            poseStack.translate(0.0D, 0.3D, 0.0D);
            float yaw = Mth.lerp(partialTicks, entity.yRotO, entity.getYRot());
            float pitch = Mth.lerp(partialTicks, entity.xRotO, entity.getXRot());
            poseStack.mulPose(Axis.YP.rotationDegrees(yaw - 90.0F));
            poseStack.mulPose(Axis.ZP.rotationDegrees(pitch - 45.0F));
            poseStack.scale(1.2F, 1.2F, 1.2F);

            this.itemRenderer.renderStatic(
                    swordStack,
                    ItemDisplayContext.FIXED,
                    LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY,
                    poseStack,
                    buffer,
                    entity.level(),
                    entity.getId()
            );
            poseStack.popPose();
        } else {
            // 剑阵激活/合剑锚点：竖立缓旋的核心剑意，合剑阶段随进度加速聚灵放大
            poseStack.pushPose();
            float mergeProgress = state == SwordArrayControllerEntity.STATE_MERGING ? entity.getMergeProgress() : 0.0F;
            float bob = Mth.sin((entity.tickCount + partialTicks) * 0.12F) * (0.15F * (1.0F - mergeProgress * 0.6F));
            float spinDeg = (entity.tickCount + partialTicks) * 6.0F + mergeProgress * mergeProgress * 540.0F;
            float coreScale = 0.85F + 0.37F * mergeProgress * mergeProgress;
            poseStack.translate(0.0D, 0.45D + bob, 0.0D);
            poseStack.mulPose(Axis.YP.rotationDegrees(spinDeg));
            poseStack.mulPose(Axis.ZP.rotationDegrees(135.0F));
            poseStack.scale(coreScale, coreScale, coreScale);

            this.itemRenderer.renderStatic(
                    swordStack,
                    ItemDisplayContext.FIXED,
                    LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY,
                    poseStack,
                    buffer,
                    entity.level(),
                    entity.getId()
            );
            poseStack.popPose();
        }

        super.render(entity, entityYaw, partialTicks, poseStack, buffer, packedLight);
    }

    @Override
    public ResourceLocation getTextureLocation(SwordArrayControllerEntity entity) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}
