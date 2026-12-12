package com.lizi.enchantments.compat;

import com.lizi.enchantments.LiziEnchantments;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

/**
 * 通用机械（Mekanism）零硬依赖软联动桥接层。
 * - 不直接 import 任何 mekanism.* 类，也不在 build.gradle 中添加硬依赖；脱离 Mekanism 运行时零异常、零开销。
 * - 通过 ModList 守卫与延迟缓存反射调用 Mekanism 1.21.1 官方公开 API {@code mekanism.api.radiation.IRadiationManager}。
 */
public final class MekanismCompat {
    public static final String MEKANISM_MOD_ID = "mekanism";

    public static final ResourceLocation PELLET_PLUTONIUM_ID =
            ResourceLocation.fromNamespaceAndPath(MEKANISM_MOD_ID, "pellet_plutonium");
    public static final ResourceLocation PELLET_POLONIUM_ID =
            ResourceLocation.fromNamespaceAndPath(MEKANISM_MOD_ID, "pellet_polonium");
    public static final ResourceLocation PELLET_ANTIMATTER_ID =
            ResourceLocation.fromNamespaceAndPath(MEKANISM_MOD_ID, "pellet_antimatter");

    private static volatile boolean reflectionInitialized = false;
    private static volatile boolean radiationApiAvailable = false;
    @Nullable
    private static Object radiationManagerInstance;
    @Nullable
    private static Method isRadiationEnabledMethod;
    @Nullable
    private static Method radiateEntityMethod;
    @Nullable
    private static Method radiatePosMethod;
    @Nullable
    private static Method getRadiationDamageSourceMethod;

    private MekanismCompat() {
    }

    public static boolean isMekanismLoaded() {
        return ModList.get().isLoaded(MEKANISM_MOD_ID);
    }

    public static boolean isPlutoniumPellet(ItemStack stack) {
        return !stack.isEmpty() && PELLET_PLUTONIUM_ID.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    public static boolean isPoloniumPellet(ItemStack stack) {
        return !stack.isEmpty() && PELLET_POLONIUM_ID.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    public static boolean isAntimatterPellet(ItemStack stack) {
        return !stack.isEmpty() && PELLET_ANTIMATTER_ID.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    public static boolean isAnyMekanismPellet(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return PELLET_PLUTONIUM_ID.equals(key)
                || PELLET_POLONIUM_ID.equals(key)
                || PELLET_ANTIMATTER_ID.equals(key);
    }

    private static void ensureRadiationBridge() {
        if (reflectionInitialized) {
            return;
        }
        synchronized (MekanismCompat.class) {
            if (reflectionInitialized) {
                return;
            }
            if (isMekanismLoaded()) {
                try {
                    Class<?> apiClass = Class.forName("mekanism.api.radiation.IRadiationManager");
                    Field instanceField = apiClass.getField("INSTANCE");
                    Object instance = instanceField.get(null);
                    if (instance != null) {
                        radiationManagerInstance = instance;
                        isRadiationEnabledMethod = apiClass.getMethod("isRadiationEnabled");
                        radiateEntityMethod = apiClass.getMethod("radiate", LivingEntity.class, double.class);
                        radiatePosMethod = apiClass.getMethod("radiate", Level.class, BlockPos.class, double.class);
                        getRadiationDamageSourceMethod = apiClass.getMethod("getRadiationDamageSource", RegistryAccess.class);
                        radiationApiAvailable = true;
                    }
                } catch (Throwable t) {
                    LiziEnchantments.LOGGER.warn("Failed to bind Mekanism IRadiationManager API; falling back to vanilla effects.", t);
                    radiationApiAvailable = false;
                }
            }
            reflectionInitialized = true;
        }
    }

    /**
     * 检查 Mekanism 辐射系统是否已安装并启用。
     */
    public static boolean isRadiationEnabled() {
        ensureRadiationBridge();
        if (!radiationApiAvailable || radiationManagerInstance == null || isRadiationEnabledMethod == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(isRadiationEnabledMethod.invoke(radiationManagerInstance));
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * 通过 Mekanism 官方 API 对单个生物直接注入辐射剂量（单位：Sv，自动兼容防化服与 MekaSuit 辐射抗性）。
     */
    public static void radiateEntity(LivingEntity entity, double sieverts) {
        if (sieverts <= 0.0D || !isRadiationEnabled() || radiateEntityMethod == null) {
            return;
        }
        try {
            radiateEntityMethod.invoke(radiationManagerInstance, entity, sieverts);
        } catch (Throwable ignored) {
        }
    }

    /**
     * 通过 Mekanism 官方 API 在指定坐标施加环境辐射源（仅在配置显式开启时调用）。
     */
    public static void radiatePosition(Level level, BlockPos pos, double sieverts) {
        if (sieverts <= 0.0D || !isRadiationEnabled() || radiatePosMethod == null) {
            return;
        }
        try {
            radiatePosMethod.invoke(radiationManagerInstance, level, pos, sieverts);
        } catch (Throwable ignored) {
        }
    }

    /**
     * 获取 Mekanism 原生辐射伤害源；若未安装或不可用则优雅回退至原版魔法伤害源。
     */
    public static DamageSource getRadiationDamageSource(ServerLevel level, DamageSource fallback) {
        ensureRadiationBridge();
        if (radiationApiAvailable && radiationManagerInstance != null && getRadiationDamageSourceMethod != null) {
            try {
                Object ds = getRadiationDamageSourceMethod.invoke(radiationManagerInstance, level.registryAccess());
                if (ds instanceof DamageSource damageSource) {
                    return damageSource;
                }
            } catch (Throwable ignored) {
            }
        }
        return fallback;
    }

    /**
     * 播放 Mekanism 原生音效（通过注册表安全查找），未安装时回退至原版音效。
     */
    public static void playMekanismSound(
            ServerLevel level,
            Vec3 pos,
            String soundPath,
            SoundEvent fallback,
            float volume,
            float pitch
    ) {
        SoundEvent resolved = fallback;
        if (isMekanismLoaded()) {
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(MEKANISM_MOD_ID, soundPath);
            resolved = BuiltInRegistries.SOUND_EVENT.getOptional(id).orElse(fallback);
        }
        level.playSound(null, pos.x, pos.y, pos.z, resolved, SoundSource.PLAYERS, volume, pitch);
    }
}
