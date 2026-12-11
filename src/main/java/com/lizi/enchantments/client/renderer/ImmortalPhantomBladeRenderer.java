package com.lizi.enchantments.client.renderer;

import com.lizi.enchantments.client.util.SwordTextureColorExtractor;
import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.entity.ImmortalPhantomBladeEntity;
import com.lizi.enchantments.entity.ImmortalSwordControllerEntity;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * 剑仙诀随身幻影剑渲染器：
 * - ORBITING 阶段直接基于 owner.getPosition(partialTicks) 与平滑插值后的玩家实时视角偏航角计算槽位偏移，
 *   彻底根治服务端位置同步导致的卡顿滞后；剑身通过 ZP(slotAngleDeg - 45°) 严格校准为剑柄朝内、剑锋放射朝外。
 * - LAUNCHING / STRIKING / RETURNING 阶段剑尖指向飞行速度方向，并渲染剑纹理主题色可配置发光拖影。
 */
@OnlyIn(Dist.CLIENT)
public final class ImmortalPhantomBladeRenderer extends EntityRenderer<ImmortalPhantomBladeEntity> {
    private final ItemRenderer itemRenderer;

    public ImmortalPhantomBladeRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.itemRenderer = context.getItemRenderer();
    }

    @Override
    public void render(
            ImmortalPhantomBladeEntity entity,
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

        int state = entity.getBladeState();
        int themeRgb = SwordTextureColorExtractor.getThemeRgb(displayStack);
        float renderScale = (float) LiziEnchantmentsConfig.SWORD_IMMORTAL_BLADE_RENDER_SCALE.get().doubleValue();

        Vec3 entityLerpedPos = new Vec3(
                Mth.lerp(partialTicks, entity.xo, entity.getX()),
                Mth.lerp(partialTicks, entity.yo, entity.getY()),
                Mth.lerp(partialTicks, entity.zo, entity.getZ())
        );

        // 1. 渲染剑纹理主题色发光拖影（飞行状态）
        float trailWidth = (state == ImmortalPhantomBladeEntity.STATE_STRIKING ? 0.22F : 0.14F) * renderScale;
        SwordTrailRenderer.renderTrail(
                entity.clientTrailPositions,
                entityLerpedPos,
                poseStack,
                buffer,
                themeRgb,
                trailWidth,
                LiziEnchantmentsConfig.SWORD_IMMORTAL_TRAIL_LENGTH.get(),
                (float) LiziEnchantmentsConfig.SWORD_IMMORTAL_TRAIL_BRIGHTNESS.get().doubleValue()
        );

        // 2. 渲染剑身模型（统一应用 bladeRenderScale 缩放）
        poseStack.pushPose();

        if (state == ImmortalPhantomBladeEntity.STATE_ORBITING) {
            float viewYaw = Mth.rotLerp(partialTicks, entity.prevClientFanBodyYaw, entity.clientFanBodyYaw);
            int slotIndex = entity.getSlotIndex();
            int totalSlots = entity.getSlotTotal();
            float slotAngleDeg = ImmortalSwordControllerEntity.computeFanSlotAngleDegrees(slotIndex, totalSlots);

            // 客户端满帧实时绑定：直接根据 owner.getPosition(partialTicks) 计算槽位目标坐标并施加偏移量
            Entity ownerEntity = entity.getOwnerEntityId() >= 0 ? entity.level().getEntity(entity.getOwnerEntityId()) : null;
            if (ownerEntity instanceof Player owner) {
                Vec3 ownerPos = owner.getPosition(partialTicks);
                Vec3 desiredPos = ImmortalSwordControllerEntity.computeFanSlotPosition(
                        ownerPos,
                        owner.getBbHeight(),
                        viewYaw,
                        slotIndex,
                        totalSlots,
                        entity.tickCount + partialTicks
                );
                Vec3 offset = desiredPos.subtract(entityLerpedPos);
                poseStack.translate(offset.x, offset.y, offset.z);
            }

            // 玩家后脑勺竖直扇形放射阵校准：
            // 1) YP(-viewYaw) 将模型 XY 平面与玩家正后方竖直扇面对齐（本地 +Z = forward，-X = right，+Y = UP）；
            // 2) ItemDisplayContext.FIXED 下原版剑贴图经 180° Y 翻转后剑尖默认指向左上 (-√2/2, +√2/2)，
            //    因此 ZP(slotAngleDeg - 45°) 先将剑尖顺时针 45° 摆正至 +Y（剑柄朝下指圆心），再绕扇面法线偏转 slotAngleDeg，
            //    确保正中竖直指天、左右向外放射展开。
            poseStack.mulPose(Axis.YP.rotationDegrees(-viewYaw));
            poseStack.mulPose(Axis.ZP.rotationDegrees(slotAngleDeg - 45.0F));
        } else {
            poseStack.translate(0.0D, 0.25D, 0.0D);
            float yaw = Mth.lerp(partialTicks, entity.yRotO, entity.getYRot());
            float pitch = Mth.lerp(partialTicks, entity.xRotO, entity.getXRot());
            poseStack.mulPose(Axis.YP.rotationDegrees(yaw - 90.0F));
            poseStack.mulPose(Axis.ZP.rotationDegrees(pitch - 45.0F));
            if (state == ImmortalPhantomBladeEntity.STATE_STRIKING) {
                float roll = (entity.tickCount + partialTicks) * 34.0F;
                poseStack.mulPose(Axis.XP.rotationDegrees(roll));
            }
        }

        poseStack.scale(renderScale, renderScale, renderScale);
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
    public ResourceLocation getTextureLocation(ImmortalPhantomBladeEntity entity) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}
