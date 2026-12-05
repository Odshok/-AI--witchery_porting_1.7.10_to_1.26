package com.witcheryport.brew;

/** How much effect a brew can carry (raised by its modifiers) and how much its effects use. */
public class EffectLevels {
    private int max;
    private int used;
    private int effects;

    /** Raises the capacity by {@code increment} unless it has already reached {@code ceiling}. */
    public void increaseIf(int increment, int ceiling) {
        if (max < ceiling) {
            max += increment;
        }
    }

    public int max() {
        return max;
    }

    public int remaining() {
        return max - used;
    }

    public int used() {
        return used;
    }

    public int effectCount() {
        return effects;
    }

    public boolean tryConsume(int level) {
        if (level + used <= max) {
            used += level;
            effects++;
            return true;
        }
        return false;
    }

    public boolean hasEffects() {
        return used > 0;
    }
}
