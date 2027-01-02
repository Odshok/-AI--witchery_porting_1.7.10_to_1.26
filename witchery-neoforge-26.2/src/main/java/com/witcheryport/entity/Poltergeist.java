package com.witcheryport.entity;

import com.witcheryport.registry.WitcherySounds;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/**
 * A poltergeist: a mischievous ghost that, every five seconds, goes for the nearest picture or item frame within 16
 * blocks (and smashes it), otherwise for items lying around, which it flings about. TODO: rummaging through the
 * containers near its summoner.
 */
public class Poltergeist extends SummonedUndead {
    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return WitcherySounds.SPECTRE_DEATH;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return WitcherySounds.SPECTRE_DEATH;
    }

    private int attackTimer;

    public Poltergeist(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.FOLLOW_RANGE, 20.0).add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.ATTACK_DAMAGE, 3.0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0, false));
        goalSelector.addGoal(4, new WaterAvoidingRandomStrollGoal(this, 1.0));
        goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
    }

    public int getAttackTimer() {
        return attackTimer;
    }

    @Override
    public void handleEntityEvent(byte id) {
        if (id == 4) {
            attackTimer = 15;
        } else {
            super.handleEntityEvent(id);
        }
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (attackTimer > 0) {
            attackTimer--;
        }
        if (!(level() instanceof ServerLevel level) || tickCount % 100 != 0) {
            return;
        }
        AABB bounds = getBoundingBox().inflate(16.0);
        for (HangingEntity hanging : level.getEntitiesOfClass(HangingEntity.class, bounds)) {
            if (distanceToSqr(hanging) <= 9.0) {
                hanging.hurtServer(level, damageSources().mobAttack(this), 3.0F);
                swing();
            } else {
                getNavigation().moveTo(hanging.getX(), hanging.getY(), hanging.getZ(), 1.0);
            }
            return;
        }
        for (ItemEntity dropped : level.getEntitiesOfClass(ItemEntity.class, bounds)) {
            if (distanceToSqr(dropped) <= 9.0) {
                dropped.setDeltaMovement(-0.3 + random.nextDouble() * 0.6, 0.1 + random.nextDouble() * 0.2, -0.3 + random.nextDouble() * 0.6);
                swing();
            } else {
                getNavigation().moveTo(dropped.getX(), dropped.getY(), dropped.getZ(), 1.0);
            }
            return;
        }
    }

    private void swing() {
        attackTimer = 15;
        level().broadcastEntityEvent(this, (byte) 4);
    }
}
