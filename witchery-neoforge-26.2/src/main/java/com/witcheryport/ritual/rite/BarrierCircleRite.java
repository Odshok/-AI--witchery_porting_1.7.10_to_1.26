package com.witcheryport.ritual.rite;

import com.witcheryport.block.BarrierBlock;
import com.witcheryport.ritual.ActiveRitual;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A dome-less cylinder of barrier blocks: a floor under the circle, a wall at the radius and a lid on top. Every second
 * the cells are drawn (renewed) with a short lifetime, so the barrier fades as soon as the rite ends.
 */
public class BarrierCircleRite extends ProtectionCircleRite {
    private static final int CELL_LIFETIME_TICKS = 30;

    private final int height;
    private final boolean blocksPlayers;

    public BarrierCircleRite(int radius, int height, float upkeepPowerCost, boolean blocksPlayers, int secondsToLive) {
        super(radius, upkeepPowerCost, secondsToLive);
        this.height = height;
        this.blocksPlayers = blocksPlayers;
    }

    @Override
    protected void update(ServerLevel level, BlockPos centre, long age, ActiveRitual ritual) {
        if (age % 20 != 0) {
            return;
        }
        java.util.UUID owner = ritual.getInitiatingPlayer(level) == null ? null : ritual.getInitiatingPlayer(level).getUUID();
        int r2 = radius * radius;
        BlockPos.MutableBlockPos cell = new BlockPos.MutableBlockPos();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                int d2 = dx * dx + dz * dz;
                if (d2 > r2) {
                    continue;
                }
                // floor and lid cover the whole disc; the wall only the outermost ring
                draw(level, cell.set(centre.getX() + dx, centre.getY() - 1, centre.getZ() + dz), owner);
                draw(level, cell.set(centre.getX() + dx, centre.getY() + height, centre.getZ() + dz), owner);
                if (d2 >= r2 - radius) {
                    for (int dy = 0; dy < height; dy++) {
                        draw(level, cell.set(centre.getX() + dx, centre.getY() + dy, centre.getZ() + dz), owner);
                    }
                }
            }
        }
    }

    private void draw(ServerLevel level, BlockPos pos, java.util.UUID owner) {
        BlockState existing = level.getBlockState(pos);
        boolean isBarrier = existing.getBlock() instanceof BarrierBlock;
        if (isBarrier || existing.isAir() || existing.canBeReplaced()) {
            BarrierBlock.place(level, pos, CELL_LIFETIME_TICKS, blocksPlayers, owner, isBarrier);
        }
    }
}
