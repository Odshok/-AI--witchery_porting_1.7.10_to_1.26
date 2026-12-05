package com.witcheryport.brew;

import org.jspecify.annotations.Nullable;

import net.minecraft.world.entity.player.Player;

/** How a thrown brew lands: how far it reaches and what kind of cloud (dispersal) it makes. */
public class ImpactModifiers {
    public int extent;
    public int lifetime;
    public boolean gas;
    public boolean liquid;
    public boolean triggered;
    /** The brew always splashes, whatever dispersal it was given (legacy ModifiersImpact.setOnlyInstant). */
    public boolean onlyInstant;
    public final @Nullable Player thrower;

    public ImpactModifiers(@Nullable Player thrower) {
        this.thrower = thrower;
    }
}
