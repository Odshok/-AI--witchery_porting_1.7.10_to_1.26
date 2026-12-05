package com.witcheryport.entity;

import java.util.UUID;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** A spectre: a fast ghost whose touch takes 15 percent of the health of its victim, whatever the armour. */
public class Spectre extends SummonedUndead {
    private @Nullable UUID intruder;

    public Spectre(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.FOLLOW_RANGE, 40.0).add(Attributes.MOVEMENT_SPEED, 0.4).add(Attributes.ATTACK_DAMAGE, 4.0)
                .add(Attributes.ARMOR, 2.0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0, true));
        goalSelector.addGoal(4, new WaterAvoidingRandomStrollGoal(this, 1.0));
        goalSelector.addGoal(5, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    public void guardAgainst(LivingEntity target) {
        intruder = target.getUUID();
        setTarget(target);
        setTimeToLive(600);
        setPersistenceRequired();
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return (intruder == null || intruder.equals(target.getUUID())) && super.canAttack(target);
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        if (intruder != null && (getTarget() == null || !intruder.equals(getTarget().getUUID()))) {
            setTarget(level.getEntity(intruder) instanceof LivingEntity living && canAttack(living) ? living : null);
        }
        super.customServerAiStep(level);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if (intruder != null) output.store("FetishIntruder", UUIDUtil.CODEC, intruder);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        intruder = input.read("FetishIntruder", UUIDUtil.CODEC).orElse(null);
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        float damage = target instanceof LivingEntity living ? Math.max(living.getMaxHealth() * 0.15F, 1.0F) : 4.0F;
        return touchOfDeath(target, this, damage);
    }
}
