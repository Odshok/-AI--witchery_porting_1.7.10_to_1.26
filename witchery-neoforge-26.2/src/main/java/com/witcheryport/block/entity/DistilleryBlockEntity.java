package com.witcheryport.block.entity;

import java.util.List;

import org.jspecify.annotations.Nullable;

import com.witcheryport.block.DistilleryBlock;
import com.witcheryport.brewing.DistilleryRecipes;
import com.witcheryport.menu.DistilleryMenu;
import com.witcheryport.power.PowerSources;
import com.witcheryport.registry.WitcheryBlockEntities;
import com.witcheryport.registry.WitcheryItems;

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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * The distillery. Two ingredients and some empty clay jars are distilled, using power from a nearby altar, into up to
 * four products. Slots: 0-1 ingredients, 2 clay jars, 3-6 products.
 */
public class DistilleryBlockEntity extends BlockEntity implements WorldlyContainer, MenuProvider {
    public static final int SLOT_JARS = 2;
    public static final int FIRST_OUTPUT = 3;
    public static final int SLOT_COUNT = 7;
    public static final int COOK_TIME = 800;
    public static final float POWER_PER_TICK = 0.6F;

    private NonNullList<ItemStack> items = NonNullList.withSize(SLOT_COUNT, ItemStack.EMPTY);
    private int cookTime;
    /** 1 when an altar in range supplies power, else 0. Shown by the red marker in the screen. */
    private int powerLevel;
    private long ticks;
    private int lastDisplayedJarCount;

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

    public DistilleryBlockEntity(BlockPos pos, BlockState state) {
        super(WitcheryBlockEntities.DISTILLERY.get(), pos, state);
    }

    public static boolean isClayJar(ItemStack stack) {
        return stack.is(WitcheryItems.ALL.get("ingredient_clayjar").get());
    }

    public DistilleryRecipes.Recipe getActiveRecipe() {
        return DistilleryRecipes.getResult(items.get(0), items.get(1), items.get(SLOT_JARS));
    }

    /** The recipe must exist and every product must fit: an occupied output slot has to hold the same item with room left. */
    private boolean canSmelt(DistilleryRecipes.Recipe recipe) {
        if (recipe == null) {
            return false;
        }
        List<ItemStack> outputs = recipe.outputs();
        for (int i = 0; i < outputs.size(); i++) {
            ItemStack product = outputs.get(i);
            ItemStack current = items.get(FIRST_OUTPUT + i);
            if (product.isEmpty() || current.isEmpty()) {
                continue;
            }
            if (!ItemStack.isSameItemSameComponents(current, product)) {
                return false;
            }
            int newSize = current.getCount() + product.getCount();
            if (newSize > getMaxStackSize() || newSize > current.getMaxStackSize()) {
                return false;
            }
        }
        return true;
    }

    private void smelt(DistilleryRecipes.Recipe recipe) {
        List<ItemStack> outputs = recipe.outputs();
        for (int i = 0; i < outputs.size(); i++) {
            ItemStack product = outputs.get(i);
            if (product.isEmpty()) {
                continue;
            }
            ItemStack current = items.get(FIRST_OUTPUT + i);
            if (current.isEmpty()) {
                items.set(FIRST_OUTPUT + i, product.copy());
            } else {
                current.grow(product.getCount());
            }
        }
        items.get(0).shrink(1);
        items.get(1).shrink(1);
        items.get(SLOT_JARS).shrink(recipe.jars());
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, DistilleryBlockEntity distillery) {
        distillery.ticks++;
        int previousCookTime = distillery.cookTime;
        boolean inventoryChanged = false;

        DistilleryRecipes.Recipe recipe = distillery.getActiveRecipe();
        if (!distillery.canSmelt(recipe)) {
            if (distillery.ticks % 40 == 0) {
                distillery.powerLevel = PowerSources.inRange(level, pos).isEmpty() ? 0 : 1;
            }
            distillery.cookTime = 0;
        } else {
            List<AltarBlockEntity> sources = PowerSources.inRange(level, pos);
            distillery.powerLevel = sources.isEmpty() ? 0 : 1;
            if (!sources.isEmpty() && sources.get(0).consumePower(POWER_PER_TICK)) {
                distillery.cookTime++;
                if (distillery.cookTime == COOK_TIME) {
                    distillery.cookTime = 0;
                    distillery.smelt(recipe);
                    inventoryChanged = true;
                }
            } else {
                distillery.powerLevel = 0;
            }
        }

        boolean lit = distillery.cookTime > 0 && distillery.powerLevel > 0;
        if (state.getValue(DistilleryBlock.LIT) != lit) {
            level.setBlock(pos, state.setValue(DistilleryBlock.LIT, lit), Block.UPDATE_ALL);
        }
        int displayedJars = distillery.displayedJarCount();
        boolean syncInventory = inventoryChanged || displayedJars != distillery.lastDisplayedJarCount;
        if (syncInventory) {
            distillery.lastDisplayedJarCount = displayedJars;
            distillery.setChanged();
            BlockState current = distillery.getBlockState();
            level.sendBlockUpdated(pos, current, current, Block.UPDATE_CLIENTS);
        } else if (previousCookTime != distillery.cookTime) {
            level.blockEntityChanged(pos);
        }
    }

    public int displayedJarCount() {
        ItemStack jars = items.get(SLOT_JARS);
        return isClayJar(jars) ? Math.min(jars.getCount(), 4) : 0;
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
        if (slot >= FIRST_OUTPUT) {
            return false;
        }
        return slot == SLOT_JARS ? isClayJar(stack) : !isClayJar(stack);
    }

    @Override
    public void clearContent() {
        items.clear();
    }

    public NonNullList<ItemStack> getDrops() {
        return items;
    }

    // --- automation (hoppers): top and bottom feed the inputs, the sides take the products ---

    @Override
    public int[] getSlotsForFace(Direction side) {
        return side == Direction.DOWN || side == Direction.UP ? new int[] {0, 1, SLOT_JARS} : new int[] {0, 1, SLOT_JARS, 3, 4, 5, 6};
    }

    @Override
    public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction side) {
        return canPlaceItem(slot, stack);
    }

    @Override
    public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
        return side != Direction.DOWN && side != Direction.UP && slot >= FIRST_OUTPUT;
    }

    // --- menu ---

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.witchery.distilleryidle");
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new DistilleryMenu(containerId, inventory, this, data);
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
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }
}
