package com.witcheryport.block.entity;

import java.util.List;

import org.jspecify.annotations.Nullable;

import com.witcheryport.brewing.KettleRecipes;
import com.witcheryport.power.PowerSources;
import com.witcheryport.registry.WitcheryBlockEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

/**
 * The witches' kettle. Fill it with water, set a fire beneath it and throw in six ingredients: matching them to a
 * recipe (and paying its altar power) leaves a stack of brews in the result slot, which glass bottles take one by one.
 * Any mistake (a wrong ingredient, a seventh ingredient, no fire) ruins the batch.
 */
public class KettleBlockEntity extends BlockEntity implements net.minecraft.world.WorldlyContainer {
    public static final int WATER_CAPACITY = 1000;
    public static final int RESULT_SLOT = 6;
    public static final int BOTTLE_SLOT = 7;
    public static final int SLOT_COUNT = 8;
    public static final int MAX_STACK = 64;
    /** how far from an altar a kettle may draw power, in blocks */
    public static final int POWER_SOURCE_RADIUS = 16;

    private NonNullList<ItemStack> items = NonNullList.withSize(SLOT_COUNT, ItemStack.EMPTY);
    private int water;
    private boolean ruined;
    private boolean powered;
    private int color;
    private long ticks;
    private final KettleTransfer transfer = new KettleTransfer();

    public KettleBlockEntity(BlockPos pos, BlockState state) {
        super(WitcheryBlockEntities.KETTLE.get(), pos, state);
    }

    public ItemStack getItem(int slot) {
        return items.get(slot);
    }

    public int getWater() {
        return water;
    }

    public int getColor() {
        return color;
    }

    public boolean isPowered() {
        return powered;
    }

    public boolean isFilled() {
        return water >= WATER_CAPACITY;
    }

    public boolean isRuined() {
        return ruined;
    }

    public boolean isReady() {
        return !ruined && !items.get(RESULT_SLOT).isEmpty();
    }

    public boolean isBrewing() {
        return isFilled() && someFilled() && !ruined;
    }

