package com.lizi.enchantments.recipe;

import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.registry.ModItems;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.core.Holder;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * 秘传铭刻台生存模式通用规则与无序材料匹配工具（双端安全，零客户端类引用）。
 * <p>
 * 服务端 C2S 处理器与客户端预览界面共用本类的全部计算公式与无序扣除规划算法，
 * 确保客户端展示的成本/高亮与服务端权威校验 100% 一致。
 */
public final class SurvivalInscriptionLogic {
    private SurvivalInscriptionLogic() {
    }

    /**
     * 判断某条附魔在铭刻/升阶/剥离体系中是否属于宝藏级。
     */
    public static boolean isTreasureEnchantment(Holder<Enchantment> holder, @Nullable InscriptionRecipe recipe) {
        if (recipe != null && recipe.treasure()) {
            return true;
        }
        return holder.is(EnchantmentTags.TREASURE);
    }

    /**
     * 判断目标物品是否支持写入某条附魔（普通书与附魔书均视为支持任意附魔）。
     */
    public static boolean supportsTargetItem(ItemStack target, Holder<Enchantment> holder) {
        if (target.isEmpty()) {
            return false;
        }
        if (target.is(Items.BOOK) || target.is(Items.ENCHANTED_BOOK)) {
            return true;
        }
        return target.supportsEnchantment(holder);
    }

