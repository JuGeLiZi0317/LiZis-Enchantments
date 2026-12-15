package com.lizi.enchantments.block.entity;

import com.lizi.enchantments.registry.ModBlockEntities;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * 秘传铭刻台方块实体（lizi_enchantments:arcane_inscription_table）。
 * <p>
 * 内置 5 格 {@link ItemStackHandler}（向下兼容读取旧存档的 4 格 NBT 数据）：
 * <ul>
 *     <li>槽位 0：双模式共享的中心目标装备/书本槽，变动时立即同步至客户端供悬浮渲染器展示；</li>
 *     <li>槽位 1~4：生存模式三大页签复用的触媒/星阵/剥离输出辅助槽。</li>
 * </ul>
 */
public class ArcaneInscriptionBlockEntity extends BlockEntity {
    public static final int SLOT_TARGET = 0;
    public static final int TOTAL_SLOTS = 5;
    private static final String TAG_INVENTORY = "Inventory";

    private final ItemStackHandler inventory = new ItemStackHandler(TOTAL_SLOTS) {
        @Override
        protected void onContentsChanged(int slot) {
            ArcaneInscriptionBlockEntity.this.setChanged();
            if (slot == SLOT_TARGET) {
                ArcaneInscriptionBlockEntity.this.syncToClient();
            }
        }
    };

    public ArcaneInscriptionBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.ARCANE_INSCRIPTION_TABLE.get(), pos, state);
    }

    public ItemStackHandler getInventory() {
        return this.inventory;
    }

    public ItemStack getTargetItem() {
        return this.inventory.getStackInSlot(SLOT_TARGET);
    }

    public void setTargetItem(ItemStack stack) {
        this.inventory.setStackInSlot(SLOT_TARGET, stack);
    }

    /**
     * 主动将当前方块实体数据广播给追踪区块的客户端（用于更新台面悬浮物品及附魔光效）。
     */
    public void syncToClient() {
        if (this.level != null && !this.level.isClientSide()) {
            BlockState state = this.getBlockState();
            this.level.sendBlockUpdated(this.worldPosition, state, state, Block.UPDATE_ALL);
        }
    }

    /**
     * 方块破坏时将全部 5 个槽位的物品安全掉落至世界。
     */
    public void dropContents(Level level, BlockPos pos) {
        for (int i = 0; i < this.inventory.getSlots(); i++) {
            ItemStack stack = this.inventory.getStackInSlot(i);
            if (!stack.isEmpty()) {
                Containers.dropItemStack(level, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, stack);
                this.inventory.setStackInSlot(i, ItemStack.EMPTY);
            }
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.contains(TAG_INVENTORY)) {
            // 兼容读取旧版 4 格存档：在反序列化前将 Size 补齐至至少 TOTAL_SLOTS，避免 ItemStackHandler 缩容越界
            CompoundTag invTag = tag.getCompound(TAG_INVENTORY).copy();
            int savedSize = invTag.contains("Size") ? invTag.getInt("Size") : TOTAL_SLOTS;
            invTag.putInt("Size", Math.max(TOTAL_SLOTS, savedSize));
            this.inventory.deserializeNBT(registries, invTag);
            if (this.inventory.getSlots() != TOTAL_SLOTS) {
                ItemStack[] backup = new ItemStack[TOTAL_SLOTS];
                for (int i = 0; i < TOTAL_SLOTS; i++) {
                    backup[i] = i < this.inventory.getSlots() ? this.inventory.getStackInSlot(i).copy() : ItemStack.EMPTY;
                }
                this.inventory.setSize(TOTAL_SLOTS);
                for (int i = 0; i < TOTAL_SLOTS; i++) {
                    this.inventory.setStackInSlot(i, backup[i]);
                }
            }
        }
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put(TAG_INVENTORY, this.inventory.serializeNBT(registries));
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return this.saveWithoutMetadata(registries);
    }

    @Nullable
    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
