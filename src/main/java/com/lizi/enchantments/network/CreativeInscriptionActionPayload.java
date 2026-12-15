package com.lizi.enchantments.network;

import com.lizi.enchantments.LiziEnchantments;
import com.lizi.enchantments.block.entity.ArcaneInscriptionBlockEntity;
import com.lizi.enchantments.menu.CreativeInscriptionMenu;
import io.netty.buffer.ByteBuf;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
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
import net.minecraft.util.Mth;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 秘传铭刻台「创造模式 + 开发者极限测试」操作包（Client -> Server）。
 * <p>
 * 服务端入口第一行严格校验 {@code player.isCreative()} 及当前打开菜单确为合法有效的
 * {@link CreativeInscriptionMenu}，非创造玩家发包一律静默丢弃。
 */
public record CreativeInscriptionActionPayload(
        ActionType action,
        Optional<ResourceLocation> enchantmentId,
        int targetLevel,
        boolean devMode,
        List<ResourceLocation> batchIds
) implements CustomPacketPayload {

    public enum ActionType {
        SET_LEVEL,
        BATCH_REMOVE,
        CLEAR_ALL,
        EXPORT_BOOK,
        BATCH_DELTA_LEVEL,
        BATCH_SET_MAX,
        BATCH_SET_FIXED_LEVEL;

        public static final StreamCodec<ByteBuf, ActionType> STREAM_CODEC = ByteBufCodecs.VAR_INT.map(
                ordinal -> {
                    ActionType[] values = values();
                    return (ordinal >= 0 && ordinal < values.length) ? values[ordinal] : SET_LEVEL;
                },
                Enum::ordinal
        );
    }

    public static final CustomPacketPayload.Type<CreativeInscriptionActionPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(
                    LiziEnchantments.MOD_ID, "creative_inscription_action"));

    public static final StreamCodec<ByteBuf, CreativeInscriptionActionPayload> STREAM_CODEC = StreamCodec.composite(
            ActionType.STREAM_CODEC,
            CreativeInscriptionActionPayload::action,
            ByteBufCodecs.optional(ResourceLocation.STREAM_CODEC),
            CreativeInscriptionActionPayload::enchantmentId,
            ByteBufCodecs.VAR_INT,
            CreativeInscriptionActionPayload::targetLevel,
            ByteBufCodecs.BOOL,
            CreativeInscriptionActionPayload::devMode,
            ResourceLocation.STREAM_CODEC.apply(ByteBufCodecs.list(512)),
            CreativeInscriptionActionPayload::batchIds,
            CreativeInscriptionActionPayload::new
    );

    public static CreativeInscriptionActionPayload setLevel(ResourceLocation id, int targetLevel, boolean devMode) {
        return new CreativeInscriptionActionPayload(ActionType.SET_LEVEL, Optional.of(id), targetLevel, devMode, List.of());
    }

    public static CreativeInscriptionActionPayload batchRemove(List<ResourceLocation> ids) {
        return new CreativeInscriptionActionPayload(ActionType.BATCH_REMOVE, Optional.empty(), 0, false, List.copyOf(ids));
    }

    public static CreativeInscriptionActionPayload batchDeltaLevel(List<ResourceLocation> ids, int delta, boolean devMode) {
        return new CreativeInscriptionActionPayload(ActionType.BATCH_DELTA_LEVEL, Optional.empty(), delta, devMode, List.copyOf(ids));
    }

    public static CreativeInscriptionActionPayload batchSetMax(List<ResourceLocation> ids, boolean devMode) {
        return new CreativeInscriptionActionPayload(ActionType.BATCH_SET_MAX, Optional.empty(), 0, devMode, List.copyOf(ids));
    }

    public static CreativeInscriptionActionPayload batchSetFixedLevel(List<ResourceLocation> ids, int fixedLevel, boolean devMode) {
        return new CreativeInscriptionActionPayload(ActionType.BATCH_SET_FIXED_LEVEL, Optional.empty(), fixedLevel, devMode, List.copyOf(ids));
    }

    public static CreativeInscriptionActionPayload clearAll() {
        return new CreativeInscriptionActionPayload(ActionType.CLEAR_ALL, Optional.empty(), 0, false, List.of());
    }

    public static CreativeInscriptionActionPayload exportBook() {
        return new CreativeInscriptionActionPayload(ActionType.EXPORT_BOOK, Optional.empty(), 0, false, List.of());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleOnServer(CreativeInscriptionActionPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            // 最高红线：强鉴权（创造模式 + 当前容器确为有效 CreativeInscriptionMenu）
            if (!(context.player() instanceof ServerPlayer player)
                    || !player.isCreative()
                    || !player.getAbilities().instabuild
                    || !(player.containerMenu instanceof CreativeInscriptionMenu menu)
                    || !menu.stillValid(player)) {
                return;
            }
            ArcaneInscriptionBlockEntity blockEntity = menu.getBlockEntity();
            if (blockEntity == null || payload.action() == null) {
                return;
            }

            switch (payload.action()) {
                case SET_LEVEL -> handleSetLevel(player, menu, blockEntity, payload);
                case BATCH_REMOVE -> handleBatchRemove(player, menu, blockEntity, payload.batchIds());
                case CLEAR_ALL -> handleClearAll(player, menu, blockEntity);
                case EXPORT_BOOK -> handleExportBook(player, blockEntity);
                case BATCH_DELTA_LEVEL, BATCH_SET_MAX, BATCH_SET_FIXED_LEVEL ->
                        handleBatchModify(player, menu, blockEntity, payload);
            }
        });
    }

    private static void handleSetLevel(
            ServerPlayer player,
            CreativeInscriptionMenu menu,
            ArcaneInscriptionBlockEntity blockEntity,
            CreativeInscriptionActionPayload payload
    ) {
        ItemStack stack = blockEntity.getTargetItem();
        if (stack.isEmpty() || payload.enchantmentId().isEmpty()) {
            return;
        }

        ServerLevel serverLevel = player.serverLevel();
        ResourceLocation enchId = payload.enchantmentId().get();
        ResourceKey<Enchantment> key = ResourceKey.create(Registries.ENCHANTMENT, enchId);
        Optional<Holder.Reference<Enchantment>> holderOpt =
                serverLevel.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(key);
        if (holderOpt.isEmpty()) {
            return;
        }

        Holder.Reference<Enchantment> holder = holderOpt.get();
        int requestedLevel = payload.targetLevel();

        // 目标等级 <= 0：移除该附魔
        if (requestedLevel <= 0) {
            if (EnchantmentHelper.getEnchantmentsForCrafting(stack).getLevel(holder) <= 0) {
                return;
            }
            EnchantmentHelper.updateEnchantments(stack, mutable -> mutable.removeIf(h -> h.is(key)));
            syncTableAndMenu(blockEntity, menu);
            player.playNotifySound(SoundEvents.GRINDSTONE_USE, SoundSource.PLAYERS, 0.65F, 1.12F);
            return;
        }

        boolean devMode = payload.devMode();
        int maxLevel = Math.max(1, holder.value().getMaxLevel());

        // 常规模式下：普通书自动转化为附魔书并写入 STORED_ENCHANTMENTS
        if (!devMode && stack.is(Items.BOOK)) {
            int clamped = Mth.clamp(requestedLevel, 1, maxLevel);
            ItemStack enchantedBook = EnchantedBookItem.createForEnchantment(new EnchantmentInstance(holder, clamped));
            replacePlainBookWithEnchantedBook(player, blockEntity, stack, enchantedBook);
            syncTableAndMenu(blockEntity, menu);
            player.playNotifySound(SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.7F, 1.08F);
            return;
        }

        if (!devMode) {
            if (!stack.supportsEnchantment(holder)) {
                player.displayClientMessage(
                        Component.translatable("lizi_enchantments.inscription.msg.incompatible")
                                .withStyle(ChatFormatting.RED),
                        true
                );
                return;
            }
            int clamped = Mth.clamp(requestedLevel, 1, maxLevel);
            ensureCanStoreEnchantments(stack);
            EnchantmentHelper.updateEnchantments(stack, mutable -> {
                mutable.removeIf(existing -> !existing.is(key) && !Enchantment.areCompatible(existing, holder));
                mutable.set(holder, clamped);
            });
        } else {
            // 开发者极限测试模式：跳过物品类型与互斥校验，等级严格钳制在 MC 1.21.1 ItemEnchantments 编解码安全上限 [1, 255]
            int clamped = Mth.clamp(requestedLevel, 1, 255);
            ensureCanStoreEnchantments(stack);
            EnchantmentHelper.updateEnchantments(stack, mutable -> mutable.set(holder, clamped));
        }

        syncTableAndMenu(blockEntity, menu);
        player.playNotifySound(SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.7F, devMode ? 1.22F : 1.08F);
    }

    /**
     * 原子处理单包批量调级（{@code BATCH_DELTA_LEVEL} / {@code BATCH_SET_MAX} / {@code BATCH_SET_FIXED_LEVEL}）。
     * <p>
     * 常规模式下逐条校验 {@code supportsEnchantment}、自动移除与其互斥的已有附魔并钳制在 {@code [1, maxLevel]}；
     * 开发者模式下跳过适配与互斥校验，等级钳制在 {@code [1, 255]}。
     */
    private static void handleBatchModify(
            ServerPlayer player,
            CreativeInscriptionMenu menu,
            ArcaneInscriptionBlockEntity blockEntity,
            CreativeInscriptionActionPayload payload
    ) {
        ItemStack stack = blockEntity.getTargetItem();
        List<ResourceLocation> batchIds = payload.batchIds();
        if (stack.isEmpty() || batchIds == null || batchIds.isEmpty()) {
            return;
        }

        boolean devMode = payload.devMode();
        ActionType action = payload.action();
        int deltaOrLevel = payload.targetLevel();
        HolderLookup.RegistryLookup<Enchantment> lookup =
                player.serverLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT);

        boolean anyApplied = false;
        boolean anyRemoved = false;
        int skippedIncompatible = 0;

        for (ResourceLocation enchId : batchIds) {
            ResourceKey<Enchantment> key = ResourceKey.create(Registries.ENCHANTMENT, enchId);
            Optional<Holder.Reference<Enchantment>> holderOpt = lookup.get(key);
            if (holderOpt.isEmpty()) {
                continue;
            }
            Holder.Reference<Enchantment> holder = holderOpt.get();
            int maxLevel = Math.max(1, holder.value().getMaxLevel());
            int cap = devMode ? 255 : maxLevel;
            int currentLv = EnchantmentHelper.getEnchantmentsForCrafting(stack).getLevel(holder);

            int nextLv;
            if (action == ActionType.BATCH_DELTA_LEVEL) {
                if (deltaOrLevel == 0) {
                    continue;
                }
                int raw = currentLv + deltaOrLevel;
                nextLv = raw <= 0 ? 0 : Mth.clamp(raw, 1, cap);
            } else if (action == ActionType.BATCH_SET_MAX) {
                nextLv = maxLevel;
            } else {
                // BATCH_SET_FIXED_LEVEL
                nextLv = deltaOrLevel <= 0 ? 0 : Mth.clamp(deltaOrLevel, 1, cap);
            }

            if (nextLv <= 0) {
                if (currentLv > 0) {
                    EnchantmentHelper.updateEnchantments(stack, mutable -> mutable.removeIf(h -> h.is(key)));
                    anyRemoved = true;
                }
                continue;
            }

            // 常规模式校验物品适配度（普通书/附魔书允许写入全部附魔）
            if (!devMode && !stack.is(Items.BOOK) && !stack.is(Items.ENCHANTED_BOOK) && !stack.supportsEnchantment(holder)) {
                skippedIncompatible++;
                continue;
            }

            // 常规模式下首次向普通书写入附魔时，将 1 本普通书转为附魔书并退回多余堆叠
            if (!devMode && stack.is(Items.BOOK)) {
                ItemStack enchantedBook = new ItemStack(Items.ENCHANTED_BOOK);
                replacePlainBookWithEnchantedBook(player, blockEntity, stack, enchantedBook);
                stack = blockEntity.getTargetItem();
            }

            ensureCanStoreEnchantments(stack);
            final int finalLevel = nextLv;
            if (!devMode) {
                EnchantmentHelper.updateEnchantments(stack, mutable -> {
                    mutable.removeIf(existing -> !existing.is(key) && !Enchantment.areCompatible(existing, holder));
                    mutable.set(holder, finalLevel);
                });
            } else {
                EnchantmentHelper.updateEnchantments(stack, mutable -> mutable.set(holder, finalLevel));
            }
            anyApplied = true;
        }

        if (anyApplied || anyRemoved) {
            syncTableAndMenu(blockEntity, menu);
            if (anyApplied) {
                player.playNotifySound(SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS,
                        0.72F, devMode ? 1.24F : 1.08F);
            } else {
                player.playNotifySound(SoundEvents.GRINDSTONE_USE, SoundSource.PLAYERS, 0.7F, 1.08F);
            }
        } else if (skippedIncompatible > 0) {
            player.displayClientMessage(
                    Component.translatable("lizi_enchantments.inscription.msg.batch_none_compatible")
                            .withStyle(ChatFormatting.RED),
                    true
            );
        }
    }

    private static void handleBatchRemove(
            ServerPlayer player,
            CreativeInscriptionMenu menu,
            ArcaneInscriptionBlockEntity blockEntity,
            List<ResourceLocation> batchIds
    ) {
        ItemStack stack = blockEntity.getTargetItem();
        if (stack.isEmpty() || batchIds == null || batchIds.isEmpty()) {
            return;
        }
        Set<ResourceLocation> toRemove = new HashSet<>(batchIds);
        int beforeCount = EnchantmentHelper.getEnchantmentsForCrafting(stack).size();
        EnchantmentHelper.updateEnchantments(stack, mutable ->
                mutable.removeIf(h -> h.unwrapKey().map(k -> toRemove.contains(k.location())).orElse(false))
        );
        if (EnchantmentHelper.getEnchantmentsForCrafting(stack).size() != beforeCount) {
            syncTableAndMenu(blockEntity, menu);
            player.playNotifySound(SoundEvents.GRINDSTONE_USE, SoundSource.PLAYERS, 0.7F, 1.05F);
        }
    }

    private static void handleClearAll(
            ServerPlayer player,
            CreativeInscriptionMenu menu,
            ArcaneInscriptionBlockEntity blockEntity
    ) {
        ItemStack stack = blockEntity.getTargetItem();
        if (stack.isEmpty() || EnchantmentHelper.getEnchantmentsForCrafting(stack).isEmpty()) {
            return;
        }
        EnchantmentHelper.setEnchantments(stack, ItemEnchantments.EMPTY);
        syncTableAndMenu(blockEntity, menu);
        player.playNotifySound(SoundEvents.GRINDSTONE_USE, SoundSource.PLAYERS, 0.75F, 0.92F);
        player.displayClientMessage(
                Component.translatable("lizi_enchantments.inscription.msg.cleared").withStyle(ChatFormatting.YELLOW),
                true
        );
    }

    private static void handleExportBook(ServerPlayer player, ArcaneInscriptionBlockEntity blockEntity) {
        ItemStack stack = blockEntity.getTargetItem();
        if (stack.isEmpty()) {
            return;
        }
        ItemEnchantments current = EnchantmentHelper.getEnchantmentsForCrafting(stack);
        if (current.isEmpty()) {
            player.displayClientMessage(
                    Component.translatable("lizi_enchantments.inscription.msg.no_enchantments_to_export")
                            .withStyle(ChatFormatting.YELLOW),
                    true
            );
            return;
        }
        ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
        EnchantmentHelper.setEnchantments(book, current);
        player.getInventory().placeItemBackInInventory(book);
        player.getInventory().setChanged();
        player.inventoryMenu.broadcastChanges();
        player.playNotifySound(SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.65F, 1.12F);
        player.displayClientMessage(
                Component.translatable("lizi_enchantments.inscription.msg.exported_book", current.size())
                        .withStyle(ChatFormatting.AQUA),
                true
        );
    }

    private static void replacePlainBookWithEnchantedBook(
            ServerPlayer player,
            ArcaneInscriptionBlockEntity blockEntity,
            ItemStack originalBooks,
            ItemStack enchantedBook
    ) {
        if (originalBooks.getCount() == 1) {
            blockEntity.setTargetItem(enchantedBook);
        } else {
            ItemStack remainder = originalBooks.copyWithCount(originalBooks.getCount() - 1);
            blockEntity.setTargetItem(enchantedBook);
            player.getInventory().placeItemBackInInventory(remainder);
            player.getInventory().setChanged();
            player.inventoryMenu.broadcastChanges();
        }
    }

    private static void ensureCanStoreEnchantments(ItemStack stack) {
        if (!EnchantmentHelper.canStoreEnchantments(stack)) {
            EnchantmentHelper.setEnchantments(stack, ItemEnchantments.EMPTY);
        }
    }

    private static void syncTableAndMenu(ArcaneInscriptionBlockEntity blockEntity, CreativeInscriptionMenu menu) {
        blockEntity.setChanged();
        blockEntity.syncToClient();
        menu.broadcastChanges();
    }
}
