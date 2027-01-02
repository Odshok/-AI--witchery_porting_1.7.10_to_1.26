package com.witcheryport.entity;

import com.witcheryport.registry.WitcherySounds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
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
import net.minecraft.world.phys.AABB;

/**
 * A banshee: slow and harmless in melee, but while a player stands within 6 blocks it screams, and every scream takes
 * a tenth of the health of everyone near. Players wearing earmuffs neither hear it nor get hurt (legacy).
 */
public class Banshee extends SummonedUndead {
    private static final SoundEvent SCREAM = WitcherySounds.event("mob.banshee.banshee_scream");
    private boolean screaming;

    public Banshee(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.FOLLOW_RANGE, 40.0).add(Attributes.MOVEMENT_SPEED, 0.2).add(Attributes.ATTACK_DAMAGE, 0.0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 0.3, false));
        goalSelector.addGoal(3, new WaterAvoidingRandomStrollGoal(this, 1.0));
        goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(5, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    public boolean isScreaming() {
        return screaming;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return WitcherySounds.SPECTRE_HIT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return WitcherySounds.SPECTRE_HIT;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (!(level() instanceof ServerLevel level)) {
            return;
        }
        boolean startedScreaming = false;
        if (tickCount % 100 == 0 || screaming && tickCount % 20 == 0) {
            boolean found = false;
            AABB bounds = getBoundingBox().inflate(6.0);
            for (LivingEntity victim : level.getEntitiesOfClass(LivingEntity.class, bounds)) {
                if (victim == this || victim instanceof SummonedUndead || distanceToSqr(victim) > 36.0) {
                    continue;
                }
                if (victim == getTarget() || victim instanceof Player) {
                    found = true;
                    if (!screaming) {
                        screaming = true;
                        startedScreaming = true;
                    }
                    if (!(victim instanceof Player) || !com.witcheryport.item.Earmuffs.isWorn(victim)) {
                        touchOfDeath(victim, this, Math.max(0.1F * victim.getMaxHealth(), 1.0F));
                    }
                }
            }
            if (!found && screaming) {
                screaming = false;
            }
        }
        if ((startedScreaming || tickCount % 60 == 0) && screaming) {
            playSound(SCREAM, 1.0F, random.nextFloat() * 0.3F + 0.7F);
        }
    }
}