    public boolean allFilled() {
        for (int i = 0; i < RESULT_SLOT; i++) {
            if (items.get(i).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    public boolean someFilled() {
        for (int i = 0; i < RESULT_SLOT; i++) {
            if (!items.get(i).isEmpty()) {
                return true;
            }
        }
        return false;
    }

    public int bottleCount() {
        return items.get(BOTTLE_SLOT).getCount();
    }

    /** Fills the kettle with water (a bucket's worth). Returns whether anything changed. */
    public boolean fillWater() {
        if (water >= WATER_CAPACITY) {
            return false;
        }
        water = WATER_CAPACITY;
        reset(false);
        return true;
    }

    /** Empties a full kettle of its water (into a bucket). Returns whether anything changed. */
    public boolean drainWater() {
        if (water < WATER_CAPACITY) {
            return false;
        }
        water = 0;
        reset(false);
        return true;
    }

    /** Clears the ingredients and result (but not the bottles) and the ruined state; optionally empties the water. */
    public void reset(boolean flushWater) {
        if (level == null || level.isClientSide()) {
            return;
        }
        resetBatch(flushWater);
        changed();
    }

    private void resetBatch(boolean flushWater) {
        if (flushWater) {
            water = 0;
        }
        ruined = false;
        powered = false;
        color = 0;
        for (int i = 0; i <= RESULT_SLOT; i++) {
            items.set(i, ItemStack.EMPTY);
        }
    }

    public void setRuined() {
        ruined = true;
        color = 0;
        changed();
    }

    /** An item fell in. Returns true if the entity's stack was consumed. */
    public boolean acceptThrownItem(ItemStack stack, boolean isGlassBottle) {
        if (isGlassBottle) {
            ItemStack bottles = items.get(BOTTLE_SLOT);
            if (bottles.isEmpty()) {
                items.set(BOTTLE_SLOT, stack.copy());
            } else if (bottles.getCount() + stack.getCount() <= MAX_STACK) {
                bottles.grow(stack.getCount());
            } else {
                return false;
            }
            changed();
            return true;
        }
        if (!isFilled()) {
            return false;
        }
        boolean placed = false;
        for (int i = 0; i < RESULT_SLOT; i++) {
            if (items.get(i).isEmpty()) {
                items.set(i, stack.copy());
                placed = true;
                break;
            }
        }
        if (!placed && !ruined) {
            ruined = true;
            color = 0;
        }
        changed();
        return true;
    }

    /** Takes one brew out of the result slot. Emptying the slot resets the kettle and flushes its water. */
    public ItemStack takeOneResult() {
        ItemStack result = items.get(RESULT_SLOT);
        if (result.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack taken = result.split(1);
        if (result.isEmpty()) {
            reset(true);
        } else {
            changed();
        }
        return taken;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, KettleBlockEntity kettle) {
        kettle.ticks++;
        if (kettle.ruined || kettle.ticks % 20 != 0 || !kettle.isFilled()
                || !(kettle.someFilled() || !kettle.items.get(RESULT_SLOT).isEmpty())) {
            return;
        }
        boolean send = false;
        if (!level.getBlockState(pos.below()).is(BlockTags.FIRE)) {
            // no fire under the kettle: the brew is spoiled
            kettle.ruined = true;
            kettle.color = 0;
            kettle.items.set(RESULT_SLOT, ItemStack.EMPTY);
            send = true;
        } else if (kettle.items.get(RESULT_SLOT).isEmpty()) {
            boolean complete = kettle.allFilled();
            KettleRecipes.Recipe recipe = KettleRecipes.getResult(kettle.items.subList(0, RESULT_SLOT), !complete, level);
            if (recipe == null || (!complete && recipe.color() == 0)) {
                kettle.ruined = true;
                kettle.color = 0;
                kettle.items.set(RESULT_SLOT, ItemStack.EMPTY);
                send = true;
            } else if (complete) {
                send = kettle.color != recipe.color();
                kettle.color = recipe.color();
                boolean wasPowered = kettle.powered;
                float needed = recipe.power();
                kettle.powered = needed == 0.0F || PowerSources.consume(level, pos, needed);
                if (kettle.powered) {
                    kettle.items.set(RESULT_SLOT, recipe.createOutput());
                    for (int i = 0; i < RESULT_SLOT; i++) {
                        kettle.items.set(i, ItemStack.EMPTY);
                    }
                }
                send |= kettle.powered || wasPowered != kettle.powered;
            } else {
                if (recipe.color() != kettle.color) {
                    kettle.color = recipe.color();
                    send = true;
                }
                boolean wasPowered = kettle.powered;
                float needed = recipe.power();
                kettle.powered = needed == 0.0F || PowerSources.currentPowerNear(level, pos) >= needed;
                send |= wasPowered != kettle.powered;
            }
        }
        if (kettle.ruined || send) {
            kettle.changed();
        }
    }

    private void changed() {
        setChanged();
        if (level != null && !level.isClientSide()) {
            BlockState state = getBlockState();
            int bottles = Math.min(bottleCount(), 2);
            if (state.hasProperty(com.witcheryport.block.KettleBlock.BOTTLES) && state.getValue(com.witcheryport.block.KettleBlock.BOTTLES) != bottles) {
                level.setBlock(worldPosition, state.setValue(com.witcheryport.block.KettleBlock.BOTTLES, bottles), 3);
            }
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    // --- automation (legacy ISidedInventory): every side feeds bottles and ingredients and draws finished brews ---

    private static final int[] ALL_SLOTS = {0, 1, 2, 3, 4, 5, RESULT_SLOT, BOTTLE_SLOT};

    @Override
    public int getContainerSize() {
        return SLOT_COUNT;
    }

    @Override
    public boolean isEmpty() {
        return items.stream().allMatch(ItemStack::isEmpty);
    }

    /**
     * Taking from the result slot uses one of the kettle's own bottles per brew (legacy decrStackSize with consumeBottles);
     * the last brew out empties the kettle.
     */
    @Override
    public ItemStack removeItem(int slot, int amount) {
        if (slot != RESULT_SLOT) {
            ItemStack removed = net.minecraft.world.ContainerHelper.removeItem(items, slot, amount);
            if (!removed.isEmpty()) {
                changed();
            }
            return removed;
        }
        ItemStack taken = takeResult(amount);
        if (!taken.isEmpty()) changed();
        return taken;
    }

    private ItemStack takeResult(int amount) {
        ItemStack result = items.get(RESULT_SLOT);
        int count = Math.min(Math.min(amount, result.getCount()), bottleCount());
        if (count <= 0) {
            return ItemStack.EMPTY;
        }
        ItemStack taken = result.split(count);
        items.get(BOTTLE_SLOT).shrink(count);
        if (result.isEmpty()) {
            resetBatch(true);
        }
        return taken;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        return net.minecraft.world.ContainerHelper.takeItem(items, slot);
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        items.set(slot, stack);
        if (slot == RESULT_SLOT && stack.isEmpty() && level != null && !level.isClientSide()) {
            reset(true);
            return;
        }
        changed();
    }

    @Override
    public boolean stillValid(net.minecraft.world.entity.player.Player player) {
        return net.minecraft.world.Container.stillValidBlockEntity(this, player);
    }

    @Override
    public void clearContent() {
        items.clear();
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        if (slot == BOTTLE_SLOT) {
            return stack.is(net.minecraft.world.item.Items.GLASS_BOTTLE) && bottleCount() + stack.getCount() <= MAX_STACK;
        }
        return slot < RESULT_SLOT && !stack.is(net.minecraft.world.item.Items.GLASS_BOTTLE) && items.get(slot).isEmpty() && items.get(RESULT_SLOT).isEmpty()
                && isFilled() && !ruined;
    }

    @Override
    public int[] getSlotsForFace(net.minecraft.core.Direction side) {
        return ALL_SLOTS;
    }

    @Override
    public boolean canPlaceItemThroughFace(int slot, ItemStack stack, net.minecraft.core.@Nullable Direction side) {
        return canPlaceItem(slot, stack);
    }

    @Override
    public int getMaxStackSize(ItemStack stack) {
        return stack.is(net.minecraft.world.item.Items.GLASS_BOTTLE) ? MAX_STACK : 1;
    }

    @Override
    public boolean canTakeItem(net.minecraft.world.Container into, int slot, ItemStack stack) {
        if (slot != RESULT_SLOT || !(into instanceof net.minecraft.world.level.block.entity.Hopper)) {
            return true;
        }
        // A failed vanilla pull restores the result stack but cannot undo removeItem's bottle and water consumption.
        ItemStack single = stack.copyWithCount(1);
        for (int destination = 0; destination < into.getContainerSize(); destination++) {
            ItemStack existing = into.getItem(destination);
            if (into.canPlaceItem(destination, single) && (existing.isEmpty()
                    || ItemStack.isSameItemSameComponents(existing, single) && existing.getCount() < into.getMaxStackSize(single))) {
                return true;
            }
        }
        return false;
    }

    /** Only finished brews come out, and only as many as there are bottles for; familiar-only brews never. */
    @Override
    public boolean canTakeItemThroughFace(int slot, ItemStack stack, net.minecraft.core.Direction side) {
        if (slot != RESULT_SLOT || !isFilled() || !isReady() || bottleCount() < 1) {
            return false;
        }
        KettleRecipes.Recipe recipe = KettleRecipes.findRecipeFor(stack);
        return recipe != null && recipe.familiarType() == 0;
    }

    public ResourceHandler<ItemResource> itemHandler() {
        return transfer;
    }

    private record TransferSnapshot(List<ItemStack> items, int water, boolean ruined, boolean powered, int color) {
    }

    /** A pipe transaction transfers the brew, its bottle and the batch state together. */
    private final class KettleTransfer extends SnapshotJournal<TransferSnapshot> implements ResourceHandler<ItemResource> {
        @Override
        public int size() {
            return SLOT_COUNT;
        }

        @Override
        public ItemResource getResource(int slot) {
            return ItemResource.of(getItem(slot));
        }

        @Override
        public long getAmountAsLong(int slot) {
            return getItem(slot).getCount();
        }

        @Override
        public long getCapacityAsLong(int slot, ItemResource resource) {
            return getMaxStackSize(resource.toStack());
        }

        @Override
        public boolean isValid(int slot, ItemResource resource) {
            return !resource.isEmpty() && canPlaceItem(slot, resource.toStack());
        }

        @Override
        public int insert(int slot, ItemResource resource, int amount, TransactionContext transaction) {
            if (amount <= 0 || !isValid(slot, resource)) return 0;
            ItemStack stack = getItem(slot);
            int moved = Math.min(amount, getMaxStackSize(resource.toStack()) - stack.getCount());
            if (moved <= 0 || !stack.isEmpty() && !getResource(slot).equals(resource)) return 0;
            updateSnapshots(transaction);
            items.set(slot, resource.toStack(stack.getCount() + moved));
            return moved;
        }

        @Override
        public int extract(int slot, ItemResource resource, int amount, TransactionContext transaction) {
            ItemStack stack = getItem(slot);
            if (amount <= 0 || stack.isEmpty() || !getResource(slot).equals(resource)
                    || !canTakeItemThroughFace(slot, stack, net.minecraft.core.Direction.DOWN)) return 0;
            updateSnapshots(transaction);
            return takeResult(amount).getCount();
        }

        @Override
        protected TransferSnapshot createSnapshot() {
            return new TransferSnapshot(items.stream().map(ItemStack::copy).toList(), water, ruined, powered, color);
        }

        @Override
        protected void revertToSnapshot(TransferSnapshot snapshot) {
            for (int slot = 0; slot < SLOT_COUNT; slot++) items.set(slot, snapshot.items().get(slot));
            water = snapshot.water();
            ruined = snapshot.ruined();
            powered = snapshot.powered();
            color = snapshot.color();
        }

        @Override
        protected void onRootCommit(TransferSnapshot original) {
            changed();
        }
    }

    /** Items to drop when the kettle is broken. */
    public NonNullList<ItemStack> getDrops() {
        return items;
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        ContainerHelper.saveAllItems(output, items);
        output.putInt("Water", water);
        output.putBoolean("Ruined", ruined);
        output.putBoolean("Powered", powered);
        output.putInt("LiquidColor", color);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        items = NonNullList.withSize(SLOT_COUNT, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(input, items);
        water = input.getIntOr("Water", 0);
        ruined = input.getBooleanOr("Ruined", false);
        powered = input.getBooleanOr("Powered", false);
        color = input.getIntOr("LiquidColor", 0);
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
