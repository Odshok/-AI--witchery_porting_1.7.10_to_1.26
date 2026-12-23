package com.witcheryport.entity;

import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.registry.WitcheryDimensions;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.Blocks;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomFlyingGoal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * A spirit: a tiny glowing flier of the spirit world, coloured by its feather colour. One sent on an errand lives ten
 * seconds and then dissolves into a subdued spirit item (a village spirit for a village errand). TODO: finding the
 * village or fortress it is sent to (the structure waypoint), carrying, temptation by focused will.
 */
public class Spirit extends PathfinderMob {
    private static final EntityDataAccessor<Integer> DATA_COLOR = SynchedEntityData.defineId(Spirit.class, EntityDataSerializers.INT);

    protected int timeToLive = -1;
    protected int spiritType;

    public Spirit(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        moveControl = new FlyingMoveControl(this, 10, true);
        setNoGravity(true);
        this.xpReward = 0;
    }

    public static boolean checkSpiritSpawnRules(EntityType<Spirit> type, ServerLevelAccessor level, EntitySpawnReason reason,
            BlockPos pos, RandomSource random) {
        if (level.getLevel().dimension() != WitcheryDimensions.SPIRIT_WORLD || pos.getY() < 60
                || !level.getFluidState(pos).isEmpty() || level.getMaxLocalRawBrightness(pos) <= 8) return false;
        var below = level.getBlockState(pos.below());
        return (below.is(Blocks.GRASS_BLOCK) || below.is(Blocks.SAND) || below.is(Blocks.RED_SAND)) && random.nextInt(10) == 0;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 4.0).add(Attributes.MOVEMENT_SPEED, 0.4).add(Attributes.FLYING_SPEED, 0.4)
                .add(Attributes.ATTACK_DAMAGE, 4.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder entityData) {
        super.defineSynchedData(entityData);
        entityData.define(DATA_COLOR, 0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(8, new WaterAvoidingRandomFlyingGoal(this, 0.8));
        goalSelector.addGoal(9, new LookAtPlayerGoal(this, Player.class, 10.0F));
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        FlyingPathNavigation navigation = new FlyingPathNavigation(this, level);
        navigation.setCanOpenDoors(false);
        navigation.setCanFloat(true);
        return navigation;
    }

    public int getFeatherColor() {
        return entityData.get(DATA_COLOR);
    }

    public void setFeatherColor(int color) {
        entityData.set(DATA_COLOR, color);
    }

    public void setTimeToLive(int ticks) {
        timeToLive = ticks;
    }

    /** Sends the spirit on an errand: ten seconds to live, then it leaves its token behind. */
    public void beginErrand(String target, int type) {
        timeToLive = 200;
        spiritType = type;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide() && random.nextInt(2) == 0) {
            level().addParticle(ParticleTypes.END_ROD, getRandomX(0.5), getY() + 0.1 + random.nextDouble() * 0.2, getRandomZ(0.5), 0.0, -0.01, 0.0);
        }
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (timeToLive != -1 && --timeToLive == 0) {
            expire(level);
        }
    }

    /** The errand is over: the spirit dissolves, and a plain spirit leaves its token. */
    public void expire(ServerLevel level) {
        level.sendParticles(ParticleTypes.POOF, getX(), getY() + 0.2, getZ(), 8, 0.1, 0.1, 0.1, 0.02);
        dropToken(level);
        discard();
    }

    protected void dropToken(ServerLevel level) {
        if (spiritType != 2) {
            String id = spiritType == 1 ? "ingredient_subduedspiritvillage" : "ingredient_subduedspirit";
            spawnAtLocation(level, new ItemStack(WitcheryItems.ALL.get(id).get()));
        }
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean killedByPlayer) {
        super.dropCustomDeathLoot(level, source, killedByPlayer);
        dropToken(level);
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return true;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return null;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return null;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return null;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("SuicideIn", timeToLive);
        output.putInt("SpiritType", spiritType);
        output.putInt("FeatherColor", getFeatherColor());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        timeToLive = input.getIntOr("SuicideIn", -1);
        spiritType = input.getIntOr("SpiritType", 0);
        setFeatherColor(input.getIntOr("FeatherColor", 0));
    }
}
