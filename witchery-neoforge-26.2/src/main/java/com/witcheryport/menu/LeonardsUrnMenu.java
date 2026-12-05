package com.witcheryport.menu;

import com.witcheryport.item.LeonardsUrnItem;
import com.witcheryport.registry.WitcheryMenus;

import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;

/** The server binds the menu to the exact stack that opened it. */
public final class LeonardsUrnMenu extends AbstractContainerMenu {
    private static final int[] SLOT_X = {80, 80, 103, 56};
    private static final int[] SLOT_Y = {22, 70, 46, 46};
    private final int capacity;
    private final int lockedSlot;
    private final Inventory inventory;
    private final ItemStack urn;
    private ItemContainerContents savedContents;

    public LeonardsUrnMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(id, inventory, buffer.readEnum(InteractionHand.class), ItemStack.EMPTY, buffer.readUnsignedByte());
    }

    public LeonardsUrnMenu(int id, Inventory inventory, InteractionHand hand, ItemStack urn) {
        this(id, inventory, hand, urn, LeonardsUrnItem.capacity(urn));
    }

    private LeonardsUrnMenu(int id, Inventory inventory, InteractionHand hand, ItemStack urn, int capacity) {
        super(WitcheryMenus.LEONARDS_URN.get(), id);
        this.capacity = capacity;
        this.inventory = inventory;
        this.urn = urn;
        lockedSlot = hand == InteractionHand.MAIN_HAND ? inventory.getSelectedSlot() : Inventory.SLOT_OFFHAND;
        savedContents = urn.get(DataComponents.CONTAINER);
        NonNullList<ItemStack> initial = urn.isEmpty() ? NonNullList.withSize(capacity, ItemStack.EMPTY) : LeonardsUrnItem.contents(urn);
        SimpleContainer container = new SimpleContainer(initial.toArray(ItemStack[]::new)) {
            @Override
            public void setChanged() {
                if (!urn.isEmpty() && stillValid(inventory.player)) {
                    NonNullList<ItemStack> items = NonNullList.withSize(capacity, ItemStack.EMPTY);
                    for (int i = 0; i < capacity; i++) {
                        items.set(i, getItem(i));
                    }
                    LeonardsUrnItem.store(urn, items);
                    savedContents = urn.get(DataComponents.CONTAINER);
                }
            }
        };
        for (int i = 0; i < capacity; i++) {
            addSlot(new Slot(container, i, SLOT_X[i], SLOT_Y[i]) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return LeonardsUrnItem.isBrew(stack);
                }

                @Override
                public int getMaxStackSize() {
                    return 1;
                }
            });
        }
        addInventoryExtendedSlots(inventory, 8, 103);
        for (int i = 0; i < 9; i++) {
            int hotbarSlot = i;
            addSlot(new Slot(inventory, i, 8 + i * 18, 161) {
                @Override
                public boolean mayPickup(Player player) {
                    return hotbarSlot != lockedSlot;
                }

                @Override
                public boolean mayPlace(ItemStack stack) {
                    return hotbarSlot != lockedSlot;
                }
            });
        }
    }

    public int capacity() {
        return capacity;
    }

    @Override
    public boolean stillValid(Player player) {
        return player.level().isClientSide() || player == inventory.player && urn.getCount() == 1
                && inventory.getItem(lockedSlot) == urn
                && (lockedSlot == Inventory.SLOT_OFFHAND || inventory.getSelectedSlot() == lockedSlot)
                && LeonardsUrnItem.capacity(urn) == capacity && urn.get(DataComponents.CONTAINER) == savedContents;
    }

    @Override
    public void clicked(int slotId, int button, ContainerInput input, Player player) {
        if (stillValid(player) && !(input == ContainerInput.SWAP && button == lockedSlot)) {
            super.clicked(slotId, button, input, player);
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        if (!stillValid(player) || index < 0 || index >= slots.size()) {
            return ItemStack.EMPTY;
        }
        Slot slot = slots.get(index);
        ItemStack stack = slot.getItem();
        if (stack.isEmpty() || !slot.mayPickup(player) || (index >= capacity && !LeonardsUrnItem.isBrew(stack))) {
            return ItemStack.EMPTY;
        }
        ItemStack original = stack.copy();
        boolean moved = index < capacity ? moveItemStackTo(stack, capacity, slots.size(), true)
                : moveItemStackTo(stack, 0, capacity, false);
        if (!moved) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return original;
    }
}
