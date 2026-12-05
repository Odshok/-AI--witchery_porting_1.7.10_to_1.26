package com.witcheryport.ritual.rite;

import java.util.List;

import com.witcheryport.power.PowerSources;
import com.witcheryport.ritual.ActiveRitual;
import com.witcheryport.ritual.Rite;
import com.witcheryport.ritual.RitualStep;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/**
 * A field that stays up after the ritual: after a short start-up it acts every tick, optionally draws power from the
 * nearest altar each tick (and collapses when that runs dry), and optionally ends after a number of seconds.
 */
public abstract class ProtectionCircleRite implements Rite {
    private static final int START_DELAY_TICKS = 20;

    protected final int radius;
    private final float upkeepPowerCost;
    private final int secondsToLive;

    protected ProtectionCircleRite(int radius, float upkeepPowerCost, int secondsToLive) {
        this.radius = radius;
        this.upkeepPowerCost = upkeepPowerCost;
        this.secondsToLive = secondsToLive;
    }

    /** Runs every tick while the field is up, centred on where the rite happens. */
    protected abstract void update(ServerLevel level, BlockPos centre, long age, ActiveRitual ritual);

    @Override
    public void addSteps(List<RitualStep> steps) {
        steps.add(new RitualStep(true) {
            private long age;

            @Override
            protected Result process(ServerLevel level, BlockPos pos, long ticks, ActiveRitual ritual) {
                age++;
                if (age == START_DELAY_TICKS) {
                    level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5F, 1.0F);
                }
                if (age < START_DELAY_TICKS) {
                    return Result.STARTING;
                }
                if (upkeepPowerCost > 0.0F && !PowerSources.consume(level, circle, upkeepPowerCost)) {
                    com.witcheryport.Witchery.LOGGER.debug("Upkeep power failed at {} age {}: near {}", circle, age, PowerSources.currentPowerNear(level, circle));
                    return Result.ABORTED;
                }
                if (secondsToLive > 0 && age - START_DELAY_TICKS >= secondsToLive * 20L) {
                    return Result.COMPLETED;
                }
                update(level, pos, age, ritual);
                return Result.UPKEEP;
            }
        });
    }
}
