package com.witcheryport.entity;

import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

import com.witcheryport.registry.WitcheryEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;

/** A flying branch symbol. The server owns the collision and its effect. */
public final class SpellProjectile extends Projectile {
    private static final int MAX_FLIGHT_TICKS = 200;
    private static final EntityDataAccessor<Integer> COLOR = SynchedEntityData.defineId(SpellProjectile.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> SIZE = SynchedEntityData.defineId(SpellProjectile.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Boolean> CURSE = SynchedEntityData.defineId(SpellProjectile.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> FALLING = SynchedEntityData.defineId(SpellProjectile.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Vector3fc> THRUST = SynchedEntityData.defineId(SpellProjectile.class, EntityDataSerializers.VECTOR3);

    /** A positive fuse invokes the effect with a MISS if no collision comes first. */
    public record Flight(int color, float size, boolean curse, boolean fallsToEarth, int fuseTicks) {
    }

    @FunctionalInterface
    public interface Impact {
        void apply(ServerLevel level, LivingEntity caster, HitResult hit, Vec3 velocity, int strength);
    }

    private @Nullable Impact effect;
    private int strength;
    private int fuseTicks;

    public SpellProjectile(EntityType<? extends SpellProjectile> type, Level level) {
        super(type, level);
    }

    public static @Nullable SpellProjectile launch(ServerLevel level, LivingEntity caster, Flight flight, int strength, Impact effect) {
        Vec3 look = caster.getViewVector(1.0F);
        SpellProjectile projectile = prepare(level, caster, flight, strength, effect, caster.getEyePosition().add(0, -0.1, 0), look);
        // Keep the original forward offset when it won't skip a point-blank target.
        projectile.setDeltaMovement(look.scale(1.5));
        HitResult ahead = ProjectileUtil.getHitResultOnMoveVector(projectile, projectile::canHitEntity);
        if (ahead.getType() == HitResult.Type.MISS) {
            projectile.setPos(ahead.getLocation());
        }
        projectile.setDeltaMovement(Vec3.ZERO);
        if (!level.addFreshEntity(projectile)) {
            return null;
        }
        level.playSound(null, caster.blockPosition(), SoundEvents.GHAST_SHOOT, SoundSource.PLAYERS, 1.0F, 1.0F);
        return projectile;
    }

    public static void launchAimed(ServerLevel level, LivingEntity caster, Flight flight, Impact effect, Vec3 start, Vec3 direction) {
        level.addFreshEntity(prepare(level, caster, flight, 1, effect, start, direction.normalize()));
    }

    private static SpellProjectile prepare(ServerLevel level, LivingEntity caster, Flight flight, int strength,
            Impact effect, Vec3 start, Vec3 direction) {
        SpellProjectile projectile = new SpellProjectile(WitcheryEntities.SPELL.get(), level);
        projectile.setOwner(caster);
        projectile.effect = effect;
        projectile.strength = strength;
        projectile.fuseTicks = flight.fuseTicks();
        projectile.entityData.set(COLOR, flight.color());
        projectile.entityData.set(SIZE, flight.size());
        projectile.entityData.set(CURSE, flight.curse());
        projectile.entityData.set(FALLING, flight.fallsToEarth() && strength == 1);
        Vec3 thrust = direction.scale(0.3);
        projectile.entityData.set(THRUST, new Vector3f((float) thrust.x, (float) thrust.y, (float) thrust.z));

        projectile.setPos(start);
        return projectile;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(COLOR, 0xFF0000);
        builder.define(SIZE, 1.0F);
        builder.define(CURSE, false);
        builder.define(FALLING, false);
        builder.define(THRUST, new Vector3f());
    }

    public int color() {
        return entityData.get(COLOR);
    }

    public float spriteSize() {
        return entityData.get(SIZE);
    }

    @Override
    protected boolean canHitEntity(Entity target) {
        return (tickCount >= 25 || target != getOwner()) && super.canHitEntity(target);
    }

    @Override
    public void tick() {
        if (isRemoved()) {
            return;
        }
        super.tick();
        Vec3 next = position().add(getDeltaMovement());
        boolean curse = entityData.get(CURSE);
        if (level() instanceof ServerLevel server) {
            if (effect == null || !(getOwner() instanceof LivingEntity caster) || !caster.isAlive()
                    || !server.hasChunkAt(BlockPos.containing(next))) {
                discard();
                return;
            }
            HitResult hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
            if (hit.getType() != HitResult.Type.MISS && !EventHooks.onProjectileImpact(this, hit)) {
                impact(server, caster, hit, curse);
                return;
            }
            if (fuseTicks > 0 && tickCount >= fuseTicks) {
                impact(server, caster, hit.getType() == HitResult.Type.MISS ? hit : miss(next), curse);
                return;
            }
            if (tickCount >= MAX_FLIGHT_TICKS) {
                discard();
                return;
            }
        }

        setPos(next);
        Vector3fc thrust = entityData.get(THRUST);
        Vec3 acceleration = new Vec3(thrust.x(), thrust.y(), thrust.z());
        if (entityData.get(FALLING)) {
            acceleration = acceleration.scale(Math.pow(0.8, tickCount));
            setDeltaMovement(getDeltaMovement().add(acceleration).add(0, -0.05, 0));
        } else {
            setDeltaMovement(getDeltaMovement().add(acceleration).scale(isInWater() ? 0.8 : 0.95));
        }
        if (level().isClientSide()) {
            level().addParticle(curse ? ParticleTypes.WITCH : ParticleTypes.ITEM_SLIME, next.x, next.y + 0.5, next.z, 0, 0, 0);
            if (curse) {
                level().addParticle(ParticleTypes.FLAME, next.x, next.y + 0.5, next.z, 0, 0, 0);
            }
            if (isInWater()) {
                Vec3 motion = getDeltaMovement();
                level().addParticle(ParticleTypes.BUBBLE, next.x, next.y, next.z, motion.x, motion.y, motion.z);
            }
        }
    }

    private static HitResult miss(Vec3 position) {
        return net.minecraft.world.phys.BlockHitResult.miss(position, net.minecraft.core.Direction.UP, BlockPos.containing(position));
    }

    private void impact(ServerLevel level, LivingEntity caster, HitResult hit, boolean curse) {
        Impact collision = effect;
        if (collision == null) {
            return;
        }
        effect = null;
        Vec3 at = hit.getLocation();
        setPos(at);
        discard();
        level.sendParticles(curse ? ParticleTypes.WITCH : ParticleTypes.ITEM_SLIME, at.x, at.y, at.z, 16, 0.25, 0.25, 0.25, 0.05);
        level.playSound(null, BlockPos.containing(at), curse ? SoundEvents.ENDER_DRAGON_HURT : SoundEvents.SLIME_SQUISH,
                SoundSource.PLAYERS, 1.0F, 1.0F);
        collision.apply(level, caster, hit, getDeltaMovement(), strength);
    }
}
