package com.witcheryport.menu;

import com.witcheryport.block.entity.WitchesOvenBlockEntity;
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

/** Slots: 0 input, 1 fuel, 2 product, 3 by-product, 4 empty clay jars, then the player's inventory and hotbar. */
public class WitchesOvenMenu extends AbstractContainerMenu {
    private static final int PLAYER_START = WitchesOvenBlockEntity.SLOT_COUNT;
    private static final int PLAYER_END = PLAYER_START + 36;

    private final Container container;
    private final ContainerData data;
    private final ContainerLevelAccess access;

    /** Client side: backed by an empty container that the server keeps in sync. */
    public WitchesOvenMenu(int containerId, Inventory inventory) {
        this(containerId, inventory, new SimpleContainer(WitchesOvenBlockEntity.SLOT_COUNT), new SimpleContainerData(4));
    }

    public WitchesOvenMenu(int containerId, Inventory inventory, Container container, ContainerData data) {
        super(WitcheryMenus.WITCHES_OVEN.get(), containerId);
        this.container = container;
        this.data = data;
        this.access = container instanceof WitchesOvenBlockEntity be && be.getLevel() != null
                ? ContainerLevelAccess.create(be.getLevel(), be.getBlockPos()) : ContainerLevelAccess.NULL;
        checkContainerSize(container, WitchesOvenBlockEntity.SLOT_COUNT);
        container.startOpen(inventory.player);

        addSlot(new RuleSlot(container, WitchesOvenBlockEntity.SLOT_INPUT, 56, 17));
        addSlot(new RuleSlot(container, WitchesOvenBlockEntity.SLOT_FUEL, 56, 53));
        addSlot(new TakeOnlySlot(container, WitchesOvenBlockEntity.SLOT_PRODUCT, 118, 21));
        addSlot(new TakeOnlySlot(container, WitchesOvenBlockEntity.SLOT_BY_PRODUCT, 118, 53));
        addSlot(new RuleSlot(container, WitchesOvenBlockEntity.SLOT_JARS, 83, 53));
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

    public int getBurnTime() {
        return data.get(0);
    }

    public int getBurnDuration() {
        return data.get(1);
    }

    public int getCookTime() {
        return data.get(2);
    }

    public int getCookTotal() {
        return data.get(3);
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, WitcheryBlocks.ALL.get("witchesovenidle").get());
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
                boolean fromOutput = index == WitchesOvenBlockEntity.SLOT_PRODUCT || index == WitchesOvenBlockEntity.SLOT_BY_PRODUCT;
                if (!moveItemStackTo(stack, PLAYER_START, PLAYER_END, fromOutput)) {
                    return ItemStack.EMPTY;
                }
                if (fromOutput) {
                    slot.onQuickCraft(stack, original);
                }
            } else {
                // try the slots in the order the legacy oven did: jars, fuel, input
                boolean moved = (WitchesOvenBlockEntity.isClayJar(stack) && moveItemStackTo(stack, WitchesOvenBlockEntity.SLOT_JARS, WitchesOvenBlockEntity.SLOT_JARS + 1, false))
                        || (container.canPlaceItem(WitchesOvenBlockEntity.SLOT_FUEL, stack) && moveItemStackTo(stack, WitchesOvenBlockEntity.SLOT_FUEL, WitchesOvenBlockEntity.SLOT_FUEL + 1, false))
                        || (container.canPlaceItem(WitchesOvenBlockEntity.SLOT_INPUT, stack) && moveItemStackTo(stack, WitchesOvenBlockEntity.SLOT_INPUT, WitchesOvenBlockEntity.SLOT_INPUT + 1, false));
                if (!moved) {
                    if (index < PLAYER_START + 27) {
                        if (!moveItemStackTo(stack, PLAYER_START + 27, PLAYER_END, false)) {
                            return ItemStack.EMPTY;
                        }
                    } else if (!moveItemStackTo(stack, PLAYER_START, PLAYER_START + 27, false)) {
                        return ItemStack.EMPTY;
                    }
                }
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

    /** Accepts only what the oven accepts in that slot (fuel, jars, bakeable input). */
    private static class RuleSlot extends Slot {
        RuleSlot(Container container, int index, int x, int y) {
            super(container, index, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return container.canPlaceItem(getContainerSlot(), stack);
        }
    }

    /** Products can be taken out but nothing can be put in. */
    private static class TakeOnlySlot extends Slot {
        TakeOnlySlot(Container container, int index, int x, int y) {
            super(container, index, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }
    }
}
