package com.witcheryport.block.entity;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.witcheryport.brewing.SpinningRecipes;
import com.witcheryport.menu.SpinningWheelMenu;
import com.witcheryport.power.PowerSources;
import com.witcheryport.registry.WitcheryBlockEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * The spinning wheel. Fibre in slot 0 and modifiers in slots 1, 3 and 4 are spun, using altar power, into the product
 * in slot 2. Slots: 0 fibre, 1 modifier, 2 product, 3 modifier, 4 modifier.
 */
public class SpinningWheelBlockEntity extends BlockEntity implements WorldlyContainer, MenuProvider {
    public static final int SLOT_FIBRE = 0;
    public static final int SLOT_PRODUCT = 2;
    public static final int SLOT_COUNT = 5;
    public static final int[] MODIFIER_SLOTS = {1, 3, 4};
    public static final int TOTAL_COOK_TIME = 300;
    public static final float POWER_PER_TICK = 0.6F;

    private NonNullList<ItemStack> items = NonNullList.withSize(SLOT_COUNT, ItemStack.EMPTY);
    private int cookTime;
    private int powerLevel;
    private boolean spinning;
    private long ticks;

    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return index == 0 ? cookTime : powerLevel;
        }

        @Override
        public void set(int index, int value) {
            if (index == 0) {
                cookTime = value;
            } else {
                powerLevel = value;
            }
        }

        @Override
        public int getCount() {
            return 2;
        }
    };

    public SpinningWheelBlockEntity(BlockPos pos, BlockState state) {
        super(WitcheryBlockEntities.SPINNING_WHEEL.get(), pos, state);
    }

    private List<ItemStack> modifierStacks() {
        List<ItemStack> stacks = new ArrayList<>();
        for (int slot : MODIFIER_SLOTS) {
            stacks.add(items.get(slot));
        }
        return stacks;
    }

    private SpinningRecipes.Recipe activeRecipe() {
        return items.get(SLOT_FIBRE).isEmpty() ? null : SpinningRecipes.getRecipe(items.get(SLOT_FIBRE), modifierStacks());
    }

    /** There must be a recipe and the product slot must be empty or hold the same item with room for more. */
    private boolean canSpin(SpinningRecipes.Recipe recipe) {
        if (recipe == null) {
            return false;
        }
        ItemStack product = items.get(SLOT_PRODUCT);
        if (product.isEmpty()) {
            return true;
        }
        ItemStack result = recipe.result();
        if (!ItemStack.isSameItemSameComponents(product, result)) {
            return false;
        }
        int total = product.getCount() + result.getCount();
        return total <= getMaxStackSize() && total <= result.getMaxStackSize();
    }

    private void spin(SpinningRecipes.Recipe recipe) {
        ItemStack product = items.get(SLOT_PRODUCT);
        if (product.isEmpty()) {
            items.set(SLOT_PRODUCT, recipe.result().copy());
        } else {
            product.grow(recipe.result().getCount());
        }
        items.get(SLOT_FIBRE).shrink(recipe.fibreCount());
        // each modifier the recipe asks for is used up once, taken from whichever modifier slot holds it
        List<net.minecraft.world.item.Item> wanted = new ArrayList<>(recipe.modifiers());
        for (int slot : MODIFIER_SLOTS) {
            ItemStack stack = items.get(slot);
            for (int i = 0; i < wanted.size(); i++) {
                if (!stack.isEmpty() && stack.is(wanted.get(i))) {
                    stack.shrink(1);
                    wanted.remove(i);
                    break;
                }
            }
        }
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, SpinningWheelBlockEntity wheel) {
        wheel.ticks++;
        boolean wasSpinning = wheel.spinning;
        wheel.spinning = false;
        boolean changed = false;
        SpinningRecipes.Recipe recipe = wheel.activeRecipe();
        if (wheel.canSpin(recipe)) {
            List<AltarBlockEntity> sources = PowerSources.inRange(level, pos);
            int previousPower = wheel.powerLevel;
            wheel.powerLevel = sources.isEmpty() ? 0 : 1;
            if (!sources.isEmpty() && sources.get(0).consumePower(POWER_PER_TICK)) {
                wheel.spinning = true;
                changed = wheel.cookTime == 0;
                wheel.cookTime++;
                wheel.setChanged();
                if (wheel.cookTime == TOTAL_COOK_TIME) {
                    wheel.cookTime = 0;
                    wheel.spin(recipe);
                    changed = true;
                }
            } else {
                wheel.powerLevel = 0;
            }
            changed |= previousPower != wheel.powerLevel;
        } else {
            int previousPower = wheel.powerLevel;
            if (wheel.ticks % 40 == 0) {
                wheel.powerLevel = PowerSources.inRange(level, pos).isEmpty() ? 0 : 1;
            }
            changed = wheel.cookTime > 0 || previousPower != wheel.powerLevel;
            wheel.cookTime = 0;
        }
        if (changed || wasSpinning != wheel.spinning) {
            wheel.setChanged();
            level.sendBlockUpdated(pos, state, state, 3);
        }
    }

    public boolean isSpinning() {
        return spinning;
    }

    // --- Container ---

    @Override
    public int getContainerSize() {
        return SLOT_COUNT;
    }

    @Override
    public boolean isEmpty() {
        return items.stream().allMatch(ItemStack::isEmpty);
    }

    @Override
    public ItemStack getItem(int slot) {
        return items.get(slot);
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        ItemStack removed = ContainerHelper.removeItem(items, slot, amount);
        if (!removed.isEmpty()) {
            setChanged();
        }
        return removed;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return ContainerHelper.takeItem(items, slot);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        setItem(slot, stack, false);
    }

    @Override
    public void setItem(int slot, ItemStack stack, boolean insideTransaction) {
        items.set(slot, stack);
        stack.limitSize(getMaxStackSize(stack));
        if (!insideTransaction) setChanged();
    }

    @Override
    public boolean stillValid(Player player) {
        return Container.stillValidBlockEntity(this, player);
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return slot != SLOT_PRODUCT;
    }

    @Override
    public void clearContent() {
        items.clear();
    }

    public NonNullList<ItemStack> getDrops() {
        return items;
    }

    // --- automation (hoppers) ---

    @Override
    public int[] getSlotsForFace(Direction side) {
        return side == Direction.UP ? new int[] {SLOT_FIBRE} : side == Direction.DOWN ? new int[] {4, 1, 3} : new int[] {3, SLOT_PRODUCT, 4, 1};
    }

    @Override
    public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction side) {
        return canPlaceItem(slot, stack);
    }

    @Override
    public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
        return side != Direction.UP && side != Direction.DOWN && slot == SLOT_PRODUCT;
    }

    // --- menu ---

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.witchery.spinningwheel");
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new SpinningWheelMenu(containerId, inventory, this, data);
    }

    // --- persistence and sync ---

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        ContainerHelper.saveAllItems(output, items);
        output.putInt("CookTime", cookTime);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        items = NonNullList.withSize(SLOT_COUNT, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(input, items);
        cookTime = input.getIntOr("CookTime", 0);
        spinning = input.getBooleanOr("Spinning", false);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = saveCustomOnly(registries);
        tag.putBoolean("Spinning", spinning);
        return tag;
    }
}
