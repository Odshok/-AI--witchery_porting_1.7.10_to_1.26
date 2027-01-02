package com.witcheryport.ritual;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;

/** A ritual: what its circle must look like, what it sacrifices, when it can be done, and the rite it performs. */
public class Ritual {
    public enum Trait {
        ONLY_AT_NIGHT, ONLY_AT_DAY, ONLY_IN_RAIN, ONLY_IN_STORM, ONLY_OVERWORLD
    }

    private final int id;
    private final String name;
    private final Rite rite;
    private final Sacrifice sacrifice;
    private final EnumSet<Trait> traits;
    private final List<Circle> circles;

    public Ritual(int id, String name, Rite rite, Sacrifice sacrifice, EnumSet<Trait> traits, List<Circle> circles) {
        this.id = id;
        this.name = name;
        this.rite = rite;
        this.sacrifice = sacrifice;
        this.traits = traits;
        this.circles = circles;
    }

    public List<Circle> circles() { return List.copyOf(circles); }
    public EnumSet<Trait> traits() { return traits.clone(); }
    public Sacrifice sacrifice() { return sacrifice; }

    public int id() {
        return id;
    }

    /** Lang key of the ritual's name, e.g. {@code witchery.rite.storm}. */
    public String name() {
        return name;
    }

    /** Blocks around the circle the ritual's sacrifices may lie in: the radius of its largest ring (4 with no ring). */
    public int getMaxDistance() {
        int max = circles.isEmpty() ? 4 : 0;
        for (Circle circle : circles) {
            max = Math.max(max, circle.getRadius());
        }
        return max;
    }

    public boolean isMatch(ServerLevel level, BlockPos circlePos, List<Circle> nearbyCircles, List<net.minecraft.world.entity.item.ItemEntity> items,
            boolean isDay, boolean isRaining, boolean isThundering) {
        if (traits.contains(Trait.ONLY_AT_NIGHT) && isDay || traits.contains(Trait.ONLY_AT_DAY) && !isDay
                || traits.contains(Trait.ONLY_IN_RAIN) && !isRaining || traits.contains(Trait.ONLY_IN_STORM) && !isThundering
                || traits.contains(Trait.ONLY_OVERWORLD) && level.dimension() != net.minecraft.world.level.Level.OVERWORLD) {
            return false;
        }
        if (!circles.isEmpty()) {
            List<Circle> toFind = new ArrayList<>(circles);
            for (Circle found : nearbyCircles) {
                if (found.isComplete()) {
                    for (int i = 0; i < toFind.size(); i++) {
                        if (found.isMatch(toFind.get(i))) {
                            toFind.remove(i);
                            break;
                        }
                    }
                }
                if (toFind.isEmpty()) {
                    break;
                }
            }
            if (!toFind.isEmpty()) {
                return false;
            }
        }
        return sacrifice.isMatch(new Sacrifice.Offering(level, circlePos, getMaxDistance(), items));
    }

    public List<RitualStep> createSteps(AABB bounds) {
        List<RitualStep> steps = new ArrayList<>();
        sacrifice.addSteps(steps, bounds, getMaxDistance());
        rite.addSteps(steps);
        return steps;
    }
}
