package com.witcheryport.menu;

import com.witcheryport.item.BrewBagItem;
import com.witcheryport.registry.WitcheryMenus;

import net.minecraft.core.NonNullList;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** The brew bag's window (legacy ContainerBrewBag): one row of eight brew slots over the player's inventory. */
public class BrewBagMenu extends AbstractContainerMenu {
    private static final int BAG_END = BrewBagItem.SLOTS;
    private static final int PLAYER_END = BAG_END + 36;

    private final SimpleContainer container;
    private final Player player;
    private final InteractionHand hand;

    /** Client side. */
    public BrewBagMenu(int containerId, Inventory inventory) {
        this(containerId, inventory, InteractionHand.MAIN_HAND);
    }

    public BrewBagMenu(int containerId, Inventory inventory, InteractionHand hand) {
        super(WitcheryMenus.BREW_BAG.get(), containerId);
        this.player = inventory.player;
        this.hand = hand;
        this.container = new SimpleContainer(BrewBagItem.SLOTS) {
            @Override
            public void setChanged() {
                super.setChanged();
                save();
            }
        };
        if (!player.level().isClientSide()) {
            NonNullList<ItemStack> items = BrewBagItem.contents(player.getItemInHand(hand));
            for (int i = 0; i < items.size(); i++) {
                container.setItem(i, items.get(i));
            }
        }
        for (int col = 0; col < BrewBagItem.SLOTS; col++) {
            addSlot(new Slot(container, col, 16 + col * 18, 18) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return BrewBagItem.isBrew(stack);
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
            int slot = col;
            addSlot(new Slot(inventory, col, 8 + col * 18, 161 + offset) {
                @Override
                public boolean mayPickup(Player who) {
                    return !(hand == InteractionHand.MAIN_HAND && slot == inventory.getSelectedSlot());
                }
            });
        }
    }

    private void save() {
        if (player.level().isClientSide()) {
            return;
        }
        ItemStack bag = player.getItemInHand(hand);
        if (bag.getItem() instanceof BrewBagItem) {
            NonNullList<ItemStack> items = NonNullList.withSize(BrewBagItem.SLOTS, ItemStack.EMPTY);
            for (int i = 0; i < items.size(); i++) {
                items.set(i, container.getItem(i));
            }
            BrewBagItem.store(bag, items);
        }
    }

    @Override
    public boolean stillValid(Player player) {
        return player.getItemInHand(hand).getItem() instanceof BrewBagItem;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem() || !BrewBagItem.isBrew(slot.getItem())) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        if (index < BAG_END) {
            if (!moveItemStackTo(stack, BAG_END, PLAYER_END, true)) {
                return ItemStack.EMPTY;
            }
        } else if (!moveItemStackTo(stack, 0, BAG_END, false)) {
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
        save();
    }
}
