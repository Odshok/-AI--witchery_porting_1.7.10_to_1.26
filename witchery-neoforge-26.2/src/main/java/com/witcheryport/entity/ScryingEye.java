package com.witcheryport.entity;

import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** Invisible, rising viewpoint used by the crystal ball. */
public final class ScryingEye extends Entity {
    private static final int LIFETIME = 200;
    private final InterpolationHandler interpolation = new InterpolationHandler(this, 2);

    public ScryingEye(EntityType<? extends ScryingEye> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    @Override
    public void tick() {
        super.tick();
        interpolation.interpolate();
        if (level() instanceof ServerLevel) {
            if (tickCount >= LIFETIME) discard();
            else setPos(getX(), getY() + 0.5, getZ());
        }
    }

    @Override
    public InterpolationHandler getInterpolation() {
        return interpolation;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource damage, float amount) {
        return false;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
    }
}
