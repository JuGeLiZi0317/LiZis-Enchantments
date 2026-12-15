package com.lizi.enchantments.menu;

import com.lizi.enchantments.block.entity.ArcaneInscriptionBlockEntity;
import com.lizi.enchantments.registry.ModBlocks;
import com.lizi.enchantments.registry.ModMenus;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;

/**
 * 秘传铭刻台「创造模式 + 开发者极限测试」独立容器菜单。
 * <p>
 * 槽位布局：
 * <ul>
 *     <li>{@code 0}：方块实体槽位 0（目标装备/书本槽）；</li>
 *     <li>{@code 1..27}：玩家主背包（27 格）；</li>
 *     <li>{@code 28..36}：玩家快捷栏（9 格）。</li>
 * </ul>
 */
public class CreativeInscriptionMenu extends AbstractContainerMenu {
    public static final int SLOT_TARGET_INDEX = 0;
    public static final int PLAYER_INV_START = 1;
    public static final int PLAYER_HOTBAR_START = 28;
    public static final int TOTAL_MENU_SLOTS = 37;

    public static final int TARGET_SLOT_X = 82;
    public static final int TARGET_SLOT_Y = 42;
    public static final int PLAYER_INV_X = 11;
    public static final int PLAYER_INV_Y = 146;
    public static final int PLAYER_HOTBAR_Y = 204;

    private final Level level;
    private final BlockPos blockPos;
    @Nullable
    private final ArcaneInscriptionBlockEntity blockEntity;

    /** 客户端构造器（通过 {@code IMenuTypeExtension.create} 接收服务端写入的 {@link BlockPos}）。 */
    public CreativeInscriptionMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, extraData.readBlockPos());
    }

    private CreativeInscriptionMenu(int containerId, Inventory playerInventory, BlockPos pos) {
        this(containerId, playerInventory, pos, resolveBlockEntity(playerInventory.player.level(), pos));
    }

    /** 服务端构造器。 */
    public CreativeInscriptionMenu(int containerId, Inventory playerInventory, ArcaneInscriptionBlockEntity blockEntity) {
        this(containerId, playerInventory, blockEntity.getBlockPos(), blockEntity);
    }

    private CreativeInscriptionMenu(
            int containerId,
            Inventory playerInventory,
            BlockPos pos,
            @Nullable ArcaneInscriptionBlockEntity blockEntity
    ) {
        super(ModMenus.CREATIVE_INSCRIPTION_MENU.get(), containerId);
        this.level = playerInventory.player.level();
        this.blockPos = pos;
        this.blockEntity = blockEntity;

        ItemStackHandler handler = blockEntity != null
                ? blockEntity.getInventory()
                : new ItemStackHandler(ArcaneInscriptionBlockEntity.TOTAL_SLOTS);

        // 槽位 0：目标装备/书本槽
        this.addSlot(new SlotItemHandler(handler, ArcaneInscriptionBlockEntity.SLOT_TARGET, TARGET_SLOT_X, TARGET_SLOT_Y));

        // 槽位 1..27：玩家主背包
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(
                        playerInventory,
                        col + row * 9 + 9,
                        PLAYER_INV_X + col * 18,
                        PLAYER_INV_Y + row * 18
                ));
            }
        }

        // 槽位 28..36：玩家快捷栏
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(
                    playerInventory,
                    col,
                    PLAYER_INV_X + col * 18,
                    PLAYER_HOTBAR_Y
            ));
        }
    }

    @Nullable
    private static ArcaneInscriptionBlockEntity resolveBlockEntity(Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof ArcaneInscriptionBlockEntity be ? be : null;
    }

    @Nullable
    public ArcaneInscriptionBlockEntity getBlockEntity() {
        return this.blockEntity;
    }

    public BlockPos getBlockPos() {
        return this.blockPos;
    }

    public ItemStack getTargetItem() {
        return this.slots.get(SLOT_TARGET_INDEX).getItem();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= this.slots.size()) {
            return ItemStack.EMPTY;
        }
        Slot slot = this.slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }

        ItemStack sourceStack = slot.getItem();
        ItemStack copy = sourceStack.copy();

        if (index == SLOT_TARGET_INDEX) {
            // 从目标槽移回玩家背包/快捷栏
            if (!this.moveItemStackTo(sourceStack, PLAYER_INV_START, TOTAL_MENU_SLOTS, true)) {
                return ItemStack.EMPTY;
            }
        } else if (index >= PLAYER_INV_START && index < TOTAL_MENU_SLOTS) {
            // 优先移入目标槽 0；若目标槽已占用，则在主背包与快捷栏之间切换
            if (!this.moveItemStackTo(sourceStack, SLOT_TARGET_INDEX, SLOT_TARGET_INDEX + 1, false)) {
                if (index < PLAYER_HOTBAR_START) {
                    if (!this.moveItemStackTo(sourceStack, PLAYER_HOTBAR_START, TOTAL_MENU_SLOTS, false)) {
                        return ItemStack.EMPTY;
                    }
                } else if (!this.moveItemStackTo(sourceStack, PLAYER_INV_START, PLAYER_HOTBAR_START, false)) {
                    return ItemStack.EMPTY;
                }
            }
        } else {
            return ItemStack.EMPTY;
        }

        if (sourceStack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }

        if (sourceStack.getCount() == copy.getCount()) {
            return ItemStack.EMPTY;
        }
        slot.onTake(player, sourceStack);
        return copy;
    }

    @Override
    public boolean stillValid(Player player) {
        return this.level.getBlockState(this.blockPos).is(ModBlocks.ARCANE_INSCRIPTION_TABLE.get())
                && player.distanceToSqr(Vec3.atCenterOf(this.blockPos)) <= 64.0D;
    }
}
