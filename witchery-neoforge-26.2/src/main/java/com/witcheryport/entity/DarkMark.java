package com.witcheryport.entity;

import com.witcheryport.Witchery;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The five-minute floating skull created by Morsmordre. */
public final class DarkMark extends Mob {
    private static final int LIFETIME = 5 * 60 * 20;
    private static final SoundEvent LAUGH = SoundEvent.createVariableRangeEvent(
            Identifier.fromNamespaceAndPath(Witchery.MODID, "mob.torment.laugh"));
    private int ticksAlive;

    public DarkMark(EntityType<? extends DarkMark> type, Level level) {
        super(type, level);
        setNoGravity(true);
        setPersistenceRequired();
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new LookAtPlayerGoal(this, Player.class, 16));
    }

    @Override
    public void aiStep() {
        super.aiStep();
        setDeltaMovement(Vec3.ZERO);
        if (level() instanceof ServerLevel level) {
            if (++ticksAlive > LIFETIME) {
                discard();
            } else if (ticksAlive % 4 == 0) {
                repel(level);
            }
        } else {
            for (int i = 0; i < 5; i++) {
                level().addParticle(ParticleTypes.LARGE_SMOKE, getRandomX(1.4), getRandomY(), getRandomZ(1.4), 0, 0, 0);
            }
        }
    }

    private void repel(ServerLevel level) {
        AABB area = new AABB(getX() - 10, level.getMinY(), getZ() - 10, getX() + 10, level.getMaxY() + 1, getZ() + 10);
        for (PathfinderMob mob : level.getEntitiesOfClass(PathfinderMob.class, area)) {
            Vec3 away = new Vec3(mob.getX() - getX(), 0, mob.getZ() - getZ());
            double distance = away.horizontalDistance();
            if (distance >= 0.01 && distance <= 10) {
                Vec3 motion = mob.getDeltaMovement();
                Vec3 push = away.scale(0.22 / distance);
                mob.setDeltaMovement(motion.x + push.x, Math.max(motion.y, 0.12), motion.z + push.z);
                mob.hurtMarked = true;
            }
        }
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return LAUGH;
    }

    @Override
    public int getAmbientSoundInterval() {
        return 80;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(Entity entity) {
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("TicksAlive", ticksAlive);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        ticksAlive = input.getIntOr("TicksAlive", 0);
    }
}
