package com.lizi.enchantments.menu;

import com.lizi.enchantments.block.entity.ArcaneInscriptionBlockEntity;
import com.lizi.enchantments.registry.ModBlocks;
import com.lizi.enchantments.registry.ModMenus;
import java.util.function.BooleanSupplier;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;

/**
 * 秘传铭刻台「生存模式」独立容器菜单（物理隔离于创造菜单，复用 5 格方块实体容器）。
 * <p>
 * 三大页签（{@link SurvivalTab#INSCRIBE} / {@link SurvivalTab#UPGRADE} / {@link SurvivalTab#STRIP}）
 * 各自绑定独立的 {@link Slot} 坐标并通过 {@link Slot#isActive()} 动态显隐，共享底层 5 格
 * {@link ArcaneInscriptionBlockEntity#getInventory()}，无需反射修改 {@code Slot.x/y} 且完全兼容原版同步：
 * <ul>
 *     <li>{@code 0..3}：铭刻页签（槽 0 目标、槽 1 密卷、槽 2~3 特性材料）；</li>
 *     <li>{@code 4..8}：升阶页签（槽 0 中心目标、槽 1~4 四周星阵）；</li>
 *     <li>{@code 9..11}：剥离页签（槽 0 待剥离装备、槽 1 普通书、槽 2 仅可取出的输出附魔书）；</li>
 *     <li>{@code 12..38}：玩家主背包（27 格）；{@code 39..47}：玩家快捷栏（9 格）。</li>
 * </ul>
 */
public class SurvivalInscriptionMenu extends AbstractContainerMenu {

    public enum SurvivalTab {
        INSCRIBE,
        UPGRADE,
        STRIP;

        public static SurvivalTab byOrdinal(int ordinal) {
            SurvivalTab[] values = values();
            return (ordinal >= 0 && ordinal < values.length) ? values[ordinal] : INSCRIBE;
        }
    }

    // 菜单槽位区间常量
    public static final int INSCRIBE_START = 0;
    public static final int INSCRIBE_END = 4;   // 0,1,2,3 -> handler 0,1,2,3
    public static final int UPGRADE_START = 4;
    public static final int UPGRADE_END = 9;    // 4..8 -> handler 0..4
    public static final int STRIP_START = 9;
    public static final int STRIP_END = 12;     // 9..11 -> handler 0,1,2 (11 为仅输出槽)
    public static final int PLAYER_INV_START = 12;
    public static final int PLAYER_HOTBAR_START = PLAYER_INV_START + 27; // 39
    public static final int TOTAL_MENU_SLOTS = PLAYER_HOTBAR_START + 9;  // 48

    // 384x232 暗蓝星辉布局坐标（左侧 172px 祭坛 + 玩家背包，右侧 194px 列表 + 底部执行面板）
    public static final int INSCRIBE_TARGET_X = 84;
    public static final int INSCRIBE_TARGET_Y = 52;
    public static final int INSCRIBE_SCROLL_X = 44;
    public static final int INSCRIBE_SCROLL_Y = 94;
    public static final int INSCRIBE_MAT1_X = 84;
    public static final int INSCRIBE_MAT1_Y = 94;
    public static final int INSCRIBE_MAT2_X = 124;
    public static final int INSCRIBE_MAT2_Y = 94;

    public static final int UPGRADE_CENTER_X = 84;
    public static final int UPGRADE_CENTER_Y = 74;
    public static final int[] UPGRADE_STAR_X = {84, 122, 84, 46}; // 上、右、下、左
    public static final int[] UPGRADE_STAR_Y = {45, 74, 103, 74};

    public static final int STRIP_TARGET_X = 42;
    public static final int STRIP_TARGET_Y = 74;
    public static final int STRIP_BOOK_X = 84;
    public static final int STRIP_BOOK_Y = 74;
    public static final int STRIP_OUTPUT_X = 126;
    public static final int STRIP_OUTPUT_Y = 74;

    public static final int PLAYER_INV_X = 11;
    public static final int PLAYER_INV_Y = 144;
    public static final int PLAYER_HOTBAR_Y = 202;

    private final Level level;
    private final BlockPos blockPos;
    @Nullable
    private final ArcaneInscriptionBlockEntity blockEntity;
    private final ItemStackHandler handler;
    private SurvivalTab currentTab = SurvivalTab.INSCRIBE;

    public SurvivalInscriptionMenu(int containerId, Inventory playerInventory, RegistryFriendlyByteBuf extraData) {
        this(containerId, playerInventory, extraData.readBlockPos());
    }

    private SurvivalInscriptionMenu(int containerId, Inventory playerInventory, BlockPos pos) {
        this(containerId, playerInventory, pos, resolveBlockEntity(playerInventory.player.level(), pos));
    }

    public SurvivalInscriptionMenu(int containerId, Inventory playerInventory, ArcaneInscriptionBlockEntity blockEntity) {
        this(containerId, playerInventory, blockEntity.getBlockPos(), blockEntity);
    }

