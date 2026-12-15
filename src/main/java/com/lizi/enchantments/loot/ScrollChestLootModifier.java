package com.lizi.enchantments.loot;

import com.lizi.enchantments.registry.ModItems;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;

/**
 * 宝箱战利品密卷注入 GLM：向常见探索箱注入普通密卷，向高阶遗迹箱注入珍宝密卷。
 */
public final class ScrollChestLootModifier extends LootModifier {
    public static final MapCodec<ScrollChestLootModifier> CODEC = RecordCodecBuilder.mapCodec(inst ->
            LootModifier.codecStart(inst).and(inst.group(
                    Codec.BOOL.fieldOf("treasure").forGetter(m -> m.treasure),
                    Codec.FLOAT.fieldOf("chance").forGetter(m -> m.chance),
                    Codec.INT.optionalFieldOf("min_count", 1).forGetter(m -> m.minCount),
                    Codec.INT.optionalFieldOf("max_count", 1).forGetter(m -> m.maxCount)
            )).apply(inst, ScrollChestLootModifier::new)
    );

    private final boolean treasure;
    private final float chance;
    private final int minCount;
    private final int maxCount;

    public ScrollChestLootModifier(
            LootItemCondition[] conditionsIn,
            boolean treasure,
            float chance,
            int minCount,
            int maxCount
    ) {
        super(conditionsIn);
        this.treasure = treasure;
        this.chance = chance;
        this.minCount = Math.max(1, minCount);
        this.maxCount = Math.max(this.minCount, maxCount);
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> generatedLoot, LootContext context) {
        RandomSource random = context.getRandom();
        if (random.nextFloat() < this.chance) {
            int count = this.minCount == this.maxCount
                    ? this.minCount
                    : this.minCount + random.nextInt(this.maxCount - this.minCount + 1);
            generatedLoot.add(new ItemStack(
                    this.treasure ? ModItems.TREASURE_SCROLL.get() : ModItems.COMMON_SCROLL.get(),
                    count
            ));
        }
        return generatedLoot;
    }

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }
}
