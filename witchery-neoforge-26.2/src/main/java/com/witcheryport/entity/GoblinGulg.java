package com.witcheryport.entity;

import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

/**
 * Gulg, the brawler goblin god: heavy armour, hits for 6 and up to 25 and hurls the target upwards, hardest when Mog
 * stands next to Gulg. Drops Gulg's girdle half of the time. See {@link GoblinBoss} for the shared rules.
 */
public class GoblinGulg extends GoblinBoss {
    private static final SoundEvent IDLE = SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(Witchery.MODID, "mob.goblin.gulg_idle"));

    public GoblinGulg(EntityType<? extends Monster> type, Level level) {
        super(type, level, 200);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createBossAttributes(8.0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(2, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0, true));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 1.0));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 6.0F));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    protected Class<? extends GoblinBoss> partnerClass() {
        return GoblinMog.class;
    }

    @Override
    protected double healPerSecond() {
        return 2.0;
    }

    @Override
    protected Item trophy() {
        return WitcheryItems.ALL.get("gurdleofgulg").get();
    }

    /** Hits harder and throws higher the closer Mog is. */
    @Override
    protected float attackDamage() {
        double distance = partnerDistanceSqr();
        int force = distance <= 9.0 ? 20 : distance <= 36.0 ? 15 : distance <= 81.0 ? 10 : distance <= 256.0 ? 6 : 4;
        return 6.0F + random.nextInt(force);
    }

    @Override
    protected double attackLift() {
        double distance = partnerDistanceSqr();
        return 0.5 + (distance <= 9.0 ? 1.0 : distance <= 36.0 ? 0.8 : distance <= 81.0 ? 0.5 : distance <= 256.0 ? 0.2 : 0.0);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return IDLE;
    }
}
