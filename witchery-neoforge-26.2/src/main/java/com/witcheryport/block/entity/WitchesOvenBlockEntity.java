package com.witcheryport.block.entity;

import org.jspecify.annotations.Nullable;

import com.witcheryport.block.WitchesOvenBlock;
import com.witcheryport.brewing.OvenRecipes;
import com.witcheryport.brewing.OvenRecipes.Funnel;
import com.witcheryport.menu.WitchesOvenMenu;
import com.witcheryport.registry.WitcheryBlockEntities;
import com.witcheryport.registry.WitcheryBlocks;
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
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * The witches' oven: a furnace that only bakes food, charcoal and ash wood, and that can turn a clay jar into a
 * magical by-product ("fume") as it burns. Fume funnels beside and above it speed it up and improve the by-product
 * chance. Slots: 0 input, 1 fuel, 2 product, 3 by-product, 4 empty clay jars.
 */
public class WitchesOvenBlockEntity extends BlockEntity implements WorldlyContainer, MenuProvider {
    public static final int SLOT_INPUT = 0;
    public static final int SLOT_FUEL = 1;
    public static final int SLOT_PRODUCT = 2;
    public static final int SLOT_BY_PRODUCT = 3;
    public static final int SLOT_JARS = 4;
    public static final int SLOT_COUNT = 5;
    public static final int BASE_COOK_TIME = OvenRecipes.BASE_COOK_TIME;

