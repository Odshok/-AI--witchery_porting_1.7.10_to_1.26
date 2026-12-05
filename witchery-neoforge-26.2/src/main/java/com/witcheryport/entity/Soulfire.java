package com.witcheryport.entity;

import com.witcheryport.registry.WitcheryDamage;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.projectile.hurtingprojectile.SmallFireball;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;

/** Small fireball with the Lord of Torment's second, demonic hit. */
public final class Soulfire extends SmallFireball {
    public Soulfire(EntityType<? extends Soulfire> type, Level level) {
        super(type, level);
    }

    @Override
    protected void onHitEntity(EntityHitResult hit) {
        super.onHitEntity(hit);
        if (level() instanceof ServerLevel level && hit.getEntity().isAlive()) {
            hit.getEntity().hurtServer(level, WitcheryDamage.demonic(level, this, getOwner()), 6.0F);
        }
    }
}
