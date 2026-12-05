package com.witcheryport.block.entity;

import com.witcheryport.registry.WitcheryBlockEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** When a crystal ball was last gazed into: it can be used again 100 ticks later (legacy TileEntityCrystalBall). */
public class CrystalBallBlockEntity extends BlockEntity {
    public static final long RECHARGE_TICKS = 100L;

    private long lastUsedTime;

    public CrystalBallBlockEntity(BlockPos pos, BlockState state) {
        super(WitcheryBlockEntities.CRYSTAL_BALL.get(), pos, state);
    }

    public boolean canBeUsed() {
        return level != null && level.getGameTime() - lastUsedTime > RECHARGE_TICKS;
    }

    public void onUsed() {
        if (level != null) {
            lastUsedTime = level.getGameTime();
            setChanged();
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putLong("LastUsedTime", lastUsedTime);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        lastUsedTime = input.getLongOr("LastUsedTime", 0L);
    }
}
