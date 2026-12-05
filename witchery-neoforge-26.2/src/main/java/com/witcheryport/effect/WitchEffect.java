package com.witcheryport.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/**
 * A Witchery mob effect. What each one does is in {@link WitchEffectEvents} (and its attribute changes in WitcheryEffects),
 * looked up by {@link #getName()}.
 */
public class WitchEffect extends MobEffect {
    private String name = "";

    public WitchEffect(MobEffectCategory category, int color) {
        super(category, color);
    }

    public WitchEffect named(String name) {
        this.name = name;
        return this;
    }

    public String getName() {
        return name;
    }
}
