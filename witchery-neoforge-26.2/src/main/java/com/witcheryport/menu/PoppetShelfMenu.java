package com.witcheryport.menu;

import com.witcheryport.block.entity.PoppetShelfBlockEntity;
import com.witcheryport.item.PoppetItem;
import com.witcheryport.registry.WitcheryMenus;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** The poppet shelf's window (legacy: the chest window of TileEntityPoppetShelf): one row of nine poppet slots. */
public class PoppetShelfMenu extends AbstractContainerMenu {
    private static final int SHELF_END = PoppetShelfBlockEntity.SIZE;
    private static final int PLAYER_END = SHELF_END + 36;

    private final Container shelf;

    /** Client side. */
    public PoppetShelfMenu(int containerId, Inventory inventory) {
        this(containerId, inventory, new SimpleContainer(PoppetShelfBlockEntity.SIZE) {
            @Override
            public int getMaxStackSize() {
                return 1;
            }
        });
    }

    public PoppetShelfMenu(int containerId, Inventory inventory, Container shelf) {
        super(WitcheryMenus.POPPET_SHELF.get(), containerId);
        checkContainerSize(shelf, PoppetShelfBlockEntity.SIZE);
        this.shelf = shelf;
        shelf.startOpen(inventory.player);
        for (int col = 0; col < PoppetShelfBlockEntity.SIZE; col++) {
            addSlot(new Slot(shelf, col, 8 + col * 18, 18) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return isPoppet(stack);
                }
            });
        }
        int offset = (1 - 4) * 18;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, col + row * 9 + 9, 8 + col * 18, 103 + row * 18 + offset));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, 8 + col * 18, 161 + offset));
        }
    }

    public static boolean isPoppet(ItemStack stack) {
        return PoppetItem.typeOf(stack) != null;
    }

    @Override
    public boolean stillValid(Player player) {
        return shelf.stillValid(player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        if (index < SHELF_END) {
            if (!moveItemStackTo(stack, SHELF_END, PLAYER_END, true)) {
                return ItemStack.EMPTY;
            }
        } else if (!isPoppet(stack) || !moveItemStackTo(stack, 0, SHELF_END, false)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return copy;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        shelf.stopOpen(player);
    }
}
