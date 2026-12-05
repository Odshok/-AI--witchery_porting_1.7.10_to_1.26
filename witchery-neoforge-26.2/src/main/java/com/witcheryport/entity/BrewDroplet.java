package com.witcheryport.entity;

import com.witcheryport.brew.BrewData;
import com.witcheryport.brew.Brewing;
import com.witcheryport.brew.EffectModifiers;
import com.witcheryport.registry.WitcheryEntities;

import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.ThrowableProjectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** One drop of a liquid cauldron ritual. Only the first surface or creature it hits receives the brew. */
public final class BrewDroplet extends ThrowableProjectile {
    private static final EntityDataAccessor<Integer> COLOR = SynchedEntityData.defineId(BrewDroplet.class, EntityDataSerializers.INT);
    private BrewData brew = BrewData.EMPTY;

    public BrewDroplet(EntityType<? extends BrewDroplet> type, Level level) {
        super(type, level);
    }

    public BrewDroplet(ServerLevel level, Vec3 start, BrewData brew) {
        this(WitcheryEntities.DROPLET.get(), level);
        setPos(start);
        setBrew(brew);
    }

    private void setBrew(BrewData brew) {
        this.brew = brew;
        entityData.set(COLOR, brew.color());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(COLOR, 0);
    }

    @Override
    public void tick() {
        if (level() instanceof ServerLevel && (brew.items().isEmpty() || getY() < level().getMinY())) {
            discard();
            return;
        }
        super.tick();
        if (level().isClientSide() && isAlive()) {
            level().addParticle(particle(), getX(), getY(), getZ(), 0, 0, 0);
        }
    }

    private ColorParticleOption particle() {
        return ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, 0xFF000000 | entityData.get(COLOR));
    }

    @Override
    public boolean canUsePortal(boolean ignorePassenger) {
        return false;
    }

    @Override
    protected boolean canHitEntity(Entity entity) {
        return entity instanceof LivingEntity && super.canHitEntity(entity);
    }

    @Override
    protected void onHit(HitResult hit) {
        super.onHit(hit);
        if (!(level() instanceof ServerLevel level)) {
            return;
        }
        Vec3 at = hit.getLocation();
        EffectModifiers modifiers = new EffectModifiers(1.0, 1.0, false, at, null);
        modifiers.ritualised = true;
        modifiers.covenSize = 1;
        if (hit instanceof BlockHitResult block) {
            Brewing.applyToBlock(level, block.getBlockPos(), block.getDirection(), 1, brew.items(), modifiers);
        } else if (hit instanceof EntityHitResult entity && entity.getEntity() instanceof LivingEntity living) {
            Brewing.applyToEntity(level, living, brew.items(), modifiers);
        }
        level.sendParticles(particle(), at.x, at.y, at.z, 6, 0.15, 0.15, 0.15, 0);
        discard();
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setBrew(input.read("Brew", BrewData.CODEC).orElse(BrewData.EMPTY));
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.store("Brew", BrewData.CODEC, brew);
    }
}
