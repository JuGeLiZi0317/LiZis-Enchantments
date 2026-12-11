package com.lizi.enchantments.client.renderer;

import com.lizi.enchantments.LiziEnchantments;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.lang.ref.WeakReference;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * 生物捕获物品（captured_mob）自定义 3D 实时模型渲染器（BEWLR）。
 * - 从 DataComponents.ENTITY_DATA 读取并缓存轻量客户端预览实体，避免每帧重建。
 * - 按生物碰撞箱宽高自适应缩放至物品槽内，调用 EntityRenderDispatcher.render 渲染 3D 模型。
 * - 若实体数据为空或渲染过程抛出异常，自动回退至 2D 占位模型，绝不崩溃客户端。
 */
@OnlyIn(Dist.CLIENT)
public final class CapturedMobItemRenderer extends BlockEntityWithoutLevelRenderer {
    public static final ModelResourceLocation FALLBACK_MODEL_ID = ModelResourceLocation.standalone(
            ResourceLocation.fromNamespaceAndPath(LiziEnchantments.MOD_ID, "item/captured_mob_fallback")
    );

    private static final int MAX_CACHE_SIZE = 64;
    private static WeakReference<ClientLevel> cachedLevelRef = new WeakReference<>(null);
    private static final Map<String, Entity> PREVIEW_CACHE = new LinkedHashMap<>(MAX_CACHE_SIZE, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Entity> eldest) {
            return size() > MAX_CACHE_SIZE;
        }
    };

    private static CapturedMobItemRenderer instance;

    private CapturedMobItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }

    public static CapturedMobItemRenderer getInstance() {
        if (instance == null) {
            instance = new CapturedMobItemRenderer();
        }
        return instance;
    }

    public static void clearCache() {
        PREVIEW_CACHE.clear();
        cachedLevelRef = new WeakReference<>(null);
    }

    @Override
    public void renderByItem(
            ItemStack stack,
            ItemDisplayContext displayContext,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight,
            int packedOverlay
    ) {
        Entity preview = getOrCreatePreviewEntity(stack);
        if (preview == null) {
            renderFallback2D(stack, poseStack, buffer, packedLight, packedOverlay);
            return;
        }

        EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
        boolean prevShadows = true;
        poseStack.pushPose();
        try {
            // 按生物宽高自适应缩放，使不同体型的生物都能完整显示在物品栏格子内
            float width = Math.max(0.25F, preview.getBbWidth());
            float height = Math.max(0.25F, preview.getBbHeight());
            float maxDim = Math.max(width, height);
            float scale = Math.min(0.95F, 0.85F / maxDim);

            poseStack.translate(0.5D, 0.14D, 0.5D);
            if (displayContext == ItemDisplayContext.GUI) {
                poseStack.mulPose(Axis.XP.rotationDegrees(15.0F));
                poseStack.mulPose(Axis.YP.rotationDegrees(-35.0F));
            } else if (displayContext == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND) {
                // 第一人称右手持握：正面朝向玩家并略微内倾，直接展示生物正面
                poseStack.mulPose(Axis.YP.rotationDegrees(-20.0F));
            } else if (displayContext == ItemDisplayContext.FIRST_PERSON_LEFT_HAND) {
                // 第一人称左手持握：正面朝向玩家并略微内倾
                poseStack.mulPose(Axis.YP.rotationDegrees(20.0F));
            } else if (displayContext == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                    || displayContext == ItemDisplayContext.THIRD_PERSON_LEFT_HAND) {
                // 第三人称手持：保持正面朝向，不再旋转 180° 导致仅显示背面
                poseStack.mulPose(Axis.YP.rotationDegrees(0.0F));
            } else {
                poseStack.mulPose(Axis.YP.rotationDegrees(0.0F));
            }

            poseStack.scale(scale, scale, scale);

            dispatcher.setRenderShadow(false);
            prevShadows = false;
            dispatcher.render(preview, 0.0D, 0.0D, 0.0D, 0.0F, 0.0F, poseStack, buffer, packedLight);
        } catch (Throwable ignored) {
            poseStack.popPose();
            if (!prevShadows) {
                dispatcher.setRenderShadow(true);
            }
            renderFallback2D(stack, poseStack, buffer, packedLight, packedOverlay);
            return;
        } finally {
            if (!prevShadows) {
                dispatcher.setRenderShadow(true);
            }
        }
        poseStack.popPose();
    }

    @Nullable
    private static Entity getOrCreatePreviewEntity(ItemStack stack) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) {
            return null;
        }

        if (cachedLevelRef.get() != level) {
            PREVIEW_CACHE.clear();
            cachedLevelRef = new WeakReference<>(level);
        }

        CustomData data = stack.get(DataComponents.ENTITY_DATA);
        if (data == null || data.isEmpty() || !data.contains("id")) {
            return null;
        }

        CompoundTag tag = data.copyTag();
        String cacheKey = tag.toString();
        if (PREVIEW_CACHE.containsKey(cacheKey)) {
            return PREVIEW_CACHE.get(cacheKey);
        }

        try {
            Optional<Entity> created = EntityType.create(tag, level);
            Entity entity = created.orElse(null);
            if (entity != null) {
                entity.setYRot(0.0F);
                entity.setXRot(0.0F);
                entity.yRotO = 0.0F;
                entity.xRotO = 0.0F;
                entity.setYHeadRot(0.0F);
                entity.setYBodyRot(0.0F);
            }
            PREVIEW_CACHE.put(cacheKey, entity);
            return entity;
        } catch (Throwable t) {
            PREVIEW_CACHE.put(cacheKey, null);
            return null;
        }
    }

    private static void renderFallback2D(
            ItemStack stack,
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight,
            int packedOverlay
    ) {
        Minecraft mc = Minecraft.getInstance();
        ItemRenderer itemRenderer = mc.getItemRenderer();
        BakedModel fallbackModel = mc.getModelManager().getModel(FALLBACK_MODEL_ID);
        RenderType renderType = RenderType.entityTranslucentCull(
                net.minecraft.world.inventory.InventoryMenu.BLOCK_ATLAS
        );
        itemRenderer.renderModelLists(
                fallbackModel,
                stack,
                packedLight,
                packedOverlay,
                poseStack,
                ItemRenderer.getFoilBufferDirect(buffer, renderType, true, stack.hasFoil())
        );
    }
}
