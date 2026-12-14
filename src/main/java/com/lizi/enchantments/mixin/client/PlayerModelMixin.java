package com.lizi.enchantments.mixin.client;

import com.lizi.enchantments.client.animation.BedrockAnimationData;
import com.lizi.enchantments.client.animation.ClientPlayerAnimationManager;
import com.lizi.enchantments.client.animation.ClientPlayerAnimationManager.BoneSample;
import com.lizi.enchantments.client.animation.ClientPlayerAnimationManager.SampledPose;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 纯客户端 PlayerModel Mixin（仅在 {@code lizi_enchantments.mixins.json} 的 {@code "client"} 段注册）。
 * <p>
 * 注入 {@code PlayerModel#setupAnim} 尾部：
 * <ul>
 *     <li>还原 Blockbench 父子骨骼层级（{@code controller -> body -> (head, right_arm, left_arm)}），
 *     将 {@code body} 旋转中心视为腰部 {@code (0, 12, 0)} 并将倾身旋转与位移自动级联传递给头与双臂；</li>
 *     <li>叠加 {@code controller} 整体重心位移与旋转；受控腿部按权重平滑覆写原版走路摆腿；</li>
 *     <li>支持左手主手（{@link HumanoidArm#LEFT}）自动左右镜像；</li>
 *     <li>同步全部外层皮肤部件（{@code hat / jacket / rightSleeve / leftSleeve / rightPants / leftPants}）。</li>
 * </ul>
 */
@OnlyIn(Dist.CLIENT)
@Mixin(PlayerModel.class)
public abstract class PlayerModelMixin<T extends LivingEntity> extends HumanoidModel<T> {
    @Unique
    private static final float WAIST_PIVOT_Y = 12.0F;
    @Unique
    private static final float FEET_PIVOT_Y = 24.0F;
    /** 标记当前单例 PlayerModel 是否被骨骼动画改写过位置/旋转，下帧 setupAnim 入口强制 resetPose 防止累积错位与永久脏状态。 */
    @Unique
    private boolean liziEnchantments$poseDirty = false;

    @Shadow
    @Final
    public ModelPart leftSleeve;
    @Shadow
    @Final
    public ModelPart rightSleeve;
    @Shadow
    @Final
    public ModelPart leftPants;
    @Shadow
    @Final
    public ModelPart rightPants;
    @Shadow
    @Final
    public ModelPart jacket;

    protected PlayerModelMixin(ModelPart root) {
        super(root);
    }

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("HEAD"))
    private void liziEnchantments$resetPoseBeforeSetupAnim(
            T entity,
            float limbSwing,
            float limbSwingAmount,
            float ageInTicks,
            float netHeadYaw,
            float headPitch,
            CallbackInfo ci
    ) {
        if (!this.liziEnchantments$poseDirty) {
            return;
        }
        // 原版 HumanoidModel#setupAnim 不会重置 body.x/z/zRot、head.x/z/zRot、leg.x 等字段，
        // 必须在此处将全部 12 个部件恢复至初始 PartPose，彻底杜绝帧间累积漂移与动画结束后的永久变形。
        this.head.resetPose();
        this.hat.resetPose();
        this.body.resetPose();
        this.jacket.resetPose();
        this.rightArm.resetPose();
        this.rightSleeve.resetPose();
        this.leftArm.resetPose();
        this.leftSleeve.resetPose();
        this.rightLeg.resetPose();
        this.rightPants.resetPose();
        this.leftLeg.resetPose();
        this.leftPants.resetPose();
        this.liziEnchantments$poseDirty = false;
    }

    @Inject(method = "setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void liziEnchantments$applyBedrockPlayerAnimation(
            T entity,
            float limbSwing,
            float limbSwingAmount,
            float ageInTicks,
            float netHeadYaw,
            float headPitch,
            CallbackInfo ci
    ) {
        if (!(entity instanceof AbstractClientPlayer player)) {
            return;
        }
        // 跳过第一人称空手渲染（PlayerRenderer#renderHand 会以全 0 参数调用 setupAnim）
        if (ageInTicks == 0.0F && limbSwing == 0.0F && limbSwingAmount == 0.0F
                && netHeadYaw == 0.0F && headPitch == 0.0F) {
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

        this.liziEnchantments$poseDirty = true;
        boolean mirrorLeft = player.getMainArm() == HumanoidArm.LEFT;

        // 读取并按主手方向镜像全部骨骼采样
        BoneSample ctrlSample = liziEnchantments$getMirroredBone(pose, BedrockAnimationData.BONE_CONTROLLER, mirrorLeft);
        BoneSample bodySample = liziEnchantments$getMirroredBone(pose, BedrockAnimationData.BONE_BODY, mirrorLeft);
        BoneSample headSample = liziEnchantments$getMirroredBone(pose, BedrockAnimationData.BONE_HEAD, mirrorLeft);
        BoneSample rightArmSample = liziEnchantments$getMirroredBone(
                pose, mirrorLeft ? BedrockAnimationData.BONE_LEFT_ARM : BedrockAnimationData.BONE_RIGHT_ARM, mirrorLeft);
        BoneSample leftArmSample = liziEnchantments$getMirroredBone(
                pose, mirrorLeft ? BedrockAnimationData.BONE_RIGHT_ARM : BedrockAnimationData.BONE_LEFT_ARM, mirrorLeft);
        BoneSample rightLegSample = liziEnchantments$getMirroredBone(
                pose, mirrorLeft ? BedrockAnimationData.BONE_LEFT_LEG : BedrockAnimationData.BONE_RIGHT_LEG, mirrorLeft);
        BoneSample leftLegSample = liziEnchantments$getMirroredBone(
                pose, mirrorLeft ? BedrockAnimationData.BONE_RIGHT_LEG : BedrockAnimationData.BONE_LEFT_LEG, mirrorLeft);

        // 若处于潜行状态且动画驱动躯干，按权重平滑归位原版潜行偏移，确保肩颈与腰胯无错位裂缝
        if (this.crouching && (bodySample.hasRotation() || bodySample.hasPosition())) {
            this.body.y = Mth.lerp(w, this.body.y, this.body.getInitialPose().y);
            this.head.y = Mth.lerp(w, this.head.y, this.head.getInitialPose().y);
            this.rightArm.y = Mth.lerp(w, this.rightArm.y, this.rightArm.getInitialPose().y);
            this.leftArm.y = Mth.lerp(w, this.leftArm.y, this.leftArm.getInitialPose().y);
            this.rightLeg.y = Mth.lerp(w, this.rightLeg.y, this.rightLeg.getInitialPose().y);
            this.leftLeg.y = Mth.lerp(w, this.leftLeg.y, this.leftLeg.getInitialPose().y);
            this.rightLeg.z = Mth.lerp(w, this.rightLeg.z, this.rightLeg.getInitialPose().z);
            this.leftLeg.z = Mth.lerp(w, this.leftLeg.z, this.leftLeg.getInitialPose().z);
        }

        // 1. 计算 body 绕腰部支点 (0, 12, 0) 的旋转与位移（Bedrock +Y 向上 => MC -Y）
        Quaternionf qVanillaBody = liziEnchantments$partRotation(this.body);
        Quaternionf qBodyCascade = new Quaternionf();
        if (bodySample.hasRotation()) {
            Quaternionf qAnimBody = new Quaternionf().rotationZYX(
                    bodySample.rotZRad(), bodySample.rotYRad(), bodySample.rotXRad());
            Quaternionf qTargetBody = new Quaternionf(qVanillaBody).slerp(qAnimBody, w);
            // 级联旋转从单位四元数按权重平滑过渡至 qAnimBody，确保 w=0 时贴合原版（含潜行）、w=1 时严丝合缝
            qBodyCascade.slerp(qAnimBody, w);
            liziEnchantments$setPartRotation(this.body, qTargetBody);
        }

        Vector3f bodyTrans = new Vector3f(
                bodySample.posXPx() * w,
                -bodySample.posYPx() * w,
                bodySample.posZPx() * w
        );

        // 将 body 自身原支点 (0, 0, 0) 绕腰部 (0, 12, 0) 旋转补偿 + 叠加位移
        if (bodySample.hasRotation() || bodySample.hasPosition()) {
            Vector3f bodyFromWaist = new Vector3f(this.body.x, this.body.y - WAIST_PIVOT_Y, this.body.z);
            qBodyCascade.transform(bodyFromWaist);
            this.body.x = bodyFromWaist.x + bodyTrans.x;
            this.body.y = WAIST_PIVOT_Y + bodyFromWaist.y + bodyTrans.y;
            this.body.z = bodyFromWaist.z + bodyTrans.z;
        }

        // 2. 级联 body -> head / rightArm / leftArm（自动传递腰部倾身带来的肩颈位移与旋转）
        liziEnchantments$applyUpperChild(this.head, headSample, qBodyCascade, bodyTrans, w, false);
        liziEnchantments$applyUpperChild(this.rightArm, rightArmSample, qBodyCascade, bodyTrans, w, true);
        liziEnchantments$applyUpperChild(this.leftArm, leftArmSample, qBodyCascade, bodyTrans, w, true);

        // 3. 腿部：受控时按权重覆写原版走路摆腿，否则保留原版步态
        liziEnchantments$applyLeg(this.rightLeg, rightLegSample, w);
        liziEnchantments$applyLeg(this.leftLeg, leftLegSample, w);

        // 4. 根节点 controller：绕脚底中心 (0, 24, 0) 施加整体重心位移与旋转到全身骨骼
        if (ctrlSample.hasAny()) {
            Quaternionf qCtrl = ctrlSample.hasRotation()
                    ? new Quaternionf().rotationZYX(
                    ctrlSample.rotZRad() * w, ctrlSample.rotYRad() * w, ctrlSample.rotXRad() * w)
                    : new Quaternionf();
            Vector3f ctrlTrans = new Vector3f(
                    ctrlSample.posXPx() * w,
                    -ctrlSample.posYPx() * w,
                    ctrlSample.posZPx() * w
            );
            liziEnchantments$applyControllerTransform(this.body, qCtrl, ctrlTrans);
            liziEnchantments$applyControllerTransform(this.head, qCtrl, ctrlTrans);
            liziEnchantments$applyControllerTransform(this.rightArm, qCtrl, ctrlTrans);
            liziEnchantments$applyControllerTransform(this.leftArm, qCtrl, ctrlTrans);
            liziEnchantments$applyControllerTransform(this.rightLeg, qCtrl, ctrlTrans);
            liziEnchantments$applyControllerTransform(this.leftLeg, qCtrl, ctrlTrans);
        }

        // 5. 同步所有外层皮肤部件，确保帽饰/外套/袖子/裤腿与内层骨骼严丝合缝
        this.hat.copyFrom(this.head);
        this.jacket.copyFrom(this.body);
        this.rightSleeve.copyFrom(this.rightArm);
        this.leftSleeve.copyFrom(this.leftArm);
        this.rightPants.copyFrom(this.rightLeg);
        this.leftPants.copyFrom(this.leftLeg);
    }

    @Unique
    private static void liziEnchantments$applyUpperChild(
            ModelPart part,
            BoneSample sample,
            Quaternionf qBodyDelta,
            Vector3f bodyTrans,
            float weight,
            boolean overwriteVanillaRotation
    ) {
        // 先将子骨骼的局部动画位移叠加到相对腰部的偏移向量上，再跟随 body 绕腰部旋转
        Vector3f rel = new Vector3f(
                part.x + sample.posXPx() * weight,
                (part.y - WAIST_PIVOT_Y) - sample.posYPx() * weight,
                part.z + sample.posZPx() * weight
        );
        qBodyDelta.transform(rel);
        part.x = rel.x + bodyTrans.x;
        part.y = WAIST_PIVOT_Y + rel.y + bodyTrans.y;
        part.z = rel.z + bodyTrans.z;

        Quaternionf qVanilla = liziEnchantments$partRotation(part);
        Quaternionf qLocal;
        if (sample.hasRotation()) {
            Quaternionf qAnim = new Quaternionf().rotationZYX(sample.rotZRad(), sample.rotYRad(), sample.rotXRad());
            if (overwriteVanillaRotation) {
                qLocal = new Quaternionf(qVanilla).slerp(qAnim, weight);
            } else {
                // 头部默认保留玩家视角并在其上向动画朝向平滑插值
                qLocal = new Quaternionf(qVanilla).slerp(qAnim, weight);
            }
        } else {
            qLocal = qVanilla;
        }
        Quaternionf qCombined = new Quaternionf(qBodyDelta).mul(qLocal);
        liziEnchantments$setPartRotation(part, qCombined);
    }

    @Unique
    private static void liziEnchantments$applyLeg(ModelPart leg, BoneSample sample, float weight) {
        if (!sample.hasAny()) {
            return;
        }
        if (sample.hasPosition()) {
            leg.x += sample.posXPx() * weight;
            leg.y += -sample.posYPx() * weight;
            leg.z += sample.posZPx() * weight;
        }
        if (sample.hasRotation()) {
            Quaternionf qVanilla = liziEnchantments$partRotation(leg);
            Quaternionf qAnim = new Quaternionf().rotationZYX(sample.rotZRad(), sample.rotYRad(), sample.rotXRad());
            liziEnchantments$setPartRotation(leg, qVanilla.slerp(qAnim, weight));
        }
    }

    @Unique
    private static void liziEnchantments$applyControllerTransform(
            ModelPart part,
            Quaternionf qCtrl,
            Vector3f ctrlTrans
    ) {
        Vector3f fromFeet = new Vector3f(part.x, part.y - FEET_PIVOT_Y, part.z);
        qCtrl.transform(fromFeet);
        part.x = fromFeet.x + ctrlTrans.x;
        part.y = FEET_PIVOT_Y + fromFeet.y + ctrlTrans.y;
        part.z = fromFeet.z + ctrlTrans.z;

        Quaternionf qCurrent = liziEnchantments$partRotation(part);
        Quaternionf qFinal = new Quaternionf(qCtrl).mul(qCurrent);
        liziEnchantments$setPartRotation(part, qFinal);
    }

    @Unique
    private static BoneSample liziEnchantments$getMirroredBone(
            SampledPose pose,
            String boneName,
            boolean mirrorLeft
    ) {
        BoneSample raw = pose.get(boneName);
        if (!mirrorLeft || !raw.hasAny()) {
            return raw;
        }
        // YZ 平面镜像：翻转 X 位移与 Y/Z 旋转，保留 X 俯仰旋转与 Y/Z 位移
        return new BoneSample(
                raw.rotXRad(),
                -raw.rotYRad(),
                -raw.rotZRad(),
                -raw.posXPx(),
                raw.posYPx(),
                raw.posZPx(),
                raw.hasRotation(),
                raw.hasPosition()
        );
    }

    @Unique
    private static Quaternionf liziEnchantments$partRotation(ModelPart part) {
        return new Quaternionf().rotationZYX(part.zRot, part.yRot, part.xRot);
    }

    @Unique
    private static void liziEnchantments$setPartRotation(ModelPart part, Quaternionf quat) {
        Vector3f euler = quat.getEulerAnglesZYX(new Vector3f());
        part.xRot = euler.x;
        part.yRot = euler.y;
        part.zRot = euler.z;
    }
}
