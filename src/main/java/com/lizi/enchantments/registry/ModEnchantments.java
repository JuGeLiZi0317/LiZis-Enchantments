package com.lizi.enchantments.registry;

import com.lizi.enchantments.LiziEnchantments;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;

/**
 * 模组附魔的 ResourceKey 定义与物品附魔等级快速查询工具。
 */
public final class ModEnchantments {
    public static final ResourceKey<Enchantment> AUTO_SMELT = key("auto_smelt");
    public static final ResourceKey<Enchantment> WEIGHTLESS = key("weightless");
    public static final ResourceKey<Enchantment> HOMING = key("homing");
    public static final ResourceKey<Enchantment> BLADE_THROW = key("blade_throw");
    public static final ResourceKey<Enchantment> RAPID_BREACH = key("rapid_breach");
    public static final ResourceKey<Enchantment> PAYLOAD_SHOT = key("payload_shot");
    public static final ResourceKey<Enchantment> BEHEADING = key("beheading");
    public static final ResourceKey<Enchantment> ARMOR_PIERCING = key("armor_piercing");
    public static final ResourceKey<Enchantment> EXECUTION = key("execution");
    public static final ResourceKey<Enchantment> LAVA_WALKER = key("lava_walker");
    public static final ResourceKey<Enchantment> SWORD_ARRAY = key("sword_array");
    public static final ResourceKey<Enchantment> SWORD_IMMORTAL = key("sword_immortal");
    public static final ResourceKey<Enchantment> PICKAXE_THROW = key("pickaxe_throw");
    public static final ResourceKey<Enchantment> PARRY = key("parry");
    public static final ResourceKey<Enchantment> TRANSPOSITION = key("transposition");
    public static final ResourceKey<Enchantment> SEISMIC_SLAM = key("seismic_slam");
    public static final ResourceKey<Enchantment> DISCORD = key("discord");
    public static final ResourceKey<Enchantment> HOME_RUN = key("home_run");
    public static final ResourceKey<Enchantment> GRAPPLING = key("grappling");
    public static final ResourceKey<Enchantment> RICOCHET = key("ricochet");
    public static final ResourceKey<Enchantment> GRAVITY_WELL = key("gravity_well");
    public static final ResourceKey<Enchantment> SLIME_BOUNCE = key("slime_bounce");
    public static final ResourceKey<Enchantment> BURY_BONK = key("bury_bonk");
    public static final ResourceKey<Enchantment> EARTH_WAVE = key("earth_wave");
    public static final ResourceKey<Enchantment> BOOGIE = key("boogie");
    public static final ResourceKey<Enchantment> DISARM = key("disarm");
    public static final ResourceKey<Enchantment> MEDUSA_GAZE = key("medusa_gaze");

    private ModEnchantments() {
    }

    private static ResourceKey<Enchantment> key(String path) {
        return ResourceKey.create(Registries.ENCHANTMENT, ResourceLocation.fromNamespaceAndPath(LiziEnchantments.MOD_ID, path));
    }

    /**
     * 直接通过 1.21.1 的 DataComponents.ENCHANTMENTS 查询附魔等级。
     * 不依赖 Level 或 RegistryAccess，可安全在客户端/服务端与 Mixin 中调用。
     */
    public static int getEnchantmentLevel(ItemStack stack, ResourceKey<Enchantment> enchantmentKey) {
        if (stack == null || stack.isEmpty()) {
            return 0;
        }
        ItemEnchantments enchantments = stack.get(DataComponents.ENCHANTMENTS);
        if (enchantments == null || enchantments.isEmpty()) {
            return 0;
        }
        for (Object2IntMap.Entry<Holder<Enchantment>> entry : enchantments.entrySet()) {
            if (entry.getKey().is(enchantmentKey)) {
                return entry.getIntValue();
            }
        }
        return 0;
    }
}
