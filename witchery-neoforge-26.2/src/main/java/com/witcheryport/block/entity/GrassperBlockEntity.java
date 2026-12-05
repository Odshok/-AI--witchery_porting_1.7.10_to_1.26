package com.witcheryport.block.entity;

import java.util.ArrayList;
import java.util.List;

import com.witcheryport.registry.WitcheryBlockEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** The single item a grassper holds up (legacy TileEntityGrassper). */
public class GrassperBlockEntity extends BlockEntity {
    private ItemStack stack = ItemStack.EMPTY;

    public GrassperBlockEntity(BlockPos pos, BlockState state) {
        super(WitcheryBlockEntities.GRASSPER.get(), pos, state);
    }

    public ItemStack getStack() {
        return stack;
    }

    public void setStack(ItemStack stack) {
        this.stack = stack;
        setChanged();
        if (level != null && !level.isClientSide()) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        }
    }

    /** Grasspers holding something within five blocks of a circle, on its level (legacy BlockCircle). */
    public static List<GrassperBlockEntity> around(Level level, BlockPos circle) {
        List<GrassperBlockEntity> found = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(circle.offset(-5, 0, -5), circle.offset(5, 0, 5))) {
            if (level.getBlockEntity(pos) instanceof GrassperBlockEntity grassper && !grassper.stack.isEmpty()) {
                found.add(grassper);
            }
        }
        return found;
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (!stack.isEmpty()) {
            output.store("Item", ItemStack.OPTIONAL_CODEC, stack);
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        stack = input.read("Item", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY);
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
