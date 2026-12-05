package com.witcheryport.block.entity;

import org.jspecify.annotations.Nullable;

import com.witcheryport.block.SilverVatBlock;
import com.witcheryport.registry.WitcheryBlockEntities;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** The vat holds one stack of dust and remembers the last gold output it saw on each side. */
public final class SilverVatBlockEntity extends BlockEntity implements WorldlyContainer {
    private static final int UNKNOWN = -1;
    private static final int[] OUTPUT_SLOTS = {0};
    private final NonNullList<ItemStack> items = NonNullList.withSize(1, ItemStack.EMPTY);
    private int[] previousGold = {UNKNOWN, UNKNOWN, UNKNOWN, UNKNOWN};

    public SilverVatBlockEntity(BlockPos pos, BlockState state) {
        super(WitcheryBlockEntities.SILVER_VAT.get(), pos, state);
    }

    public void captureInitialOutputs(ServerLevel level) {
        for (Direction side : Direction.Plane.HORIZONTAL) {
            int index = side.get2DDataValue();
            BlockPos neighbor = worldPosition.relative(side);
            if (previousGold[index] == UNKNOWN && level.hasChunkAt(neighbor)) {
                previousGold[index] = goldOutput(level, neighbor, side.getOpposite());
                level.blockEntityChanged(worldPosition);
            }
        }
    }

    public void observeOutput(ServerLevel level, Direction side) {
        BlockPos neighbor = worldPosition.relative(side);
        if (!level.hasChunkAt(neighbor)) return;
        int index = side.get2DDataValue();
        int observed = goldOutput(level, neighbor, side.getOpposite());
        int previous = previousGold[index];
        if (observed == previous) return;
        previousGold[index] = observed;
        level.blockEntityChanged(worldPosition);

        ItemStack stored = getItem(0);
        if (previous != UNKNOWN && observed > previous && (stored.isEmpty() || stored.getCount() < getMaxStackSize(stored))
                && level.getRandom().nextInt(5) == 0) {
            if (stored.isEmpty()) {
                setItem(0, new ItemStack(WitcheryItems.ALL.get("ingredient_silverdust").get()));
            } else {
                stored.grow(1);
                setChanged();
            }
        }
    }

    private static int goldOutput(ServerLevel level, BlockPos pos, Direction towardsVat) {
        if (level.getBlockEntity(pos) instanceof WorldlyContainer machine) {
            // Legacy checks the sided rules for every slot. The furnace's output is visible here even though horizontal hoppers only reach its fuel.
            for (int slot = 0; slot < machine.getContainerSize(); slot++) {
                ItemStack stack = machine.getItem(slot);
                if (stack.is(Items.GOLD_INGOT) && machine.canTakeItemThroughFace(slot, stack, towardsVat)
                        && !machine.canPlaceItemThroughFace(slot, stack, towardsVat)) {
                    return stack.getCount();
                }
            }
        }
        return 0;
    }

    @Override
    public void setChanged() {
        super.setChanged();
        if (level instanceof ServerLevel server) {
            BlockState current = getBlockState();
            int piles = isEmpty() ? 0 : Math.max(1, getItem(0).getCount() / 8);
            if (current.getValue(SilverVatBlock.DUST_PILES) != piles) {
                server.setBlock(worldPosition, current.setValue(SilverVatBlock.DUST_PILES, piles), Block.UPDATE_CLIENTS);
            }
        }
    }

    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        if (level instanceof ServerLevel server) Containers.dropContents(server, pos, this);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        ContainerHelper.saveAllItems(output, items);
        output.putIntArray("GoldOutputBySide", previousGold.clone());
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        items.clear();
        ContainerHelper.loadAllItems(input, items);
        getItem(0).limitSize(getMaxStackSize(getItem(0)));
        previousGold = input.getIntArray("GoldOutputBySide").filter(counts -> counts.length == 4)
                .orElseGet(() -> new int[] {UNKNOWN, UNKNOWN, UNKNOWN, UNKNOWN});
    }

    @Override
    public int getContainerSize() {
        return items.size();
    }

    @Override
    public boolean isEmpty() {
        return getItem(0).isEmpty();
    }

    @Override
    public ItemStack getItem(int slot) {
        return items.get(slot);
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        ItemStack removed = ContainerHelper.removeItem(items, slot, amount);
        if (!removed.isEmpty()) setChanged();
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
    public void clearContent() {
        items.clear();
        setChanged();
    }

    @Override
    public int[] getSlotsForFace(Direction side) {
        return OUTPUT_SLOTS;
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return false;
    }

    @Override
    public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable Direction side) {
        return false;
    }

    @Override
    public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
        return true;
    }
}