    private SurvivalInscriptionMenu(
            int containerId,
            Inventory playerInventory,
            BlockPos pos,
            @Nullable ArcaneInscriptionBlockEntity blockEntity
    ) {
        super(ModMenus.SURVIVAL_INSCRIPTION_MENU.get(), containerId);
        this.level = playerInventory.player.level();
        this.blockPos = pos;
        this.blockEntity = blockEntity;
        this.handler = blockEntity != null
                ? blockEntity.getInventory()
                : new ItemStackHandler(ArcaneInscriptionBlockEntity.TOTAL_SLOTS);

        // 1. 页签一：铭刻（槽位 0..3 -> handler 0..3）
        this.addSlot(new TabBoundSlot(this.handler, 0, INSCRIBE_TARGET_X, INSCRIBE_TARGET_Y,
                () -> this.currentTab == SurvivalTab.INSCRIBE, true, null));
        this.addSlot(new TabBoundSlot(this.handler, 1, INSCRIBE_SCROLL_X, INSCRIBE_SCROLL_Y,
                () -> this.currentTab == SurvivalTab.INSCRIBE, true, null));
        this.addSlot(new TabBoundSlot(this.handler, 2, INSCRIBE_MAT1_X, INSCRIBE_MAT1_Y,
                () -> this.currentTab == SurvivalTab.INSCRIBE, true, null));
        this.addSlot(new TabBoundSlot(this.handler, 3, INSCRIBE_MAT2_X, INSCRIBE_MAT2_Y,
                () -> this.currentTab == SurvivalTab.INSCRIBE, true, null));

        // 2. 页签二：升阶（槽位 4..8 -> handler 0..4，1 中心 + 四周星阵 4 槽）
        this.addSlot(new TabBoundSlot(this.handler, 0, UPGRADE_CENTER_X, UPGRADE_CENTER_Y,
                () -> this.currentTab == SurvivalTab.UPGRADE, true, null));
        for (int i = 0; i < 4; i++) {
            this.addSlot(new TabBoundSlot(this.handler, i + 1, UPGRADE_STAR_X[i], UPGRADE_STAR_Y[i],
                    () -> this.currentTab == SurvivalTab.UPGRADE, true, null));
        }

        // 3. 页签三：剥离（槽位 9..11 -> handler 0, 1, 2；槽位 11 仅允许取出不可放入）
        this.addSlot(new TabBoundSlot(this.handler, 0, STRIP_TARGET_X, STRIP_TARGET_Y,
                () -> this.currentTab == SurvivalTab.STRIP, true, null));
        this.addSlot(new TabBoundSlot(this.handler, 1, STRIP_BOOK_X, STRIP_BOOK_Y,
                () -> this.currentTab == SurvivalTab.STRIP, true, stack -> stack.is(Items.BOOK)));
        this.addSlot(new TabBoundSlot(this.handler, 2, STRIP_OUTPUT_X, STRIP_OUTPUT_Y,
                () -> this.currentTab == SurvivalTab.STRIP, false, null));

        // 4. 玩家主背包（槽位 12..38）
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

        // 5. 玩家快捷栏（槽位 39..47）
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

    public ItemStackHandler getInventoryHandler() {
        return this.handler;
    }

    public BlockPos getBlockPos() {
        return this.blockPos;
    }

    public SurvivalTab getCurrentTab() {
        return this.currentTab;
    }

    public void setCurrentTab(SurvivalTab tab) {
        if (tab != null) {
            this.currentTab = tab;
        }
    }

    public ItemStack getTargetItem() {
        return this.handler.getStackInSlot(ArcaneInscriptionBlockEntity.SLOT_TARGET);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= this.slots.size()) {
            return ItemStack.EMPTY;
        }
        Slot slot = this.slots.get(index);
        if (!slot.isActive() || !slot.hasItem()) {
            return ItemStack.EMPTY;
        }

        ItemStack sourceStack = slot.getItem();
        ItemStack copy = sourceStack.copy();

        if (index < PLAYER_INV_START) {
            // 当前页签激活容器槽 -> 玩家 36 格背包
            if (!this.moveItemStackTo(sourceStack, PLAYER_INV_START, TOTAL_MENU_SLOTS, true)) {
                return ItemStack.EMPTY;
            }
        } else if (index < TOTAL_MENU_SLOTS) {
            // 玩家背包 -> 仅向当前页签激活的容器槽转移
            boolean moved = switch (this.currentTab) {
                case INSCRIBE -> this.moveItemStackTo(sourceStack, INSCRIBE_START, INSCRIBE_END, false);
                case UPGRADE -> this.moveItemStackTo(sourceStack, UPGRADE_START, UPGRADE_END, false);
                case STRIP -> {
                    // 剥离页签：普通书优先移入槽位 10（书本槽），其余装备移入槽位 9（目标槽）；槽位 11 仅输出不放入
                    if (sourceStack.is(Items.BOOK)) {
                        yield this.moveItemStackTo(sourceStack, STRIP_START + 1, STRIP_START + 2, false);
                    }
                    yield this.moveItemStackTo(sourceStack, STRIP_START, STRIP_START + 1, false);
                }
            };
            if (!moved) {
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

    /**
     * 页签动态绑定槽位：隐藏时 {@link #isActive()} 返回 {@code false} 且禁止存取，
     * 防止客户端隐藏槽被越权交互或误触。
     */
    private static final class TabBoundSlot extends SlotItemHandler {
        private final BooleanSupplier activeSupplier;
        private final boolean allowPlace;
        @Nullable
        private final java.util.function.Predicate<ItemStack> extraFilter;

        TabBoundSlot(
                ItemStackHandler itemHandler,
                int index,
                int xPosition,
                int yPosition,
                BooleanSupplier activeSupplier,
                boolean allowPlace,
                @Nullable java.util.function.Predicate<ItemStack> extraFilter
        ) {
            super(itemHandler, index, xPosition, yPosition);
            this.activeSupplier = activeSupplier;
            this.allowPlace = allowPlace;
            this.extraFilter = extraFilter;
        }

        @Override
        public boolean isActive() {
            return this.activeSupplier.getAsBoolean();
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            if (!this.isActive() || !this.allowPlace) {
                return false;
            }
            if (this.extraFilter != null && !this.extraFilter.test(stack)) {
                return false;
            }
            return super.mayPlace(stack);
        }

        @Override
        public boolean mayPickup(Player playerIn) {
            return this.isActive() && super.mayPickup(playerIn);
        }
    }
}
