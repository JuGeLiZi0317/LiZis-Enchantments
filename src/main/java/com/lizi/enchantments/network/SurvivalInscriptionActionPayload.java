package com.lizi.enchantments.network;

import com.lizi.enchantments.LiziEnchantments;
import com.lizi.enchantments.block.entity.ArcaneInscriptionBlockEntity;
import com.lizi.enchantments.config.LiziEnchantmentsConfig;
import com.lizi.enchantments.menu.SurvivalInscriptionMenu;
import com.lizi.enchantments.menu.SurvivalInscriptionMenu.SurvivalTab;
import com.lizi.enchantments.recipe.InscriptionRecipe;
import com.lizi.enchantments.recipe.InscriptionRecipeResolver;
import com.lizi.enchantments.recipe.SurvivalInscriptionLogic;
import io.netty.buffer.ByteBuf;
import java.util.List;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.neoforged.neoforge.common.crafting.SizedIngredient;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 秘传铭刻台「生存模式」操作与页签同步包（Client -> Server）。
 * <p>
 * 服务端严格重新校验当前打开菜单、距离、槽位材料、装备耐久、互斥关系与玩家经验等级，严禁信任客户端。
 */
public record SurvivalInscriptionActionPayload(
        ActionType action,
        int tabOrdinal,
        Optional<ResourceLocation> enchantmentId
) implements CustomPacketPayload {

    public enum ActionType {
        SET_TAB,
        INSCRIBE,
        UPGRADE_SINGLE,
        ULTIMATE_INFUSION,
        STRIP;

        public static final StreamCodec<ByteBuf, ActionType> STREAM_CODEC = ByteBufCodecs.VAR_INT.map(
                ordinal -> {
                    ActionType[] values = values();
                    return (ordinal >= 0 && ordinal < values.length) ? values[ordinal] : SET_TAB;
                },
                Enum::ordinal
        );
    }

    public static final CustomPacketPayload.Type<SurvivalInscriptionActionPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(
                    LiziEnchantments.MOD_ID, "survival_inscription_action"));

    public static final StreamCodec<ByteBuf, SurvivalInscriptionActionPayload> STREAM_CODEC = StreamCodec.composite(
            ActionType.STREAM_CODEC,
            SurvivalInscriptionActionPayload::action,
            ByteBufCodecs.VAR_INT,
            SurvivalInscriptionActionPayload::tabOrdinal,
            ByteBufCodecs.optional(ResourceLocation.STREAM_CODEC),
            SurvivalInscriptionActionPayload::enchantmentId,
            SurvivalInscriptionActionPayload::new
    );

    public static SurvivalInscriptionActionPayload setTab(SurvivalTab tab) {
        return new SurvivalInscriptionActionPayload(ActionType.SET_TAB, tab.ordinal(), Optional.empty());
    }

    public static SurvivalInscriptionActionPayload inscribe(ResourceLocation enchantmentId) {
        return new SurvivalInscriptionActionPayload(ActionType.INSCRIBE, SurvivalTab.INSCRIBE.ordinal(), Optional.of(enchantmentId));
    }

    public static SurvivalInscriptionActionPayload upgradeSingle(ResourceLocation enchantmentId) {
        return new SurvivalInscriptionActionPayload(ActionType.UPGRADE_SINGLE, SurvivalTab.UPGRADE.ordinal(), Optional.of(enchantmentId));
    }

    public static SurvivalInscriptionActionPayload ultimateInfusion() {
        return new SurvivalInscriptionActionPayload(ActionType.ULTIMATE_INFUSION, SurvivalTab.UPGRADE.ordinal(), Optional.empty());
    }

    public static SurvivalInscriptionActionPayload strip(ResourceLocation enchantmentId) {
        return new SurvivalInscriptionActionPayload(ActionType.STRIP, SurvivalTab.STRIP.ordinal(), Optional.of(enchantmentId));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleOnServer(SurvivalInscriptionActionPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)
                    || !(player.containerMenu instanceof SurvivalInscriptionMenu menu)
                    || !menu.stillValid(player)) {
                return;
            }
            ArcaneInscriptionBlockEntity blockEntity = menu.getBlockEntity();
            if (blockEntity == null || payload.action() == null) {
                return;
            }

            switch (payload.action()) {
                case SET_TAB -> menu.setCurrentTab(SurvivalTab.byOrdinal(payload.tabOrdinal()));
                case INSCRIBE -> handleInscribe(player, menu, blockEntity, payload.enchantmentId());
                case UPGRADE_SINGLE -> handleUpgradeSingle(player, menu, blockEntity, payload.enchantmentId());
                case ULTIMATE_INFUSION -> handleUltimateInfusion(player, menu, blockEntity);
                case STRIP -> handleStrip(player, menu, blockEntity, payload.enchantmentId());
            }
        });
    }

    private static void handleInscribe(
            ServerPlayer player,
            SurvivalInscriptionMenu menu,
            ArcaneInscriptionBlockEntity blockEntity,
            Optional<ResourceLocation> enchIdOpt
    ) {
        if (enchIdOpt.isEmpty()) {
            return;
        }
        ServerLevel level = player.serverLevel();
        ResourceLocation enchId = enchIdOpt.get();
        ResourceKey<Enchantment> key = ResourceKey.create(Registries.ENCHANTMENT, enchId);
        Optional<Holder.Reference<Enchantment>> holderOpt =
                level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(key);
        if (holderOpt.isEmpty()) {
            return;
        }
        Holder.Reference<Enchantment> holder = holderOpt.get();
        Optional<InscriptionRecipe> recipeOpt = InscriptionRecipeResolver.resolveForInscribe(level.getRecipeManager(), holder);
        if (recipeOpt.isEmpty()) {
            return;
        }
        InscriptionRecipe recipe = recipeOpt.get();

        ItemStackHandler inv = blockEntity.getInventory();
        ItemStack target = inv.getStackInSlot(ArcaneInscriptionBlockEntity.SLOT_TARGET);
        if (!SurvivalInscriptionLogic.supportsTargetItem(target, holder)) {
            return;
        }
        if (EnchantmentHelper.getEnchantmentsForCrafting(target).getLevel(holder) > 0) {
            return;
        }
        if (SurvivalInscriptionLogic.hasConflict(target, holder)) {
            return;
        }
        if (!player.isCreative() && player.experienceLevel < recipe.xpCost()) {
            return;
        }

        // 校验槽位 1 密卷与槽位 2~3 特性材料（无序匹配）
        ItemStack scrollStack = inv.getStackInSlot(1);
        if (!scrollStack.is(recipe.getRequiredScrollItem()) || scrollStack.getCount() < 1) {
            return;
        }
        int[] matSlots = {2, 3};
        int[] matPlan = SurvivalInscriptionLogic.planUnorderedDeduction(inv, matSlots, recipe.materials());
        if (matPlan == null) {
            return;
        }

        // 原子扣除材料与经验并写入 I 级附魔
        inv.extractItem(1, 1, false);
        SurvivalInscriptionLogic.applyDeduction(inv, matSlots, matPlan);
        if (!player.isCreative() && recipe.xpCost() > 0) {
            player.giveExperienceLevels(-recipe.xpCost());
        }

        if (target.is(Items.BOOK)) {
            ItemStack enchantedBook = EnchantedBookItem.createForEnchantment(new EnchantmentInstance(holder, 1));
            if (target.getCount() == 1) {
                blockEntity.setTargetItem(enchantedBook);
            } else {
                ItemStack remainder = target.copyWithCount(target.getCount() - 1);
                blockEntity.setTargetItem(enchantedBook);
                player.getInventory().placeItemBackInInventory(remainder);
                player.getInventory().setChanged();
                player.inventoryMenu.broadcastChanges();
            }
        } else {
            ensureCanStoreEnchantments(target);
            EnchantmentHelper.updateEnchantments(target, mutable -> mutable.set(holder, 1));
        }

        syncTableAndMenu(blockEntity, menu);
        spawnAltarBurst(level, blockEntity.getBlockPos(), false);
        level.playSound(null, blockEntity.getBlockPos(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.BLOCKS, 0.9F, 1.08F);
    }

    private static void handleUpgradeSingle(
            ServerPlayer player,
            SurvivalInscriptionMenu menu,
            ArcaneInscriptionBlockEntity blockEntity,
            Optional<ResourceLocation> enchIdOpt
    ) {
        if (enchIdOpt.isEmpty()) {
            return;
        }
        ServerLevel level = player.serverLevel();
        ResourceLocation enchId = enchIdOpt.get();
        ResourceKey<Enchantment> key = ResourceKey.create(Registries.ENCHANTMENT, enchId);
        Optional<Holder.Reference<Enchantment>> holderOpt =
                level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(key);
        if (holderOpt.isEmpty()) {
            return;
        }
        Holder.Reference<Enchantment> holder = holderOpt.get();

        ItemStackHandler inv = blockEntity.getInventory();
        ItemStack target = inv.getStackInSlot(ArcaneInscriptionBlockEntity.SLOT_TARGET);
        if (target.isEmpty()) {
            return;
        }
        int currentLv = EnchantmentHelper.getEnchantmentsForCrafting(target).getLevel(holder);
        int maxLv = Math.max(1, holder.value().getMaxLevel());
        if (currentLv <= 0 || currentLv >= maxLv) {
            return;
        }

        int nextLv = currentLv + 1;
        InscriptionRecipe recipe = InscriptionRecipeResolver.resolveForUpgrade(level, holder).orElse(null);
        int xpCost = SurvivalInscriptionLogic.computeUpgradeXpCost(holder, recipe, nextLv);
        if (!player.isCreative() && player.experienceLevel < xpCost) {
            return;
        }

        List<SizedIngredient> reqs = SurvivalInscriptionLogic.buildUpgradeRequirements(holder, recipe, nextLv);
        int[] starSlots = {1, 2, 3, 4};
        int[] plan = SurvivalInscriptionLogic.planUnorderedDeduction(inv, starSlots, reqs);
        if (plan == null) {
            return;
        }

        SurvivalInscriptionLogic.applyDeduction(inv, starSlots, plan);
        if (!player.isCreative() && xpCost > 0) {
            player.giveExperienceLevels(-xpCost);
        }
        EnchantmentHelper.updateEnchantments(target, mutable -> mutable.set(holder, nextLv));

        syncTableAndMenu(blockEntity, menu);
        spawnAltarBurst(level, blockEntity.getBlockPos(), false);
        level.playSound(null, blockEntity.getBlockPos(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.BLOCKS, 0.9F, 1.24F);
        level.playSound(null, blockEntity.getBlockPos(), SoundEvents.AMETHYST_CLUSTER_HIT, SoundSource.BLOCKS, 0.7F, 1.15F);
    }

    private static void handleUltimateInfusion(
            ServerPlayer player,
            SurvivalInscriptionMenu menu,
            ArcaneInscriptionBlockEntity blockEntity
    ) {
        ServerLevel level = player.serverLevel();
        ItemStackHandler inv = blockEntity.getInventory();
        ItemStack target = inv.getStackInSlot(ArcaneInscriptionBlockEntity.SLOT_TARGET);
        if (!SurvivalInscriptionLogic.isEligibleForUltimateInfusion(target)) {
            return;
        }

        int xpCost = LiziEnchantmentsConfig.getUltimateInfusionXpCost();
        if (!player.isCreative() && player.experienceLevel < xpCost) {
            return;
        }

        int[] starSlots = {1, 2, 3, 4};
        List<SizedIngredient> reqs = SurvivalInscriptionLogic.buildUltimateInfusionRequirements();
        int[] plan = SurvivalInscriptionLogic.planUnorderedDeduction(inv, starSlots, reqs);
        if (plan == null) {
            return;
        }

        SurvivalInscriptionLogic.applyDeduction(inv, starSlots, plan);
        if (!player.isCreative() && xpCost > 0) {
            player.giveExperienceLevels(-xpCost);
        }

        // 将物品上所有已有附魔全部升至原版满级（保留已超过上限的等级），并回满耐久
        EnchantmentHelper.updateEnchantments(target, mutable -> {
            for (Holder<Enchantment> holder : List.copyOf(mutable.keySet())) {
                int maxLv = Math.max(1, holder.value().getMaxLevel());
                int cur = mutable.getLevel(holder);
                if (cur < maxLv) {
                    mutable.set(holder, maxLv);
                }
            }
        });
        if (target.isDamageableItem()) {
            target.setDamageValue(0);
        }

        syncTableAndMenu(blockEntity, menu);
        spawnAltarBurst(level, blockEntity.getBlockPos(), true);
        level.playSound(null, blockEntity.getBlockPos(), SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 0.95F, 1.12F);
        level.playSound(null, blockEntity.getBlockPos(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.BLOCKS, 0.9F, 0.95F);
        player.displayClientMessage(
                Component.translatable("lizi_enchantments.inscription.survival.msg.ultimate_done")
                        .withStyle(ChatFormatting.GOLD),
                true
        );
    }

    private static void handleStrip(
            ServerPlayer player,
            SurvivalInscriptionMenu menu,
            ArcaneInscriptionBlockEntity blockEntity,
            Optional<ResourceLocation> enchIdOpt
    ) {
        if (enchIdOpt.isEmpty()) {
            return;
        }
        ServerLevel level = player.serverLevel();
        ResourceLocation enchId = enchIdOpt.get();
        ResourceKey<Enchantment> key = ResourceKey.create(Registries.ENCHANTMENT, enchId);
        Optional<Holder.Reference<Enchantment>> holderOpt =
                level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(key);
        if (holderOpt.isEmpty()) {
            return;
        }
        Holder.Reference<Enchantment> holder = holderOpt.get();
        // 严禁剥离诅咒类附魔
        if (holder.is(EnchantmentTags.CURSE)) {
            return;
        }

        ItemStackHandler inv = blockEntity.getInventory();
        ItemStack target = inv.getStackInSlot(ArcaneInscriptionBlockEntity.SLOT_TARGET);
        if (target.isEmpty()) {
            return;
        }
        int currentLv = EnchantmentHelper.getEnchantmentsForCrafting(target).getLevel(holder);
        if (currentLv <= 0) {
            return;
        }

        // 校验槽位 1 普通书与槽位 2 输出为空
        ItemStack bookStack = inv.getStackInSlot(1);
        if (!bookStack.is(Items.BOOK) || bookStack.getCount() < 1) {
            return;
        }
        if (!inv.getStackInSlot(2).isEmpty()) {
            return;
        }

        InscriptionRecipe recipe = InscriptionRecipeResolver.resolveForUpgrade(level, holder).orElse(null);
        int xpCost = SurvivalInscriptionLogic.computeStripXpCost(holder, recipe, currentLv);
        if (!player.isCreative() && player.experienceLevel < xpCost) {
            return;
        }

        int durabilityLoss = SurvivalInscriptionLogic.computeStripDurabilityLoss(target);
        boolean willShatter = SurvivalInscriptionLogic.willStripShatterItem(target);

        inv.extractItem(1, 1, false);
        if (!player.isCreative() && xpCost > 0) {
            player.giveExperienceLevels(-xpCost);
        }

        ItemStack extractedBook = EnchantedBookItem.createForEnchantment(new EnchantmentInstance(holder, currentLv));
        inv.setStackInSlot(2, extractedBook);

        BlockPos pos = blockEntity.getBlockPos();
        if (willShatter) {
            // 碎器保咒：原装备摧毁，完整保留提取出的附魔书
            blockEntity.setTargetItem(ItemStack.EMPTY);
            level.sendParticles(ParticleTypes.SMOKE, pos.getX() + 0.5D, pos.getY() + 1.05D, pos.getZ() + 0.5D,
                    18, 0.25D, 0.2D, 0.25D, 0.04D);
            level.sendParticles(ParticleTypes.ENCHANT, pos.getX() + 0.5D, pos.getY() + 1.15D, pos.getZ() + 0.5D,
                    22, 0.3D, 0.3D, 0.3D, 0.15D);
            level.playSound(null, pos, SoundEvents.ITEM_BREAK, SoundSource.BLOCKS, 1.0F, 0.92F);
            level.playSound(null, pos, SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.BLOCKS, 0.7F, 1.25F);
            player.displayClientMessage(
                    Component.translatable("lizi_enchantments.inscription.survival.msg.strip_shattered")
                            .withStyle(ChatFormatting.RED),
                    true
            );
        } else {
            EnchantmentHelper.updateEnchantments(target, mutable -> mutable.removeIf(h -> h.is(key)));
            if (target.isDamageableItem() && durabilityLoss > 0) {
                target.setDamageValue(Math.min(target.getMaxDamage() - 1, target.getDamageValue() + durabilityLoss));
            }
            level.sendParticles(ParticleTypes.ENCHANT, pos.getX() + 0.5D, pos.getY() + 1.15D, pos.getZ() + 0.5D,
                    16, 0.28D, 0.25D, 0.28D, 0.12D);
            level.playSound(null, pos, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.85F, 1.08F);
            level.playSound(null, pos, SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.BLOCKS, 0.65F, 1.2F);
        }

        syncTableAndMenu(blockEntity, menu);
    }

    private static void spawnAltarBurst(ServerLevel level, BlockPos pos, boolean goldenUltimate) {
        double cx = pos.getX() + 0.5D;
        double cy = pos.getY() + 1.15D;
        double cz = pos.getZ() + 0.5D;
        level.sendParticles(ParticleTypes.ENCHANT, cx, cy, cz, goldenUltimate ? 48 : 26, 0.4D, 0.35D, 0.4D, 0.25D);
        level.sendParticles(ParticleTypes.END_ROD, cx, cy, cz, goldenUltimate ? 28 : 10, 0.3D, 0.3D, 0.3D, 0.06D);
        if (goldenUltimate) {
            level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, cx, cy + 0.1D, cz, 32, 0.35D, 0.4D, 0.35D, 0.15D);
        }
    }

    private static void ensureCanStoreEnchantments(ItemStack stack) {
        if (!EnchantmentHelper.canStoreEnchantments(stack)) {
            EnchantmentHelper.setEnchantments(stack, ItemEnchantments.EMPTY);
        }
    }

    private static void syncTableAndMenu(ArcaneInscriptionBlockEntity blockEntity, SurvivalInscriptionMenu menu) {
        blockEntity.setChanged();
        blockEntity.syncToClient();
        menu.broadcastChanges();
    }
}
