package com.witcheryport.menu;

import com.witcheryport.block.entity.SpinningWheelBlockEntity;
import com.witcheryport.brewing.SpinningRecipes;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryMenus;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Slots: 0 fibre, 1 modifier, 2 product, 3 and 4 modifiers, then the player's inventory and hotbar. */
public class SpinningWheelMenu extends AbstractContainerMenu {
    private static final int PLAYER_START = SpinningWheelBlockEntity.SLOT_COUNT;
    private static final int PLAYER_END = PLAYER_START + 36;

    private final Container container;
    private final ContainerData data;
    private final ContainerLevelAccess access;

    /** Client side: backed by an empty container that the server keeps in sync. */
    public SpinningWheelMenu(int containerId, Inventory inventory) {
        this(containerId, inventory, new SimpleContainer(SpinningWheelBlockEntity.SLOT_COUNT), new SimpleContainerData(2));
    }

    public SpinningWheelMenu(int containerId, Inventory inventory, Container container, ContainerData data) {
        super(WitcheryMenus.SPINNING_WHEEL.get(), containerId);
        this.container = container;
        this.data = data;
        this.access = container instanceof SpinningWheelBlockEntity be && be.getLevel() != null
                ? ContainerLevelAccess.create(be.getLevel(), be.getBlockPos()) : ContainerLevelAccess.NULL;
        checkContainerSize(container, SpinningWheelBlockEntity.SLOT_COUNT);
        container.startOpen(inventory.player);

        addSlot(new Slot(container, 0, 56, 20));
        addSlot(new Slot(container, 1, 56, 53));
        addSlot(new ProductSlot(container, SpinningWheelBlockEntity.SLOT_PRODUCT, 118, 21));
        addSlot(new Slot(container, 3, 74, 53));
        addSlot(new Slot(container, 4, 92, 53));
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, col + row * 9 + 9, 8 + col * 18, 84 + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, 8 + col * 18, 142));
        }
        addDataSlots(data);
    }

    public int getCookTime() {
        return data.get(0);
    }

    public int getPowerLevel() {
        return data.get(1);
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, WitcheryBlocks.ALL.get("spinningwheel").get());
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        container.stopOpen(player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack original = ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stack = slot.getItem();
            original = stack.copy();
            if (index < PLAYER_START) {
                if (!moveItemStackTo(stack, PLAYER_START, PLAYER_END, index == SpinningWheelBlockEntity.SLOT_PRODUCT)) {
                    return ItemStack.EMPTY;
                }
                if (index == SpinningWheelBlockEntity.SLOT_PRODUCT) {
                    slot.onQuickCraft(stack, original);
                }
            } else if (SpinningRecipes.isFibre(stack) && moveItemStackTo(stack, 0, 1, false)) {
                // fibre went into the fibre slot
            } else if (SpinningRecipes.isModifier(stack) && (moveItemStackTo(stack, 1, 2, false) || moveItemStackTo(stack, 3, 5, false))) {
                // modifier went into one of the modifier slots
            } else if (index < PLAYER_START + 27) {
                if (!moveItemStackTo(stack, PLAYER_START + 27, PLAYER_END, false)) {
                    return ItemStack.EMPTY;
                }
            } else if (!moveItemStackTo(stack, PLAYER_START, PLAYER_START + 27, false)) {
                return ItemStack.EMPTY;
            }
            if (stack.isEmpty()) {
                slot.setByPlayer(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
            if (stack.getCount() == original.getCount()) {
                return ItemStack.EMPTY;
            }
            slot.onTake(player, stack);
        }
        return original;
    }

    /** The spun product can be taken out but nothing can be put in. */
    private static class ProductSlot extends Slot {
        ProductSlot(Container container, int index, int x, int y) {
            super(container, index, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }
    }
}
