package com.witcheryport.registry;

import com.witcheryport.Witchery;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/** Sounds addressed by the Witchery client resource catalog. */
public final class WitcherySounds {
    public static final SoundEvent SPECTRE_AMBIENT = event("mob.spectre.spectre_say");
    public static final SoundEvent SPECTRE_HIT = event("mob.spectre.spectre_hit");
    public static final SoundEvent SPECTRE_DEATH = event("mob.spectre.spectre_die");
    public static final SoundEvent DRINK = event("random.drink");

    private WitcherySounds() {}

    public static SoundEvent event(String path) {
        return SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(Witchery.MODID, path));
    }
}
