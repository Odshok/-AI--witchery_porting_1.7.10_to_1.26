package com.witcheryport.block.entity;

import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.witcheryport.registry.WitcheryBlockEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** A block of a ritual barrier. It vanishes when its countdown runs out, so a barrier only lasts while its rite renews it. */
public class BarrierBlockEntity extends BlockEntity {
    private int ticksUntilExpiration = 60;
    private boolean blocksPlayers;
    private @Nullable UUID owner;

    public BarrierBlockEntity(BlockPos pos, BlockState state) {
        super(WitcheryBlockEntities.BARRIER.get(), pos, state);
    }

    public void setup(int ticks, boolean blocksPlayers, @Nullable UUID owner) {
        this.ticksUntilExpiration = ticks;
        this.blocksPlayers = blocksPlayers;
        this.owner = owner;
        setChanged();
    }

    /** Players walk through a barrier that does not block them, their own barrier, or (creative) while sneaking. */
    public boolean letsPass(Player player) {
        return !blocksPlayers || player.getUUID().equals(owner) || player.isCreative() && player.isShiftKeyDown();
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, BarrierBlockEntity barrier) {
        if (--barrier.ticksUntilExpiration <= 0) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putInt("RemainingTicks", ticksUntilExpiration);
        output.putBoolean("BlocksPlayers", blocksPlayers);
        if (owner != null) {
            output.putString("Owner", owner.toString());
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        ticksUntilExpiration = input.getIntOr("RemainingTicks", 60);
        blocksPlayers = input.getBooleanOr("BlocksPlayers", false);
        String stored = input.getStringOr("Owner", "");
        owner = stored.isEmpty() ? null : UUID.fromString(stored);
    }
}