    /**
     * 判断目标物品上是否已存在与 {@code candidate} 互斥的其他附魔。
     */
    public static boolean hasConflict(ItemStack target, Holder<Enchantment> candidate) {
        if (target.isEmpty()) {
            return false;
        }
        ItemEnchantments active = EnchantmentHelper.getEnchantmentsForCrafting(target);
        for (Holder<Enchantment> existing : active.keySet()) {
            if (!existing.equals(candidate) && !Enchantment.areCompatible(existing, candidate)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 升阶单条附魔到 {@code nextLevel} 所需的青金石数量。
     */
    public static int computeUpgradeLapisCount(int nextLevel) {
        return Math.max(1, LiziEnchantmentsConfig.getUpgradeLapisPerLevel() * Math.max(1, nextLevel));
    }

    /**
     * 升阶单条附魔到 {@code nextLevel} 所需的经验等级。
     */
    public static int computeUpgradeXpCost(Holder<Enchantment> holder, @Nullable InscriptionRecipe recipe, int nextLevel) {
        boolean treasure = isTreasureEnchantment(holder, recipe);
        return (treasure ? 3 : 2) + Math.max(1, nextLevel) * (treasure ? 2 : 1);
    }

    /**
     * 组装单条附魔升阶所需的全部材料清单（供无序匹配 4 个星阵槽位）。
     * <p>
     * 顺序为：1 张密卷 + 青金石 + 配方中的特性材料（无配方时自动回退为仅需密卷 + 青金石）。
     */
    public static List<SizedIngredient> buildUpgradeRequirements(
            Holder<Enchantment> holder,
            @Nullable InscriptionRecipe recipe,
            int nextLevel
    ) {
        List<SizedIngredient> reqs = new ArrayList<>(4);
        Item scroll = isTreasureEnchantment(holder, recipe)
                ? ModItems.TREASURE_SCROLL.get()
                : ModItems.COMMON_SCROLL.get();
        reqs.add(SizedIngredient.of(scroll, 1));
        reqs.add(SizedIngredient.of(Items.LAPIS_LAZULI, computeUpgradeLapisCount(nextLevel)));
        if (recipe != null && !recipe.materials().isEmpty()) {
            reqs.addAll(recipe.materials());
        }
        return reqs;
    }

    /**
     * 终极灌注（全满阶 + 耐久回满）固定的 4 项无序触媒清单。
     */
    public static List<SizedIngredient> buildUltimateInfusionRequirements() {
        return List.of(
                SizedIngredient.of(Items.ECHO_SHARD, 1),
                SizedIngredient.of(Items.LAPIS_BLOCK, 1),
                SizedIngredient.of(ModItems.TREASURE_SCROLL.get(), 1),
                SizedIngredient.of(Items.NETHERITE_INGOT, 1)
        );
    }

    /**
     * 判断目标物品是否满足「终极灌注」前置条件：
     * 拥有至少 1 条附魔，且（存在未满级附魔 OR 可损坏且存在耐久损耗）。
     */
    public static boolean isEligibleForUltimateInfusion(ItemStack target) {
        if (target.isEmpty()) {
            return false;
        }
        ItemEnchantments active = EnchantmentHelper.getEnchantmentsForCrafting(target);
        if (active.isEmpty()) {
            return false;
        }
        if (target.isDamageableItem() && target.getDamageValue() > 0) {
            return true;
        }
        for (Holder<Enchantment> holder : active.keySet()) {
            int maxLv = Math.max(1, holder.value().getMaxLevel());
            if (active.getLevel(holder) < maxLv) {
                return true;
            }
        }
        return false;
    }

    /**
     * 计算剥离单条附魔的经验等级消耗（普通 {@code base + level}、宝藏 {@code treasureBase + level}）。
     */
    public static int computeStripXpCost(Holder<Enchantment> holder, @Nullable InscriptionRecipe recipe, int currentLevel) {
        boolean treasure = isTreasureEnchantment(holder, recipe);
        int base = treasure
                ? LiziEnchantmentsConfig.getStripTreasureXpBase()
                : LiziEnchantmentsConfig.getStripNormalXpBase();
        return Math.max(0, base + Math.max(1, currentLevel));
    }

    /**
     * 计算剥离单条附魔造成的耐久损耗（至少扣 1 点；不可损坏物品返回 0）。
     */
    public static int computeStripDurabilityLoss(ItemStack target) {
        if (target.isEmpty() || !target.isDamageableItem()) {
            return 0;
        }
        double ratio = LiziEnchantmentsConfig.getStripDurabilityLossRatio();
        if (ratio <= 0.0D) {
            return 0;
        }
        int maxDamage = Math.max(1, target.getMaxDamage());
        return Math.max(1, (int) Math.ceil(maxDamage * ratio));
    }

    /**
     * 判断本次剥离是否会触发「碎器保咒」（当前剩余耐久 {@code <= durabilityLoss}）。
     */
    public static boolean willStripShatterItem(ItemStack target) {
        int loss = computeStripDurabilityLoss(target);
        if (loss <= 0 || !target.isDamageableItem()) {
            return false;
        }
        int remaining = target.getMaxDamage() - target.getDamageValue();
        return remaining <= loss;
    }

    /**
     * 在指定槽位区间（如铭刻槽 {@code 2..3} 或升阶星阵槽 {@code 1..4}）中执行无序材料匹配与扣除规划。
     * <p>
     * 支持同一需求跨多槽汇总扣除（例如青金石分开放入两个槽位，或配方恰好同时包含相同物品），
     * 返回长度为 {@code slotIndices.length} 的扣除数量数组；若材料不足则返回 {@code null}。
     */
    @Nullable
    public static int[] planUnorderedDeduction(
            ItemStackHandler inventory,
            int[] slotIndices,
            List<SizedIngredient> requirements
    ) {
        int n = slotIndices.length;
        ItemStack[] stacks = new ItemStack[n];
        int[] available = new int[n];
        for (int i = 0; i < n; i++) {
            ItemStack s = inventory.getStackInSlot(slotIndices[i]);
            stacks[i] = s;
            available[i] = s.isEmpty() ? 0 : s.getCount();
        }

        int[] deduct = new int[n];
        if (solveDeduction(stacks, available, deduct, requirements, 0)) {
            return deduct;
        }
        return null;
    }

    private static boolean solveDeduction(
            ItemStack[] stacks,
            int[] available,
            int[] deduct,
            List<SizedIngredient> reqs,
            int reqIdx
    ) {
        if (reqIdx >= reqs.size()) {
            return true;
        }
        SizedIngredient req = reqs.get(reqIdx);
        int needed = req.count();

        // 1. 优先尝试单槽直接满足（避免无谓拆分堆叠）
        for (int i = 0; i < stacks.length; i++) {
            if (available[i] >= needed && req.ingredient().test(stacks[i])) {
                available[i] -= needed;
                deduct[i] += needed;
                if (solveDeduction(stacks, available, deduct, reqs, reqIdx + 1)) {
                    return true;
                }
                deduct[i] -= needed;
                available[i] += needed;
            }
        }

        // 2. 若无单槽满足，尝试跨多个匹配槽位累加凑齐（例如超过 64 个青金石或玩家分堆摆放）
        int totalMatching = 0;
        for (int i = 0; i < stacks.length; i++) {
            if (available[i] > 0 && req.ingredient().test(stacks[i])) {
                totalMatching += available[i];
            }
        }
        if (totalMatching < needed) {
            return false;
        }
        int[] taken = new int[stacks.length];
        int remain = needed;
        for (int i = 0; i < stacks.length && remain > 0; i++) {
            if (available[i] > 0 && req.ingredient().test(stacks[i])) {
                int take = Math.min(available[i], remain);
                taken[i] = take;
                available[i] -= take;
                deduct[i] += take;
                remain -= take;
            }
        }
        if (solveDeduction(stacks, available, deduct, reqs, reqIdx + 1)) {
            return true;
        }
        for (int i = 0; i < stacks.length; i++) {
            if (taken[i] > 0) {
                deduct[i] -= taken[i];
                available[i] += taken[i];
            }
        }
        return false;
    }

    /**
     * 按 {@link #planUnorderedDeduction} 返回的方案原子扣除容器槽位物品。
     */
    public static void applyDeduction(ItemStackHandler inventory, int[] slotIndices, int[] deductPlan) {
        for (int i = 0; i < slotIndices.length; i++) {
            int count = deductPlan[i];
            if (count > 0) {
                inventory.extractItem(slotIndices[i], count, false);
            }
        }
    }
}
