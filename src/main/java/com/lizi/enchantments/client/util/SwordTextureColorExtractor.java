package com.lizi.enchantments.client.util;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;
import net.neoforged.neoforge.client.model.data.ModelData;

/**
 * 从任意原版或模组剑物品的纹理像素中自动提取主题色（0xRRGGBB）并缓存，
 * 用于「剑仙诀」召唤飞剑的主题色发光拖影渲染。
 */
@OnlyIn(Dist.CLIENT)
public final class SwordTextureColorExtractor {
    private static final int DEFAULT_THEME_RGB = 0x66E0FF;
    private static final Map<Item, Integer> COLOR_CACHE = new ConcurrentHashMap<>();

    private SwordTextureColorExtractor() {
    }

    public static void clearCache() {
        COLOR_CACHE.clear();
    }

    public static int getThemeRgb(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return DEFAULT_THEME_RGB;
        }
        return COLOR_CACHE.computeIfAbsent(stack.getItem(), item -> extractDominantColor(stack));
    }

    private static int extractDominantColor(ItemStack stack) {
        try {
            Minecraft mc = Minecraft.getInstance();
            BakedModel model = mc.getItemRenderer().getModel(stack, null, null, 0);
            TextureAtlasSprite sprite = model.getParticleIcon(ModelData.EMPTY);
            if (sprite == null) {
                return DEFAULT_THEME_RGB;
            }

            SpriteContents contents = sprite.contents();
            NativeImage image = contents.getOriginalImage();
            if (image == null || image.format() != NativeImage.Format.RGBA) {
                return DEFAULT_THEME_RGB;
            }

            int width = Math.min(contents.width(), image.getWidth());
            int height = Math.min(contents.height(), image.getHeight());
            if (width <= 0 || height <= 0) {
                return DEFAULT_THEME_RGB;
            }

            double sumR = 0.0D;
            double sumG = 0.0D;
            double sumB = 0.0D;
            double sumWeight = 0.0D;

            // 遍历剑纹理首帧像素，优先提高高饱和度、明亮剑刃像素的权重，减弱木柄棕色干扰
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int abgr = image.getPixelRGBA(x, y);
                    int a = (abgr >>> 24) & 0xFF;
                    if (a < 64) {
                        continue;
                    }
                    int r = abgr & 0xFF;
                    int g = (abgr >>> 8) & 0xFF;
                    int b = (abgr >>> 16) & 0xFF;

                    int maxC = Math.max(r, Math.max(g, b));
                    int minC = Math.min(r, Math.min(g, b));
                    double saturation = maxC > 0 ? (double) (maxC - minC) / (double) maxC : 0.0D;
                    double luminance = maxC / 255.0D;

                    // 右上区域（y < height*0.65 && x > width*0.35）通常是剑刃主体，赋予额外权重
                    double bladeBias = (y < height * 0.68D && x > width * 0.30D) ? 1.8D : 0.7D;
                    double weight = (0.20D + saturation * 2.8D + luminance * 0.6D) * bladeBias;

                    sumR += r * weight;
                    sumG += g * weight;
                    sumB += b * weight;
                    sumWeight += weight;
                }
            }

            if (sumWeight <= 1.0E-4D) {
                return DEFAULT_THEME_RGB;
            }

            float avgR = (float) (sumR / sumWeight) / 255.0F;
            float avgG = (float) (sumG / sumWeight) / 255.0F;
            float avgB = (float) (sumB / sumWeight) / 255.0F;

            // 适度提升最低亮度，确保下界合金/黑曜石类深色剑也能呈现清晰可见的发光拖影
            float maxVal = Math.max(avgR, Math.max(avgG, avgB));
            if (maxVal < 0.55F && maxVal > 0.01F) {
                float boost = 0.55F / maxVal;
                avgR = Mth.clamp(avgR * boost, 0.0F, 1.0F);
                avgG = Mth.clamp(avgG * boost, 0.0F, 1.0F);
                avgB = Mth.clamp(avgB * boost, 0.0F, 1.0F);
            } else if (maxVal <= 0.01F) {
                return DEFAULT_THEME_RGB;
            }

            int ri = Mth.clamp((int) (avgR * 255.0F), 0, 255);
            int gi = Mth.clamp((int) (avgG * 255.0F), 0, 255);
            int bi = Mth.clamp((int) (avgB * 255.0F), 0, 255);
            return (ri << 16) | (gi << 8) | bi;
        } catch (Throwable ignored) {
            return DEFAULT_THEME_RGB;
        }
    }
}
