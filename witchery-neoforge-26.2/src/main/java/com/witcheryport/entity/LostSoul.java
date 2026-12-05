package com.witcheryport.entity;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomFlyingGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * A lost soul: a spirit gone hostile, in one of three kinds. The red one can only be hurt by fire and explosions, the
 * green one by plain blows (not by fire, arrows, explosions, magic, falls or drowning), the blue one by magic alone;
 * no hit takes more than 15. A quarter of its blows burn (red), hit as a mob (green) or are magic (blue). It hunts players.
 * One with a lifetime just fades away.
 */
public class LostSoul extends Spirit {
    private static final EntityDataAccessor<Integer> DATA_TYPE = SynchedEntityData.defineId(LostSoul.class, EntityDataSerializers.INT);

    public LostSoul(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        applyType(random.nextInt(3));
        this.xpReward = 5;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Spirit.createAttributes().add(Attributes.MAX_HEALTH, 20.0).add(Attributes.ATTACK_DAMAGE, 2.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder entityData) {
        super.defineSynchedData(entityData);
        entityData.define(DATA_TYPE, 0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0, true));
        goalSelector.addGoal(8, new WaterAvoidingRandomFlyingGoal(this, 0.8));
        goalSelector.addGoal(9, new LookAtPlayerGoal(this, Player.class, 10.0F));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    public int getSoulType() {
        return entityData.get(DATA_TYPE);
    }

    public void setSoulType(int type) {
        applyType(Math.floorMod(type, 3));
    }

    private void applyType(int type) {
        entityData.set(DATA_TYPE, type);
        setFeatherColor(switch (type) {
            case 0 -> 0xFF0000;
            case 1 -> 0x00FF00;
            default -> 0x0000FF;
        });
    }

    private static boolean isMagic(DamageSource source) {
        return source.is(DamageTypes.MAGIC) || source.is(DamageTypes.INDIRECT_MAGIC);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return super.hurtServer(level, source, amount);
        }
        boolean vulnerable = switch (getSoulType()) {
            case 0 -> source.is(DamageTypeTags.IS_FIRE) || source.is(DamageTypeTags.IS_EXPLOSION);
            case 1 -> !source.is(DamageTypeTags.IS_PROJECTILE) && !isMagic(source) && !source.is(DamageTypeTags.IS_FIRE) && !source.is(DamageTypeTags.IS_EXPLOSION)
                    && !source.is(DamageTypeTags.IS_DROWNING) && !source.is(DamageTypeTags.IS_FALL) && !source.is(DamageTypes.WITHER);
            default -> isMagic(source);
        };
        return vulnerable && super.hurtServer(level, source, Math.min(amount, 15.0F));
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        float damage = (float) getAttributeValue(Attributes.ATTACK_DAMAGE);
        DamageSource source = null;
        if (random.nextInt(4) == 0) {
            source = switch (getSoulType()) {
                case 0 -> level.damageSources().inFire();
                case 2 -> level.damageSources().magic();
                default -> null;
            };
        }
        if (source == null) {
            source = level.damageSources().mobAttack(this);
        }
        return target.hurtServer(level, source, damage);
    }

    @Override
    public void expire(ServerLevel level) {
        discard();
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("SoulType", getSoulType());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setSoulType(input.getIntOr("SoulType", 0));
    }
}
