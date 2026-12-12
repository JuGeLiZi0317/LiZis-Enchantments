package com.lizi.enchantments.payload;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.world.item.ItemStack;

/**
 * 万象投射物品行为有序策略注册表。
 * 优先级顺序：终局奇物 > 刷怪蛋与桶类 > 右键交互物品 > 武器工具与炼金素材 > 通用兜底。
 */
public final class PayloadBehaviorRegistry {
    private static final List<PayloadItemBehavior> BEHAVIORS;
    private static final PayloadItemBehavior FALLBACK = AlchemyAndCombatPayloadBehaviors.createFallback();

    static {
        List<PayloadItemBehavior> list = new ArrayList<>();
        list.addAll(MekanismPayloadBehaviors.createAll());
        list.addAll(EndgamePayloadBehaviors.createAll());
        list.addAll(BucketAndSpawnPayloadBehaviors.createAll());
        list.addAll(InteractivePayloadBehaviors.createAll());
        list.addAll(AlchemyAndCombatPayloadBehaviors.createAll());
        BEHAVIORS = Collections.unmodifiableList(list);
    }

    private PayloadBehaviorRegistry() {
    }

    public static PayloadItemBehavior resolve(ItemStack stack) {
        if (stack != null && !stack.isEmpty()) {
            for (PayloadItemBehavior behavior : BEHAVIORS) {
                if (behavior.matches(stack)) {
                    return behavior;
                }
            }
        }
        return FALLBACK;
    }
}
