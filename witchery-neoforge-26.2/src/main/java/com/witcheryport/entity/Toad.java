package com.witcheryport.entity;

import org.jspecify.annotations.Nullable;

import com.witcheryport.familiar.Familiar;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.BreedGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.FollowOwnerGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.SitWhenOrderedToGoal;
import net.minecraft.world.entity.ai.goal.TemptGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;

/**
 * A toad. Rotten flesh tames it (one try in three), a tamed toad can be told to sit, fed to heal, dyed, and bred with
 * another tamed toad. A summoned toad with a time to live vanishes when that runs out, and a poisonous one leaves a
 * cloud that poisons what stands close. A tamed toad can be bound as a familiar (it then helps its master brew).
 */
public class Toad extends TamableAnimal implements Familiar.Coloured {
    private static final EntityDataAccessor<Integer> DATA_COLOR = SynchedEntityData.defineId(Toad.class, EntityDataSerializers.INT);

    private static final SoundEvent CROAK = SoundEvent.createVariableRangeEvent(
            net.minecraft.resources.Identifier.fromNamespaceAndPath(com.witcheryport.Witchery.MODID, "mob.toad.toad_croak"));
    private static final SoundEvent HURT = SoundEvent.createVariableRangeEvent(
            net.minecraft.resources.Identifier.fromNamespaceAndPath(com.witcheryport.Witchery.MODID, "mob.toad.toad_hurt"));

    private int timeToLive = -1;
    private boolean poisonous;

