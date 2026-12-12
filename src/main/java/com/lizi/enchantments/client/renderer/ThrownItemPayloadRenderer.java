package com.lizi.enchantments.client.renderer;

import com.lizi.enchantments.compat.MekanismCompat;
import com.lizi.enchantments.entity.ThrownItemPayloadEntity;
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
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * 通用物品投射实体渲染器：使用 ItemRenderer.renderStatic 渲染真实物品模型（兼容附魔光效与模组贴图）。
 * 武器、工具、金属锭、宝石与金属粒沿飞行方向倾斜并高速旋转；其余普通物品做轻快翻滚渲染。
 */
@OnlyIn(Dist.CLIENT)
public final class ThrownItemPayloadRenderer extends EntityRenderer<ThrownItemPayloadEntity> {
    private final ItemRenderer itemRenderer;

    public ThrownItemPayloadRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.itemRenderer = context.getItemRenderer();
    }

    @Override
    public void render(
            ThrownItemPayloadEntity entity,
            float entityYaw,
            float partialTicks,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight
    ) {
        ItemStack stack = entity.getItemStack();
        if (stack.isEmpty()) {
            return;
        }

        poseStack.pushPose();
        float yaw = Mth.lerp(partialTicks, entity.yRotO, entity.getYRot());
        float pitch = Mth.lerp(partialTicks, entity.xRotO, entity.getXRot());
        float age = entity.tickCount + partialTicks;

        boolean isGear = ThrownItemPayloadEntity.isGearWeaponOrTool(stack);
        boolean isMetallic = ThrownItemPayloadEntity.isIngotOrGem(stack) || ThrownItemPayloadEntity.isNugget(stack);
        boolean isMekanismPellet = MekanismCompat.isAnyMekanismPellet(stack);
        boolean isEndgameRelic = isMekanismPellet
                || stack.is(Items.NETHER_STAR)
                || stack.is(Items.HEAVY_CORE)
                || stack.is(Items.HEART_OF_THE_SEA)
                || stack.is(Items.END_CRYSTAL)
                || stack.is(Items.ENCHANTED_GOLDEN_APPLE);

        if (isMekanismPellet) {
            // 先绘制 3D 约束光环与能量球壳，再在核心渲染旋转核素球物品
            MekanismPelletVfxRenderer.renderInFlightAura(stack, age, poseStack, buffer);
        }

        if (isEndgameRelic) {
            poseStack.mulPose(Axis.YP.rotationDegrees(yaw + age * 20.0F));
            poseStack.mulPose(Axis.ZP.rotationDegrees(Mth.sin(age * 0.25F) * 18.0F));
            poseStack.scale(1.15F, 1.15F, 1.15F);
        } else if (isGear || isMetallic) {
            poseStack.mulPose(Axis.YP.rotationDegrees(yaw - 90.0F));
            poseStack.mulPose(Axis.ZP.rotationDegrees(pitch));
            // 武器/工具与金属弹丸沿飞行轴高速前旋
            float spinSpeed = isGear ? 42.0F : 52.0F;
            poseStack.mulPose(Axis.ZP.rotationDegrees(-age * spinSpeed));
            float scale = isGear ? 1.05F : 0.85F;
            poseStack.scale(scale, scale, scale);
        } else if (stack.getItem() instanceof SpawnEggItem) {
            poseStack.mulPose(Axis.YP.rotationDegrees(yaw + age * 18.0F));
            poseStack.mulPose(Axis.XP.rotationDegrees(age * 16.0F));
            poseStack.scale(0.95F, 0.95F, 0.95F);
        } else {
            poseStack.mulPose(Axis.YP.rotationDegrees(yaw + age * 26.0F));
            poseStack.mulPose(Axis.XP.rotationDegrees(age * 22.0F));
            poseStack.scale(0.85F, 0.85F, 0.85F);
        }

        this.itemRenderer.renderStatic(
                stack,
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
    public ResourceLocation getTextureLocation(ThrownItemPayloadEntity entity) {
        return InventoryMenu.BLOCK_ATLAS;
    }
}
