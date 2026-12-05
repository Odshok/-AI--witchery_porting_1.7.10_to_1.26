package com.witcheryport.block.entity;

import java.util.Optional;

import org.jspecify.annotations.Nullable;

import com.witcheryport.block.WitchesOvenBlock;
import com.witcheryport.menu.WitchesOvenMenu;
import com.witcheryport.registry.WitcheryBlockEntities;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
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
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.level.Level;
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
    public static final int BASE_COOK_TIME = 180;
    private static final int FUNNEL_SPEEDUP = 20;
    private static final double BASE_BY_PRODUCT_CHANCE = 0.3;
    private static final double FUNNEL_CHANCE = 0.25;
    private static final double FILTERED_FUNNEL_CHANCE = 0.3;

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
        if (input.isEmpty() || !(level instanceof ServerLevel serverLevel)) {
            return ItemStack.EMPTY;
        }
        Optional<RecipeHolder<SmeltingRecipe>> recipe = serverLevel.recipeAccess().getRecipeFor(RecipeType.SMELTING, new SingleRecipeInput(input), serverLevel);
        if (recipe.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack result = recipe.get().value().assemble(new SingleRecipeInput(input));
        boolean accepted = result.is(Items.COAL) || result.is(Items.CHARCOAL) || result.get(DataComponents.FOOD) != null
                || result.is(WitcheryItems.ALL.get("ingredient_ashwood").get());
        return accepted ? result : ItemStack.EMPTY;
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

    private boolean isFunnelAt(BlockPos pos, Direction facing) {
        BlockState state = level.getBlockState(pos);
        return (state.is(WitcheryBlocks.ALL.get("fumefunnel").get()) || state.is(WitcheryBlocks.ALL.get("filteredfumefunnel").get()))
                && state.getValue(HorizontalDirectionalBlock.FACING) == facing;
    }

    /** Funnels to the left and right of the oven and on top of it, each facing the same way as the oven. */
    private int funnelCount() {
        Direction facing = getBlockState().getValue(HorizontalDirectionalBlock.FACING);
        Direction side = facing.getClockWise();
        int funnels = 0;
        funnels += isFunnelAt(worldPosition.relative(side), facing) ? 1 : 0;
        funnels += isFunnelAt(worldPosition.relative(side.getOpposite()), facing) ? 1 : 0;
        funnels += isFunnelAt(worldPosition.above(), facing) ? 1 : 0;
        return funnels;
    }

    /** Extra by-product chance from the funnels at the sides: plain 25%, filtered 30%. */
    private double funnelChance() {
        Direction facing = getBlockState().getValue(HorizontalDirectionalBlock.FACING);
        Direction side = facing.getClockWise();
        double chance = 0.0;
        for (BlockPos pos : new BlockPos[] {worldPosition.relative(side), worldPosition.relative(side.getOpposite())}) {
            BlockState state = level.getBlockState(pos);
            if (state.is(WitcheryBlocks.ALL.get("fumefunnel").get()) && state.getValue(HorizontalDirectionalBlock.FACING) == facing) {
                chance += FUNNEL_CHANCE;
            } else if (state.is(WitcheryBlocks.ALL.get("filteredfumefunnel").get()) && state.getValue(HorizontalDirectionalBlock.FACING) == facing) {
                chance += FILTERED_FUNNEL_CHANCE;
            }
        }
        return chance;
    }

    // --- by-products ---

    private @Nullable Item byProductFor(ItemStack input) {
        String id;
        if (input.is(Items.OAK_SAPLING)) {
            id = "ingredient_exhaleofthehornedone";
        } else if (input.is(Items.SPRUCE_SAPLING)) {
            id = "ingredient_hintofrebirth";
        } else if (input.is(Items.BIRCH_SAPLING)) {
            id = "ingredient_breathofthegoddess";
        } else if (input.is(WitcheryItems.ALL.get("witchsapling").get())) {
            id = "ingredient_whiffofmagic";
        } else if (input.is(WitcheryItems.ALL.get("witchsapling_alder").get())) {
            id = "ingredient_reekofmisfortune";
        } else if (input.is(WitcheryItems.ALL.get("witchsapling_hawthorn").get())) {
            id = "ingredient_odourofpurity";
        } else {
            id = "ingredient_foulfume";
        }
        return WitcheryItems.ALL.get(id).get();
    }

    private void generateByProduct(ItemStack input) {
        if (items.get(SLOT_JARS).isEmpty() || level.getRandom().nextDouble() > Math.min(BASE_BY_PRODUCT_CHANCE + funnelChance(), 1.0)) {
            return;
        }
        Item byProduct = byProductFor(input);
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
        boolean wasBurning = oven.burnTime > 0;
        boolean changed = false;
        if (oven.burnTime > 0) {
            oven.burnTime--;
        }

        ItemStack result = oven.bakeResult(oven.items.get(SLOT_INPUT));
        boolean canBake = oven.canBake(result);
        if (oven.burnTime == 0 && canBake) {
            ItemStack fuel = oven.items.get(SLOT_FUEL);
            oven.burnDuration = oven.burnTime = fuel.isEmpty() ? 0 : level.fuelValues().burnDuration(fuel);
            if (oven.burnTime > 0) {
                changed = true;
                ItemStack remainder = fuel.getItem().getCraftingRemainder() == null ? ItemStack.EMPTY : fuel.getItem().getCraftingRemainder().create();
                fuel.shrink(1);
                if (fuel.isEmpty()) {
                    oven.items.set(SLOT_FUEL, remainder);
                }
            }
        }
        oven.cookTotal = Math.max(20, BASE_COOK_TIME - FUNNEL_SPEEDUP * oven.funnelCount());
        if (oven.burnTime > 0 && canBake) {
            oven.cookTime++;
            if (oven.cookTime >= oven.cookTotal) {
                oven.cookTime = 0;
                oven.bake(result);
                changed = true;
            }
        } else {
            oven.cookTime = 0;
        }

        if (wasBurning != oven.burnTime > 0) {
            changed = true;
            level.setBlock(pos, state.setValue(WitchesOvenBlock.LIT, oven.burnTime > 0), 3);
        }
        if (changed) {
            oven.setChanged();
            level.sendBlockUpdated(pos, state, state, 3);
        }
    }

    private void bake(ItemStack result) {
        ItemStack input = items.get(SLOT_INPUT);
        ItemStack product = items.get(SLOT_PRODUCT);
        if (product.isEmpty()) {
            items.set(SLOT_PRODUCT, result.copy());
        } else {
            product.grow(result.getCount());
        }
        generateByProduct(input);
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
            case SLOT_FUEL -> level != null && level.fuelValues().isFuel(stack);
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
