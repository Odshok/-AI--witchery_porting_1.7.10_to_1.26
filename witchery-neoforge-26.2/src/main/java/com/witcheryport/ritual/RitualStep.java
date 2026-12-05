package com.witcheryport.ritual;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;

/**
 * One stage of a running ritual. The circle runs the first step of its first ritual every tick; a step decides by
 * its {@link Result} whether to wait, finish, or abort (refunding what was sacrificed).
 */
public abstract class RitualStep {
    public enum Result {
        /** keep waiting, run this step again next tick */
        STARTING,
        /** the ritual keeps running without further steps (e.g. a protective field) */
        UPKEEP,
        COMPLETED,
        ABORTED,
        /** abort and give back the items sacrificed so far */
        ABORTED_REFUND
    }

    /** An item taken from the circle, with where it was, so an aborted ritual can drop it again. */
    public record SacrificedItem(ItemStack stack, BlockPos location) {
    }

    /** If true the step happens at the ritual's relocated position (a bound waystone) instead of at the circle. */
    private final boolean canRelocate;

    /** The circle running this step; relocated steps still draw their power at the circle, not at the relocated spot. */
    protected BlockPos circle;

    protected RitualStep(boolean canRelocate) {
        this.canRelocate = canRelocate;
    }

    /** Relocated rites may happen at most this far from the circle: 50 blocks plus 50 per coven member. */
    private static final int BASE_RELOCATE_DISTANCE = 50;

    public final Result run(ServerLevel level, BlockPos circlePos, long ticks, ActiveRitual ritual) {
        this.circle = circlePos;
        BlockPos target = circlePos;
        if (canRelocate && ritual.getLocation() != null) {
            int maxDistance = BASE_RELOCATE_DISTANCE + BASE_RELOCATE_DISTANCE * ritual.covenSize();
            if (ritual.getLocation().distSqr(circlePos) > (double) maxDistance * maxDistance) {
                ritual.sendMessage(level, "witchery.rite.toofaraway");
                return Result.ABORTED_REFUND;
            }
            target = ritual.getLocation();
        }
        return process(level, target, ticks, ritual);
    }

    protected abstract Result process(ServerLevel level, BlockPos pos, long ticks, ActiveRitual ritual);

    public int getCurrentStage() {
        return 0;
    }
}
