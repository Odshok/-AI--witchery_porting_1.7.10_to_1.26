package com.witcheryport.entity;

import org.jspecify.annotations.Nullable;

import com.witcheryport.Witchery;
import com.witcheryport.item.TaglockKitItem;
import com.witcheryport.item.Taglocks;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.item.CreatureWaystoneItem;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.FollowOwnerGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.SitWhenOrderedToGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomFlyingGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.OwnerHurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.OwnerHurtTargetGoal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * A winged monkey: a flying monkey. Raw pork or beef tames it (one try in three); a tamed monkey follows its
 * master, sits when told to, fights what hurts them, can be dyed and healed with the same food. One called for a time
 * (a temporary one) leaves when that time is up. Its owner can send it on transport routes.
 */
public class WingedMonkey extends TamableAnimal {
    private static final EntityDataAccessor<Integer> DATA_COLOR = SynchedEntityData.defineId(WingedMonkey.class, EntityDataSerializers.INT);

    private static final SoundEvent HOOT = SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(Witchery.MODID, "mob.monkey.say"));
    private static final SoundEvent HURT = SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(Witchery.MODID, "mob.monkey.hit"));
    private static final SoundEvent DEATH = com.witcheryport.registry.WitcherySounds.event("mob.monkey.death");

    public float flap;
    public float oFlap;
    public float flapSpeed;
    public float oFlapSpeed;
    private float flapping = 1.0F;
    private int timeToLive = -1;
    private final MonkeyTransport transport = new MonkeyTransport(this);

    public WingedMonkey(EntityType<? extends WingedMonkey> type, Level level) {
        super(type, level);
        goalSelector.addGoal(1, transport);
        moveControl = new FlyingMoveControl<>(this, 10, false);
        setPathfindingMalus(PathType.FIRE_IN_NEIGHBOR, -1.0F);
        setPathfindingMalus(PathType.FIRE, -1.0F);
        setPathfindingMalus(PathType.COCOA, -1.0F);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes().add(Attributes.MAX_HEALTH, 20.0).add(Attributes.FLYING_SPEED, 0.4F).add(Attributes.MOVEMENT_SPEED, 0.3F)
                .add(Attributes.ATTACK_DAMAGE, 2.0).add(Attributes.ARMOR, 5.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder entityData) {
        super.defineSynchedData(entityData);
        entityData.define(DATA_COLOR, 0);
    }

    @Override
    public @Nullable SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason spawnReason, @Nullable SpawnGroupData groupData) {
        setFeatherColor(random.nextInt(100) == 0 ? 0 : random.nextInt(15) + 1);
        return super.finalizeSpawn(level, difficulty, spawnReason, groupData);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new SitWhenOrderedToGoal(this));
        goalSelector.addGoal(3, new MeleeAttackGoal(this, 1.0, true));
        goalSelector.addGoal(4, new FollowOwnerGoal(this, 1.0, 5.0F, 1.0F));
        goalSelector.addGoal(8, new WaterAvoidingRandomFlyingGoal(this, 1.0));
        goalSelector.addGoal(9, new LookAtPlayerGoal(this, Player.class, 10.0F));
        targetSelector.addGoal(1, new OwnerHurtByTargetGoal(this));
        targetSelector.addGoal(2, new OwnerHurtTargetGoal(this));
        targetSelector.addGoal(3, new HurtByTargetGoal(this));
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        FlyingPathNavigation navigation = new FlyingPathNavigation(this, level);
        navigation.setCanOpenDoors(false);
        navigation.setCanFloat(true);
        return navigation;
    }

    @Override
    protected boolean canFlyToOwner() {
        return true;
    }

    public int getFeatherColor() {
        return entityData.get(DATA_COLOR) & 15;
    }

    public void setFeatherColor(int color) {
        entityData.set(DATA_COLOR, color & 15);
    }

    public void setTimeToLive(int ticks) {
        timeToLive = ticks;
    }

    public boolean isTemp() {
        return timeToLive != -1;
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (timeToLive != -1 && (--timeToLive == 0 || getTarget() == null || !getTarget().isAlive())) {
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.POOF, getX(), getY() + 0.5, getZ(), 10, 0.3, 0.3, 0.3, 0.02);
            discard();
        }
    }

    public boolean isFlying() {
        return !onGround();
    }

    @Override
    public boolean isFood(ItemStack stack) {
        return stack.is(Items.PORKCHOP) || stack.is(Items.BEEF);
    }

    @Override
    public InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (isTemp()) return InteractionResult.PASS;
        ItemStack stack = player.getItemInHand(hand);
        boolean waystone = CreatureWaystoneItem.isBoundWaystone(stack);
        boolean taglock = stack.getItem() instanceof TaglockKitItem && Taglocks.has(stack, 1);
        if (waystone || taglock) {
            if (!isTame() || !isOwnedBy(player) || transport.active()) return InteractionResult.FAIL;
            if (level() instanceof ServerLevel level) {
                boolean started = waystone ? transport.sendRider(level, player, stack) : transport.fetch(level, stack);
                if (!started) return InteractionResult.FAIL;
                if (taglock) stack.consume(1, player);
            }
            return InteractionResult.SUCCESS;
        }
        if (isTame()) {
            if (!isOwnedBy(player)) {
                return super.mobInteract(player, hand);
            }
            if (isFood(stack) && getHealth() < getMaxHealth()) {
                if (!level().isClientSide()) {
                    heal(10.0F);
                    usePlayerItem(player, hand, stack);
                }
                return InteractionResult.SUCCESS;
            }
            DyeColor dye = DyeColor.getColor(stack);
            if (dye != null) {
                if (!level().isClientSide()) {
                    setFeatherColor(dye.getId());
                    usePlayerItem(player, hand, stack);
                }
                return InteractionResult.SUCCESS;
            }
            if (!isFood(stack)) {
                if (transport.active()) return InteractionResult.FAIL;
                if (!level().isClientSide() && distanceToSqr(player) < 9.0) {
                    setOrderedToSit(!isOrderedToSit());
                    setInSittingPose(isOrderedToSit());
                    navigation.stop();
                    setTarget(null);
                }
                return InteractionResult.SUCCESS;
            }
            return super.mobInteract(player, hand);
        }
        if (isFood(stack) && player.distanceToSqr(this) < 9.0) {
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
        return false;
    }

    @Override
    public @Nullable AgeableMob getBreedOffspring(ServerLevel level, AgeableMob partner) {
        return null;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        if (isInvulnerableTo(level, source)) {
            return false;
        }
        if (!transport.active()) {
            setOrderedToSit(false);
            setInSittingPose(false);
        }
        boolean hurt = super.hurtServer(level, source, damage);
        if (hurt && transport.active()) transport.finish();
        return hurt;
    }

    @Override
    protected boolean canAddPassenger(Entity passenger) {
        return !isVehicle() && transport.expects(passenger);
    }

    @Override
    public @Nullable LivingEntity getControllingPassenger() {
        return null;
    }

    @Override
    public boolean shouldRiderSit() {
        return false;
    }

    @Override
    protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dimensions, float scale) {
        return new Vec3(0, -0.6 * passenger.getDimensions(Pose.STANDING).height(), 0);
    }

    @Override
    public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        return transport.dismountPosition(passenger);
    }

    @Override
    public void move(MoverType type, Vec3 movement) {
        if (level() instanceof ServerLevel level && getFirstPassenger() instanceof LivingEntity passenger) {
            Vec3 clearMotion = transport.limitMotion(level, passenger, movement);
            super.move(type, clearMotion);
            boolean blockedX = clearMotion.x != movement.x;
            boolean blockedZ = clearMotion.z != movement.z;
            horizontalCollision |= blockedX || blockedZ;
            if (!clearMotion.equals(movement)) {
                Vec3 velocity = getDeltaMovement();
                setDeltaMovement(blockedX ? 0 : velocity.x, clearMotion.y != movement.y ? 0 : velocity.y, blockedZ ? 0 : velocity.z);
            }
        } else {
            super.move(type, movement);
        }
    }

    @Override
    public void aiStep() {
        super.aiStep();
        oFlap = flap;
        oFlapSpeed = flapSpeed;
        flapSpeed = Mth.clamp(flapSpeed + (!onGround() && !isPassenger() ? 4 : -1) * 0.3F, 0.0F, 1.0F);
        if (!onGround() && flapping < 1.0F) {
            flapping = 1.0F;
        }
        flapping *= 0.9F;
        Vec3 movement = getDeltaMovement();
        if (!onGround() && movement.y < 0.0) {
            setDeltaMovement(movement.multiply(1.0, 0.6, 1.0));
        }
        flap += flapping * 2.0F;
    }

    @Override
    protected void checkFallDamage(double ya, boolean onGround, BlockState onState, BlockPos pos) {
    }

    @Override
    public boolean isPushable() {
        return true;
    }

    @Override
    protected void doPush(Entity entity) {
        if (!(entity instanceof Player)) {
            super.doPush(entity);
        }
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean killedByPlayer) {
        super.dropCustomDeathLoot(level, source, killedByPlayer);
        for (int i = isTemp() ? 0 : random.nextInt(3); i > 0; i--) {
            spawnAtLocation(level, new ItemStack(Items.FEATHER));
        }
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return HOOT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return DEATH;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(SoundEvents.PARROT_STEP, 0.15F, 1.0F);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("FeatherColor", getFeatherColor());
        output.putInt("SuicideIn", timeToLive);
        transport.save(output);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setFeatherColor(input.getIntOr("FeatherColor", 0));
        timeToLive = input.getIntOr("SuicideIn", -1);
        transport.load(input);
    }
}
