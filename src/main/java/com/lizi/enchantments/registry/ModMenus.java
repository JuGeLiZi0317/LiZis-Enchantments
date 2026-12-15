package com.lizi.enchantments.registry;

import com.lizi.enchantments.LiziEnchantments;
import com.lizi.enchantments.menu.CreativeInscriptionMenu;
import com.lizi.enchantments.menu.SurvivalInscriptionMenu;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * 容器菜单类型注册表（双模式物理隔离：创造全能菜单与生存铭刻菜单）。
 */
public final class ModMenus {
    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, LiziEnchantments.MOD_ID);

    public static final Supplier<MenuType<CreativeInscriptionMenu>> CREATIVE_INSCRIPTION_MENU =
            MENUS.register(
                    "creative_inscription",
                    () -> IMenuTypeExtension.create(CreativeInscriptionMenu::new)
            );

    public static final Supplier<MenuType<SurvivalInscriptionMenu>> SURVIVAL_INSCRIPTION_MENU =
            MENUS.register(
                    "survival_inscription",
                    () -> IMenuTypeExtension.create(SurvivalInscriptionMenu::new)
            );

    private ModMenus() {
    }
}
