package com.lizi.enchantments.network;

import com.lizi.enchantments.LiziEnchantments;
import io.netty.buffer.ByteBuf;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * 附魔典创造模式快捷操作网络包（Client -> Server）。
 * <p>
 * 允许创造模式玩家在《栗子的附魔典》中对当前推演等级的附魔一键执行：
 * 「附魔至主手」、「获取对应等级附魔书」、「从主手移除」。
 * 服务端严格鉴权（非创造模式静默忽略）并校验注册表与物品兼容性。
 */
public record GrimoireCreativeActionPayload(
        ResourceLocation enchantmentId,
        int level,
        ActionType action
) implements CustomPacketPayload {

    public enum ActionType {
        APPLY_MAIN_HAND,
        GIVE_BOOK,
        REMOVE_MAIN_HAND;

        public static final StreamCodec<ByteBuf, ActionType> STREAM_CODEC = ByteBufCodecs.VAR_INT.map(
                ordinal -> {
                    ActionType[] values = values();
                    return (ordinal >= 0 && ordinal < values.length) ? values[ordinal] : APPLY_MAIN_HAND;
                },
                Enum::ordinal
        );
    }

    public static final CustomPacketPayload.Type<GrimoireCreativeActionPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(
                    LiziEnchantments.MOD_ID, "grimoire_creative_action"));

    public static final StreamCodec<ByteBuf, GrimoireCreativeActionPayload> STREAM_CODEC = StreamCodec.composite(
            ResourceLocation.STREAM_CODEC,
            GrimoireCreativeActionPayload::enchantmentId,
            ByteBufCodecs.VAR_INT,
            GrimoireCreativeActionPayload::level,
            ActionType.STREAM_CODEC,
            GrimoireCreativeActionPayload::action,
            GrimoireCreativeActionPayload::new
    );

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handleOnServer(GrimoireCreativeActionPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer serverPlayer)) {
                return;
            }
            // 1. 强鉴权：严禁信任客户端，非创造模式玩家静默忽略
            if (!serverPlayer.isCreative() || !serverPlayer.getAbilities().instabuild) {
                return;
            }
            if (payload.enchantmentId() == null || payload.action() == null) {
                return;
            }

            // 2. 注册表安全查询与等级钳制
            ServerLevel level = serverPlayer.serverLevel();
            ResourceKey<Enchantment> enchantmentKey = ResourceKey.create(Registries.ENCHANTMENT, payload.enchantmentId());
            Optional<Holder.Reference<Enchantment>> holderOpt =
                    level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(enchantmentKey);
            if (holderOpt.isEmpty()) {
                return;
            }

            Holder.Reference<Enchantment> holder = holderOpt.get();
            int maxLevel = Math.max(1, holder.value().getMaxLevel());
            int clampedLevel = Mth.clamp(payload.level(), 1, maxLevel);

            switch (payload.action()) {
                case APPLY_MAIN_HAND -> handleApplyMainHand(serverPlayer, enchantmentKey, holder, clampedLevel);
                case GIVE_BOOK -> handleGiveBook(serverPlayer, holder, clampedLevel);
                case REMOVE_MAIN_HAND -> handleRemoveMainHand(serverPlayer, enchantmentKey, holder);
            }
        });
    }

    private static void handleApplyMainHand(
            ServerPlayer player,
            ResourceKey<Enchantment> enchantmentKey,
            Holder.Reference<Enchantment> holder,
            int level
    ) {
        ItemStack mainHand = player.getMainHandItem();
        if (mainHand.isEmpty()) {
            player.displayClientMessage(
                    Component.translatable("lizi_enchantments.grimoire.creative.msg.no_item")
                            .withStyle(ChatFormatting.RED),
                    true
            );
            return;
        }

        Component enchFullName = Enchantment.getFullname(holder, level).copy().withStyle(ChatFormatting.GOLD);

        // 普通书可直接转化为对应等级的附魔书
        if (mainHand.is(Items.BOOK)) {
            ItemStack enchantedBook = EnchantedBookItem.createForEnchantment(new EnchantmentInstance(holder, level));
            if (mainHand.getCount() == 1) {
                player.setItemInHand(InteractionHand.MAIN_HAND, enchantedBook);
            } else {
                mainHand.shrink(1);
                player.getInventory().placeItemBackInInventory(enchantedBook);
            }
            syncPlayerInventory(player);
            player.playNotifySound(SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.7F, 1.08F);
            player.displayClientMessage(
                    Component.translatable("lizi_enchantments.grimoire.creative.msg.applied", enchFullName)
                            .withStyle(ChatFormatting.GREEN),
                    true
            );
            return;
        }

        if (!mainHand.supportsEnchantment(holder)) {
            player.displayClientMessage(
                    Component.translatable("lizi_enchantments.grimoire.creative.msg.incompatible")
                            .withStyle(ChatFormatting.RED),
                    true
            );
            return;
        }

        if (!EnchantmentHelper.canStoreEnchantments(mainHand)) {
            EnchantmentHelper.setEnchantments(mainHand, ItemEnchantments.EMPTY);
        }
        // 自动移除与目标附魔互斥的已有附魔后再写入，方便创造模式一键切换互斥战技
        EnchantmentHelper.updateEnchantments(mainHand, mutable -> {
            mutable.removeIf(existing -> !existing.is(enchantmentKey) && !Enchantment.areCompatible(existing, holder));
            mutable.set(holder, level);
        });

        syncPlayerInventory(player);
        player.playNotifySound(SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.7F, 1.08F);
        player.displayClientMessage(
                Component.translatable("lizi_enchantments.grimoire.creative.msg.applied", enchFullName)
                        .withStyle(ChatFormatting.GREEN),
                true
        );
    }

    private static void handleGiveBook(
            ServerPlayer player,
            Holder.Reference<Enchantment> holder,
            int level
    ) {
        ItemStack book = EnchantedBookItem.createForEnchantment(new EnchantmentInstance(holder, level));
        player.getInventory().placeItemBackInInventory(book);
        syncPlayerInventory(player);
        player.playNotifySound(SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.65F, 1.12F);
        Component enchFullName = Enchantment.getFullname(holder, level).copy().withStyle(ChatFormatting.GOLD);
        player.displayClientMessage(
                Component.translatable("lizi_enchantments.grimoire.creative.msg.book_given", enchFullName)
                        .withStyle(ChatFormatting.AQUA),
                true
        );
    }

    private static void handleRemoveMainHand(
            ServerPlayer player,
            ResourceKey<Enchantment> enchantmentKey,
            Holder.Reference<Enchantment> holder
    ) {
        ItemStack mainHand = player.getMainHandItem();
        if (mainHand.isEmpty()) {
            player.displayClientMessage(
                    Component.translatable("lizi_enchantments.grimoire.creative.msg.no_item")
                            .withStyle(ChatFormatting.RED),
                    true
            );
            return;
        }

        if (EnchantmentHelper.getEnchantmentsForCrafting(mainHand).getLevel(holder) <= 0) {
            player.displayClientMessage(
                    Component.translatable("lizi_enchantments.grimoire.creative.msg.not_present")
                            .withStyle(ChatFormatting.YELLOW),
                    true
            );
            return;
        }

        EnchantmentHelper.updateEnchantments(mainHand, mutable -> mutable.removeIf(h -> h.is(enchantmentKey)));
        syncPlayerInventory(player);
        player.playNotifySound(SoundEvents.GRINDSTONE_USE, SoundSource.PLAYERS, 0.7F, 1.1F);
        Component enchName = holder.value().description().copy().withStyle(ChatFormatting.GOLD);
        player.displayClientMessage(
                Component.translatable("lizi_enchantments.grimoire.creative.msg.removed", enchName)
                        .withStyle(ChatFormatting.YELLOW),
                true
        );
    }

    private static void syncPlayerInventory(ServerPlayer player) {
        player.getInventory().setChanged();
        player.inventoryMenu.broadcastChanges();
    }
}
