package com.witcheryport.menu;

import com.witcheryport.block.entity.DistilleryBlockEntity;
import com.witcheryport.brewing.DistilleryRecipes;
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

/** Slots of the distillery screen: 0-1 ingredients, 2 clay jars, 3-6 products, then the player's inventory and hotbar. */
public class DistilleryMenu extends AbstractContainerMenu {
    private static final int PLAYER_INVENTORY_START = DistilleryBlockEntity.SLOT_COUNT;
    private static final int PLAYER_INVENTORY_END = PLAYER_INVENTORY_START + 36;

    private final Container container;
    private final ContainerData data;
    private final ContainerLevelAccess access;

    /** Client side: backed by an empty container that the server keeps in sync. */
    public DistilleryMenu(int containerId, Inventory inventory) {
        this(containerId, inventory, new SimpleContainer(DistilleryBlockEntity.SLOT_COUNT), new SimpleContainerData(2));
    }

    public DistilleryMenu(int containerId, Inventory inventory, Container container, ContainerData data) {
        super(WitcheryMenus.DISTILLERY.get(), containerId);
        this.container = container;
        this.data = data;
        this.access = container instanceof DistilleryBlockEntity be && be.getLevel() != null
                ? ContainerLevelAccess.create(be.getLevel(), be.getBlockPos()) : ContainerLevelAccess.NULL;
        checkContainerSize(container, DistilleryBlockEntity.SLOT_COUNT);
        container.startOpen(inventory.player);

        addSlot(new InputSlot(container, 0, 48, 16));
        addSlot(new InputSlot(container, 1, 48, 34));
        addSlot(new InputSlot(container, DistilleryBlockEntity.SLOT_JARS, 48, 54));
        addSlot(new OutputSlot(container, 3, 110, 16));
        addSlot(new OutputSlot(container, 4, 128, 16));
        addSlot(new OutputSlot(container, 5, 110, 34));
        addSlot(new OutputSlot(container, 6, 128, 34));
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
        return stillValid(access, player, WitcheryBlocks.ALL.get("distilleryidle").get());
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
            if (index >= DistilleryBlockEntity.FIRST_OUTPUT && index < PLAYER_INVENTORY_START) {
                // products go to the player, preferring the end of the hotbar like furnaces
                if (!moveItemStackTo(stack, PLAYER_INVENTORY_START, PLAYER_INVENTORY_END, true)) {
                    return ItemStack.EMPTY;
                }
                slot.onQuickCraft(stack, original);
            } else if (index < DistilleryBlockEntity.FIRST_OUTPUT) {
                if (!moveItemStackTo(stack, PLAYER_INVENTORY_START, PLAYER_INVENTORY_END, false)) {
                    return ItemStack.EMPTY;
                }
            } else if (DistilleryBlockEntity.isClayJar(stack)) {
                if (!moveItemStackTo(stack, DistilleryBlockEntity.SLOT_JARS, DistilleryBlockEntity.SLOT_JARS + 1, false)) {
                    return ItemStack.EMPTY;
                }
            } else if (DistilleryRecipes.isIngredient(stack)) {
                if (!moveItemStackTo(stack, 0, 2, false)) {
                    return ItemStack.EMPTY;
                }
            } else if (index < PLAYER_INVENTORY_START + 27) {
                if (!moveItemStackTo(stack, PLAYER_INVENTORY_START + 27, PLAYER_INVENTORY_END, false)) {
                    return ItemStack.EMPTY;
                }
            } else if (!moveItemStackTo(stack, PLAYER_INVENTORY_START, PLAYER_INVENTORY_START + 27, false)) {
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

    /** Takes only what the distillery accepts: ingredients, or in the jar slot empty clay jars. */
    private static class InputSlot extends Slot {
        InputSlot(Container container, int index, int x, int y) {
            super(container, index, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return container.canPlaceItem(getContainerSlot(), stack);
        }
    }

    /** Products can be taken out but nothing can be put in. */
    private static class OutputSlot extends Slot {
        OutputSlot(Container container, int index, int x, int y) {
            super(container, index, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }
    }
}
