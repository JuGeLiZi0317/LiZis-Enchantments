package com.lizi.enchantments.util;

import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.common.Tags;

/**
 * 实体通用判定工具类。
 * 统一封装 Boss 及准 Boss（如原版 #c:bosses 遗漏的监守者、远古守卫者）的保护判定，
 * 供所有受 allowBosses 控制的附魔共享，防止默认配置下无伤硬控或秒杀高阶生物。
 */
public final class LiziEntityHelper {
    private LiziEntityHelper() {
    }

    public static boolean isBossOrProtected(LivingEntity target) {
        return target != null && isBossOrProtected(target.getType());
    }

    public static boolean isBossOrProtected(EntityType<?> entityType) {
        if (entityType == null) {
            return false;
        }
        if (entityType.is(Tags.EntityTypes.BOSSES)) {
            return true;
        }
        if (!LiziEnchantmentsConfig.isLoaded()) {
            return false;
        }
        List<? extends String> bossLikeIds = LiziEnchantmentsConfig.GLOBAL_BOSS_LIKE_ENTITIES.get();
        if (bossLikeIds.isEmpty()) {
            return false;
        }
        ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(entityType);
        String idStr = id.toString();
        for (String entry : bossLikeIds) {
            if (idStr.equals(entry)) {
                return true;
            }
        }
        return false;
    }
}
