package com.lizi.enchantments.mixin.client;

import com.lizi.enchantments.client.animation.BedrockAnimationData;
import com.lizi.enchantments.client.animation.ClientPlayerAnimationManager;
import com.lizi.enchantments.client.animation.ClientPlayerAnimationManager.BoneSample;
import com.lizi.enchantments.client.animation.ClientPlayerAnimationManager.SampledPose;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 纯客户端 ItemInHandLayer Mixin（仅在 {@code lizi_enchantments.mixins.json} 的 {@code "client"} 段注册）。
 * <p>
 * 在手持物品渲染器完成手臂末端变换后、调用 {@code itemInHandRenderer.renderItem(...)} 之前，
 * 采样当前活跃动画中的 {@code right_item} / {@code left_item} 虚拟骨骼，
 * 将其位移（像素 {@code / 16.0F}，Y 轴取反）与 ZYX 旋转按动画权重平滑叠加至 {@link PoseStack}，
 * 并自动遵循左手主手镜像规则。
 */
@OnlyIn(Dist.CLIENT)
@Mixin(ItemInHandLayer.class)
public abstract class ItemInHandLayerMixin {

    @Inject(
            method = "renderArmWithItem",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"
            )
    )
    private void liziEnchantments$applyItemBoneTransform(
            LivingEntity livingEntity,
            ItemStack itemStack,
            ItemDisplayContext displayContext,
            HumanoidArm arm,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight,
            CallbackInfo ci
    ) {
        if (!(livingEntity instanceof AbstractClientPlayer player)) {
            return;
        }
        SampledPose pose = ClientPlayerAnimationManager.INSTANCE.samplePose(player);
        if (pose == null) {
            return;
        }
        float w = pose.globalWeight();
        if (w <= 1.0E-4F) {
            return;
        }

        boolean mirrorLeft = player.getMainArm() == HumanoidArm.LEFT;
        // 右手主手：RIGHT -> right_item, LEFT -> left_item；左手主手自动互换并镜像
        boolean useRightItemTrack = mirrorLeft ? (arm == HumanoidArm.LEFT) : (arm == HumanoidArm.RIGHT);
        String boneName = useRightItemTrack
                ? BedrockAnimationData.BONE_RIGHT_ITEM
                : BedrockAnimationData.BONE_LEFT_ITEM;

        BoneSample sample = pose.get(boneName);
        if (!sample.hasAny()) {
            return;
        }

        float posX = (mirrorLeft ? -sample.posXPx() : sample.posXPx()) * w;
        float posY = -sample.posYPx() * w;
        float posZ = sample.posZPx() * w;

        float rotX = sample.rotXRad() * w;
        float rotY = (mirrorLeft ? -sample.rotYRad() : sample.rotYRad()) * w;
        float rotZ = (mirrorLeft ? -sample.rotZRad() : sample.rotZRad()) * w;

        if (sample.hasPosition()) {
            poseStack.translate(posX / 16.0F, posY / 16.0F, posZ / 16.0F);
        }
        if (sample.hasRotation()) {
            poseStack.mulPose(new Quaternionf().rotationZYX(rotZ, rotY, rotX));
        }
    }
}
