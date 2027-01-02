package com.witcheryport.ritual.rite;

import java.util.List;

import com.witcheryport.Config;
import com.witcheryport.ritual.ActiveRitual;
import com.witcheryport.ritual.Rite;
import com.witcheryport.ritual.RiteState;
import com.witcheryport.ritual.RitualStep;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.clock.WorldClock;

/** Turns day into the middle of the night: jumps the world clock to midnight of the current day. */
public class EclipseRite implements Rite {
    private static final long TICKS_PER_DAY = 24000L;
    private static final long MIDNIGHT = 18000L;

    @Override
    public void addSteps(List<RitualStep> steps) {
        steps.add(new RitualStep(false) {
            @Override
            protected Result process(ServerLevel level, BlockPos pos, long ticks, ActiveRitual ritual) {
                if (ticks % 30 != 0) {
                    return Result.STARTING;
                }
                Holder<WorldClock> clock = level.dimensionType().defaultClock().orElse(null);
                if (clock == null) {
                    // a dimension without a day cycle: nothing to eclipse
                    ritual.sendMessage(level, "witchery.rite.noclock");
                    return Result.ABORTED_REFUND;
                }
                long previous = level.getData(RiteState.LAST_ECLIPSE.get());
                long gameTime = level.getGameTime();
                long cooldownTicks = Config.RITE_OF_ECLIPSE_COOLDOWN_SECONDS.get() * 20L;
                if (level.players().size() > 1 && previous >= 0 && gameTime - previous < cooldownTicks) {
                    ritual.sendMessage(level, "witchery.rite.eclipse.cooldown");
                    return Result.ABORTED_REFUND;
                }
                long now = level.clockManager().getTotalTicks(clock);
                level.clockManager().setTotalTicks(clock, now - now % TICKS_PER_DAY + MIDNIGHT);
                level.setData(RiteState.LAST_ECLIPSE.get(), gameTime);
                return Result.COMPLETED;
            }
        });
    }
}
