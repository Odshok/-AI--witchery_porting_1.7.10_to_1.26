package com.witcheryport.brew;

import org.jspecify.annotations.Nullable;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** What the ingredients before an effect do to it (power, duration, inversion and so on), and the circumstances of its landing. */
public class EffectModifiers {
    public int strength;
    public int duration;
    public boolean noParticles;
    public boolean inverted;
    public boolean disableBlockTarget;
    public boolean disableEntityTarget;
    public boolean strengthCeilingDisabled;
    public boolean powerCeilingDisabled;
    /** Set when a cauldron works the brew as a ritual (legacy ModifiersEffect.ritualised). */
    public boolean ritualised;
    public int covenSize;
    /** The data the ingredient being applied was remembered with (see {@link Brewing#itemOf}), or null. */
    public @Nullable String data;
    public int totalStrength;
    public int totalDuration;
    public final EffectLevels levels = new EffectLevels();
    public final double powerScale;
    public final double durationScale;
    public final boolean glancing;
    public final @Nullable Vec3 impact;
    public final @Nullable Player caster;

    public EffectModifiers(double powerScale, double durationScale, boolean glancing, @Nullable Vec3 impact, @Nullable Player caster) {
        this.powerScale = powerScale;
        this.durationScale = durationScale;
        this.glancing = glancing;
        this.impact = impact;
        this.caster = caster;
    }

    public int getStrength() {
        return Math.max(strength, 0);
    }

    public int modifiedDuration(int ticks) {
        return (int) Math.min(Math.ceil(durationScale * ticks * (duration + 1)), Integer.MAX_VALUE);
    }

    /** Clears the modifiers an effect used up. */
    public void reset() {
        inverted = false;
        strength = 0;
        duration = 0;
        noParticles = false;
    }

    public void increaseStrength(int amount) {
        if (totalStrength < 7 || powerCeilingDisabled) {
            strength += amount;
            totalStrength += amount;
        }
    }

    public void increaseDuration(int amount) {
        if (totalDuration < 7 || powerCeilingDisabled) {
            duration += amount;
            totalDuration += amount;
        }
    }
}
