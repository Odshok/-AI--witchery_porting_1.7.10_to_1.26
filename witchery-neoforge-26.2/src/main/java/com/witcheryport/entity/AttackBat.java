package com.witcheryport.entity;

import java.util.UUID;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * A bat that belongs to a player: it flies at whatever creature the owner is looking at (within 32 blocks), bites it
 * for 4 magic damage and is gone. It disappears after fifteen seconds. Without a target it flutters like any bat.
 */
public class AttackBat extends Bat {
    private static final int LIFETIME = 300;

    private @Nullable UUID owner;

    public AttackBat(EntityType<? extends Bat> type, Level level) {
        super(type, level);
    }

    public void setOwner(Player player) {
        owner = player.getUUID();
    }

    private @Nullable Player owner() {
        return owner == null ? null : level().getPlayerByUUID(owner);
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        if (tickCount > LIFETIME) {
            level.sendParticles(ParticleTypes.SMOKE, getX(), getY() + 0.3, getZ(), 8, 0.2, 0.2, 0.2, 0.02);
            discard();
            return;
        }
        Player master = owner();
        LivingEntity target = master == null || master.level() != level ? null : lookedAt(master);
        if (target == null) {
            super.customServerAiStep(level);
            return;
        }
        setResting(false);
        Vec3 direction = target.getEyePosition().subtract(position());
        double distance = direction.length();
        if (distance > 0.0 && level.clip(new ClipContext(position(), target.getEyePosition(), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType()
                == net.minecraft.world.phys.HitResult.Type.MISS) {
            setDeltaMovement(getDeltaMovement().add(direction.scale(0.1 / distance)));
            setYRot((float) (Math.atan2(getDeltaMovement().z, getDeltaMovement().x) * 180.0 / Math.PI) - 90.0F);
            zza = 0.5F;
        } else {
            super.customServerAiStep(level);
        }
        for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(0.2, 0.0, 0.2))) {
            if (victim != master && !(victim instanceof Bat) && victim.isAlive()) {
                victim.hurtServer(level, damageSources().indirectMagic(this, master), 4.0F);
                level.sendParticles(ParticleTypes.DAMAGE_INDICATOR, victim.getX(), victim.getY() + victim.getBbHeight() * 0.5, victim.getZ(), 6, 0.2, 0.2, 0.2, 0.1);
                discard();
                return;
            }
        }
    }

    /** The living creature (not a bat) closest to where the master looks, within 32 blocks, or null. */
    private static @Nullable LivingEntity lookedAt(Player master) {
        Vec3 eye = master.getEyePosition();
        Vec3 look = master.getLookAngle();
        LivingEntity best = null;
        double bestAlign = 0.98;
        for (LivingEntity candidate : master.level().getEntitiesOfClass(LivingEntity.class, master.getBoundingBox().inflate(32.0))) {
            if (candidate == master || candidate instanceof Bat || !candidate.isAlive()) {
                continue;
            }
            Vec3 toward = candidate.getEyePosition().subtract(eye);
            double length = toward.length();
            if (length > 32.0 || length < 1.0e-3) {
                continue;
            }
            double align = toward.scale(1.0 / length).dot(look);
            if (align > bestAlign && master.hasLineOfSight(candidate)) {
                bestAlign = align;
                best = candidate;
            }
        }
        return best;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if (owner != null) {
            output.putString("Owner", owner.toString());
        }
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        String stored = input.getStringOr("Owner", "");
        owner = stored.isEmpty() ? null : UUID.fromString(stored);
    }
}