    private NonNullList<ItemStack> items = NonNullList.withSize(SLOT_COUNT, ItemStack.EMPTY);
    private int burnTime;
    private int burnDuration;
    private int cookTime;
    private int cookTotal = BASE_COOK_TIME;

    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> burnTime;
                case 1 -> burnDuration;
                case 2 -> cookTime;
                default -> cookTotal;
            };
        }

        @Override
        public void set(int index, int value) {
            switch (index) {
                case 0 -> burnTime = value;
                case 1 -> burnDuration = value;
                case 2 -> cookTime = value;
                default -> cookTotal = value;
            }
        }

        @Override
        public int getCount() {
            return 4;
        }
    };

    public WitchesOvenBlockEntity(BlockPos pos, BlockState state) {
        super(WitcheryBlockEntities.WITCHES_OVEN.get(), pos, state);
    }

    public static boolean isClayJar(ItemStack stack) {
        return stack.is(WitcheryItems.ALL.get("ingredient_clayjar").get());
    }

    // --- recipes ---

    /** The smelting result for an item, only if the oven accepts it: charcoal or coal, food, or ash wood. */
    private ItemStack bakeResult(ItemStack input) {
        return level instanceof ServerLevel serverLevel ? OvenRecipes.bakeResult(serverLevel, input) : ItemStack.EMPTY;
    }

    private boolean canBake(ItemStack result) {
        if (result.isEmpty()) {
            return false;
        }
        ItemStack product = items.get(SLOT_PRODUCT);
        if (product.isEmpty()) {
            return true;
        }
        if (!ItemStack.isSameItemSameComponents(product, result)) {
            return false;
        }
        int total = product.getCount() + result.getCount();
        return total <= getMaxStackSize() && total <= result.getMaxStackSize();
    }

    // --- fume funnels ---

    private Funnel funnelAt(BlockPos pos, Direction facing) {
        BlockState state = level.getBlockState(pos);
        if (state.getOptionalValue(HorizontalDirectionalBlock.FACING).orElse(null) != facing) {
            return Funnel.NONE;
        }
        if (state.is(WitcheryBlocks.ALL.get("fumefunnel").get())) {
            return Funnel.PLAIN;
        }
        return state.is(WitcheryBlocks.ALL.get("filteredfumefunnel").get()) ? Funnel.FILTERED : Funnel.NONE;
    }

    private void generateByProduct(ItemStack input, double chance, RandomSource random) {
        if (items.get(SLOT_JARS).isEmpty() || random.nextDouble() > chance) {
            return;
        }
        Item byProduct = OvenRecipes.fume(input);
        ItemStack slot = items.get(SLOT_BY_PRODUCT);
        if (slot.isEmpty()) {
            items.set(SLOT_BY_PRODUCT, new ItemStack(byProduct));
        } else if (slot.is(byProduct) && slot.getCount() + 1 < slot.getMaxStackSize()) {
            slot.grow(1);
        } else {
            return;
        }
        items.get(SLOT_JARS).shrink(1);
    }

    // --- ticking ---

    public static void serverTick(Level level, BlockPos pos, BlockState state, WitchesOvenBlockEntity oven) {
        serverTick(level, pos, state, oven, level.getRandom());
    }

    static void serverTick(Level level, BlockPos pos, BlockState state, WitchesOvenBlockEntity oven, RandomSource random) {
        int previousBurnTime = oven.burnTime;
        int previousCookTime = oven.cookTime;
        boolean changed = false;
        if (oven.burnTime > 0) {
            oven.burnTime--;
        }

        ItemStack result = oven.bakeResult(oven.items.get(SLOT_INPUT));
        boolean canBake = oven.canBake(result);
        if (oven.burnTime == 0 && canBake) {
            ItemStack fuel = oven.items.get(SLOT_FUEL);
            oven.burnDuration = oven.burnTime = OvenRecipes.burnDuration(level.fuelValues(), fuel);
            if (oven.burnTime > 0) {
                changed = true;
                ItemStack remainder = fuel.getItem().getCraftingRemainder() == null ? ItemStack.EMPTY : fuel.getItem().getCraftingRemainder().create();
                fuel.shrink(1);
                if (fuel.isEmpty()) {
                    oven.items.set(SLOT_FUEL, remainder);
                }
            }
        }
        Direction facing = state.getValue(HorizontalDirectionalBlock.FACING);
        Direction side = facing.getClockWise();
        Funnel left = oven.funnelAt(pos.relative(side), facing);
        Funnel right = oven.funnelAt(pos.relative(side.getOpposite()), facing);
        oven.cookTotal = OvenRecipes.cookTime(left, right, oven.funnelAt(pos.above(), facing));
        if (oven.burnTime > 0 && canBake) {
            oven.cookTime++;
            if (oven.cookTime >= oven.cookTotal) {
                oven.cookTime = 0;
                oven.bake(result, OvenRecipes.fumeChance(left, right), random);
                changed = true;
            }
        } else {
            oven.cookTime = 0;
        }

        boolean burning = oven.burnTime > 0;
        if (state.getValue(WitchesOvenBlock.LIT) != burning) {
            level.setBlock(pos, state.setValue(WitchesOvenBlock.LIT, burning), Block.UPDATE_ALL);
        }
        if (changed) {
            oven.setChanged();
            BlockState current = oven.getBlockState();
            level.sendBlockUpdated(pos, current, current, Block.UPDATE_CLIENTS);
        } else if (previousBurnTime != oven.burnTime || previousCookTime != oven.cookTime) {
            level.blockEntityChanged(pos);
        }
    }

    private void bake(ItemStack result, double chance, RandomSource random) {
        ItemStack input = items.get(SLOT_INPUT);
        ItemStack product = items.get(SLOT_PRODUCT);
        if (product.isEmpty()) {
            items.set(SLOT_PRODUCT, result.copy());
        } else {
            product.grow(result.getCount());
        }
        generateByProduct(input, chance, random);
        input.shrink(1);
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
        return switch (slot) {
            case SLOT_PRODUCT, SLOT_BY_PRODUCT -> false;
            case SLOT_FUEL -> level != null && OvenRecipes.burnDuration(level.fuelValues(), stack) > 0;
            case SLOT_JARS -> isClayJar(stack);
            default -> !isClayJar(stack);
        };
    }

    @Override
    public void clearContent() {
        items.clear();
    }

    public NonNullList<ItemStack> getDrops() {
        return items;
    }

    // --- automation (hoppers): top feeds input and jars, bottom feeds fuel and jars and takes empty buckets ---

    @Override
    public int[] getSlotsForFace(Direction side) {
        return side == Direction.UP ? new int[] {SLOT_INPUT, SLOT_JARS} : side == Direction.DOWN ? new int[] {SLOT_JARS, SLOT_FUEL}
                : new int[] {SLOT_BY_PRODUCT, SLOT_PRODUCT, SLOT_JARS, SLOT_FUEL};
    }

    @Override
    public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction side) {
        return canPlaceItem(slot, stack);
    }

    @Override
    public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
        if (side == Direction.UP) {
            return false;
        }
        if (side == Direction.DOWN) {
            return slot == SLOT_FUEL && stack.is(Items.BUCKET);
        }
        return slot == SLOT_BY_PRODUCT || slot == SLOT_PRODUCT;
    }

    // --- menu ---

    @Override
    public Component getDisplayName() {
        return Component.translatable("block.witchery.witchesovenidle");
    }

    @Override
    public @Nullable AbstractContainerMenu createMenu(int containerId, Inventory inventory, Player player) {
        return new WitchesOvenMenu(containerId, inventory, this, data);
    }

    // --- persistence and sync ---

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        ContainerHelper.saveAllItems(output, items);
        output.putInt("BurnTime", burnTime);
        output.putInt("BurnDuration", burnDuration);
        output.putInt("CookTime", cookTime);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        items = NonNullList.withSize(SLOT_COUNT, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(input, items);
        burnTime = input.getIntOr("BurnTime", 0);
        burnDuration = input.getIntOr("BurnDuration", 0);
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
