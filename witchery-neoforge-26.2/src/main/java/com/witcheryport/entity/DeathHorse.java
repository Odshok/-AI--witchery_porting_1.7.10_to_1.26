package com.witcheryport.entity;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.level.Level;

/** The horse of Death: an ordinary horse that gives no experience. */
public class DeathHorse extends Horse {
    public DeathHorse(EntityType<? extends Horse> type, Level level) {
        super(type, level);
        this.xpReward = 0;
    }
}