    public Toad(EntityType<? extends Toad> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes().add(Attributes.MAX_HEALTH, 10.0).add(Attributes.MOVEMENT_SPEED, 0.2);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder entityData) {
        super.defineSynchedData(entityData);
        entityData.define(DATA_COLOR, 0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new FloatGoal(this));
        goalSelector.addGoal(2, new SitWhenOrderedToGoal(this));
        goalSelector.addGoal(3, new FollowOwnerGoal(this, 1.0, 10.0F, 2.0F));
        goalSelector.addGoal(4, new TemptGoal(this, 1.25, stack -> stack.is(Items.ROTTEN_FLESH), false));
        goalSelector.addGoal(6, new BreedGoal(this, 1.0));
        goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 1.0));
        goalSelector.addGoal(9, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(9, new RandomLookAroundGoal(this));
    }

    @Override
    public @Nullable SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason spawnReason, @Nullable SpawnGroupData groupData) {
        setFamiliarColor(random.nextInt(16));
        return super.finalizeSpawn(level, difficulty, spawnReason, groupData);
    }

    /** A toad that dies on its own after {@code ticks} ticks. */
    public void setTimeToLive(int ticks, boolean poisonous) {
        this.timeToLive = ticks;
        this.poisonous = poisonous;
    }

    public boolean isTemporary() {
        return timeToLive != -1;
    }

    @Override
    public int familiarColor() {
        return entityData.get(DATA_COLOR) & 15;
    }

    @Override
    public void setFamiliarColor(int color) {
        entityData.set(DATA_COLOR, color & 15);
    }

    @Override
    public boolean isFood(ItemStack stack) {
        return stack.is(Items.ROTTEN_FLESH);
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (isTemporary()) {
            return InteractionResult.SUCCESS;
        }
        if (isTame()) {
            if (!isOwnedBy(player)) {
                return super.mobInteract(player, hand);
            }
            if (Familiar.isFamiliar(this) && player.isShiftKeyDown() && isOrderedToSit()) {
                if (player instanceof ServerPlayer serverPlayer) {
                    Familiar.dismiss(serverPlayer, this);
                }
                return InteractionResult.SUCCESS;
            }
            if (stack.is(Items.ROTTEN_FLESH) && getHealth() < getMaxHealth()) {
                if (!level().isClientSide()) {
                    heal(10.0F);
                    usePlayerItem(player, hand, stack);
                }
                return InteractionResult.SUCCESS;
            }
            DyeColor dye = DyeColor.getColor(stack);
            if (dye != null) {
                if (dye.getId() != familiarColor()) {
                    if (!level().isClientSide()) {
                        setFamiliarColor(dye.getId());
                        usePlayerItem(player, hand, stack);
                    }
                    return InteractionResult.SUCCESS;
                }
            } else if (!stack.is(Items.ROTTEN_FLESH)) {
                if (!level().isClientSide()) {
                    setOrderedToSit(!isOrderedToSit());
                    setInSittingPose(isOrderedToSit());
                    navigation.stop();
                    setTarget(null);
                }
                return InteractionResult.SUCCESS;
            }
            return super.mobInteract(player, hand);
        }
        if (stack.is(Items.ROTTEN_FLESH)) {
            if (!level().isClientSide()) {
                usePlayerItem(player, hand, stack);
                if (random.nextInt(3) == 0) {
                    tame(player);
                    navigation.stop();
                    setTarget(null);
                    setOrderedToSit(true);
                    setInSittingPose(true);
                    level().broadcastEntityEvent(this, (byte) 7);
                } else {
                    level().broadcastEntityEvent(this, (byte) 6);
                }
            }
            return InteractionResult.SUCCESS;
        }
        return super.mobInteract(player, hand);
    }

    @Override
    public boolean canMate(Animal partner) {
        return super.canMate(partner) && isTame() && !isInSittingPose() && partner instanceof Toad other && other.isTame() && !other.isInSittingPose();
    }

    @Override
    public @Nullable AgeableMob getBreedOffspring(ServerLevel level, AgeableMob partner) {
        Toad child = com.witcheryport.registry.WitcheryEntities.TOAD.get().create(level, EntitySpawnReason.BREEDING);
        if (child != null && isTame()) {
            child.setTame(true, false);
            child.setOwnerReference(getOwnerReference());
            child.setFamiliarColor(familiarColor());
        }
        return child;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        if (isInvulnerableTo(level, source)) {
            return false;
        }
        if (!Familiar.isFamiliar(this)) {
            setOrderedToSit(false);
            setInSittingPose(false);
        }
        if (source.getEntity() != null && !(source.getEntity() instanceof Player) && !(source.getDirectEntity() instanceof AbstractArrow)) {
            damage = (damage + 1.0F) / 2.0F;
        }
        return super.hurtServer(level, source, damage);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (!level().isClientSide() && !isInSittingPose() && onGround() && getDeltaMovement().horizontalDistanceSqr() > 1.0E-4 && !isInWater()) {
            getJumpControl().jump();
        }
        if (level() instanceof ServerLevel serverLevel && timeToLive != -1 && --timeToLive == 0) {
            discard();
            if (poisonous) {
                AABB area = getBoundingBox().inflate(3.0, 2.0, 3.0);
                for (LivingEntity victim : serverLevel.getEntitiesOfClass(LivingEntity.class, area)) {
                    if (distanceToSqr(victim) < 9.0) {
                        victim.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 0));
                    }
                }
                serverLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.ITEM_SLIME, getX(), getY() + 0.4, getZ(), 12, 0.4, 0.3, 0.4, 0.05);
            }
            serverLevel.sendParticles(net.minecraft.core.particles.ParticleTypes.WITCH, getX(), getY() + 0.4, getZ(), 8, 0.3, 0.3, 0.3, 0.02);
        }
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean killedByPlayer) {
        super.dropCustomDeathLoot(level, source, killedByPlayer);
        if (!isTemporary() && random.nextBoolean()) {
            spawnAtLocation(level, new ItemStack(Items.SLIME_BALL));
        }
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return CROAK;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return HURT;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(SoundEvents.SLIME_SQUISH_SMALL, 0.15F, 1.0F);
    }

    @Override
    public boolean causeFallDamage(double fallDistance, float damageModifier, DamageSource source) {
        return false;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("SuicideIn", timeToLive);
        output.putBoolean("Poisonous", poisonous);
        output.putInt("SkinColor", familiarColor());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        timeToLive = input.getIntOr("SuicideIn", -1);
        poisonous = input.getBooleanOr("Poisonous", false);
        setFamiliarColor(input.getIntOr("SkinColor", 0));
    }
}
