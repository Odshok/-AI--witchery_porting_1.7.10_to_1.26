package com.witcheryport.block.entity;

import com.witcheryport.item.PoppetItem;
import com.witcheryport.poppet.PoppetShelves;
import com.witcheryport.registry.WitcheryBlockEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** The nine poppets of a poppet shelf (legacy TileEntityPoppetShelf). Every shelf is listed in its level's PoppetShelves
 * and keeps its chunk loaded (PoppetShelfChunks); the poppets are sent to clients for the renderer. */
public class PoppetShelfBlockEntity extends BaseContainerBlockEntity {
    public static final int SIZE = 9;
    private NonNullList<ItemStack> items = NonNullList.withSize(SIZE, ItemStack.EMPTY);

    public PoppetShelfBlockEntity(BlockPos pos, BlockState state) {
        super(WitcheryBlockEntities.POPPET_SHELF.get(), pos, state);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null) {
            com.witcheryport.poppet.ShelfCompass.loaded(level, worldPosition);
        }
        if (level instanceof ServerLevel server) {
            PoppetShelves.get(server).add(worldPosition);
            com.witcheryport.poppet.PoppetShelfChunks.force(server, worldPosition);
        }
    }

    /** Unloaded or removed: shelf compasses no longer see it (setRemoved also runs when its chunk unloads). */
    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level != null) {
            com.witcheryport.poppet.ShelfCompass.unloaded(level, worldPosition);
        }
    }

    /** The shelf is broken or replaced: its poppets drop and it leaves the list and its chunk is no longer kept loaded. */
    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        super.preRemoveSideEffects(pos, state);
        if (level instanceof ServerLevel server) {
            PoppetShelves.get(server).remove(pos);
            com.witcheryport.poppet.PoppetShelfChunks.release(server, pos);
        }
    }

    @Override
    public int getContainerSize() {
        return SIZE;
    }

    @Override
    public int getMaxStackSize() {
        return 1;
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        return PoppetItem.typeOf(stack) != null;
    }

    @Override
    protected NonNullList<ItemStack> getItems() {
        return items;
    }

    @Override
    protected void setItems(NonNullList<ItemStack> items) {
        this.items = items;
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.witchery.poppetshelf");
    }

    @Override
    protected AbstractContainerMenu createMenu(int containerId, Inventory inventory) {
        return new com.witcheryport.menu.PoppetShelfMenu(containerId, inventory, this);
    }

    /** Every change of the poppets reaches nearby clients, which draw them on the shelf. */
    @Override
    public void setChanged() {
        super.setChanged();
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
        }
    }

    @Override
    public net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ClientGamePacketListener> getUpdatePacket() {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public net.minecraft.nbt.CompoundTag getUpdateTag(net.minecraft.core.HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        items = NonNullList.withSize(SIZE, ItemStack.EMPTY);
        ContainerHelper.loadAllItems(input, items);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        ContainerHelper.saveAllItems(output, items);
    }
}
