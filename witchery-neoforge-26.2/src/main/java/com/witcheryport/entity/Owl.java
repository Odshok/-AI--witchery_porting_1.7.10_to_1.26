package com.witcheryport.entity;

import org.jspecify.annotations.Nullable;

import com.witcheryport.Witchery;
import com.witcheryport.familiar.Familiar;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.registry.WitcheryComponents;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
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
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * An owl: a small flying bird of the forests. Raw pork or beef tames it (one try in three); a tamed owl follows its
 * master, sits when told to, fights what hurts them, can be dyed and healed with the same food, and can be bound as a
 * familiar (it then helps with brooms). It can deliver one item to a bound waystone and return.
 */
public class Owl extends TamableAnimal implements Familiar.Coloured {
    private static final EntityDataAccessor<Integer> DATA_COLOR = SynchedEntityData.defineId(Owl.class, EntityDataSerializers.INT);

    private static final SoundEvent HOOT = SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(Witchery.MODID, "mob.owl.owl_hoot"));
    private static final SoundEvent HURT = SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(Witchery.MODID, "mob.owl.owl_hurt"));

    public float flap;
    public float oFlap;
    public float flapSpeed;
    public float oFlapSpeed;
    private float flapping = 1.0F;
    private final OwlDelivery delivery = new OwlDelivery(this);

    public Owl(EntityType<? extends Owl> type, Level level) {
        super(type, level);
        moveControl = new FlyingMoveControl<>(this, 10, false);
        if (level instanceof ServerLevel) goalSelector.addGoal(0, delivery);
        setPathfindingMalus(PathType.FIRE_IN_NEIGHBOR, -1.0F);
        setPathfindingMalus(PathType.FIRE, -1.0F);
        setPathfindingMalus(PathType.COCOA, -1.0F);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Animal.createAnimalAttributes().add(Attributes.MAX_HEALTH, 10.0).add(Attributes.FLYING_SPEED, 0.4F).add(Attributes.MOVEMENT_SPEED, 0.2F)
                .add(Attributes.ATTACK_DAMAGE, 2.0).add(Attributes.ARMOR, 1.0);
    }

    public static boolean checkOwlSpawnRules(EntityType<Owl> type, LevelAccessor level, EntitySpawnReason reason, BlockPos pos, RandomSource random) {
        BlockState below = level.getBlockState(pos.below());
        return pos.getY() >= 63 && random.nextInt(3) != 0 && (below.is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK) || below.is(BlockTags.LEAVES))
                && level.getRawBrightness(pos, 0) > 8;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder entityData) {
        super.defineSynchedData(entityData);
        entityData.define(DATA_COLOR, 0);
    }

    @Override
    public @Nullable SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason spawnReason, @Nullable SpawnGroupData groupData) {
        setFamiliarColor(random.nextInt(100) == 0 ? 0 : random.nextInt(15) + 1);
        return super.finalizeSpawn(level, difficulty, spawnReason, groupData);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new SitWhenOrderedToGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0, true));
        goalSelector.addGoal(3, new FollowOwnerGoal(this, 1.0, 5.0F, 1.0F));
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

    @Override
    public int familiarColor() {
        return entityData.get(DATA_COLOR) & 15;
    }

    @Override
    public void setFamiliarColor(int color) {
        entityData.set(DATA_COLOR, color & 15);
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
        ItemStack stack = player.getItemInHand(hand);
        if (timeToLive >= 0) return InteractionResult.PASS;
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
                    setFamiliarColor(dye.getId());
                    usePlayerItem(player, hand, stack);
                }
                return InteractionResult.SUCCESS;
            }
            if (!isFood(stack)) {
                if (stack.is(Items.NAME_TAG) || stack.is(WitcheryItems.ALL.get("polynesiacharm").get())
                        || stack.is(WitcheryItems.ALL.get("devilstonguecharm").get())) return super.mobInteract(player, hand);
                if (level() instanceof ServerLevel level) {
                    if (hasDeliveryRoute()) return InteractionResult.SUCCESS;
                    if (com.witcheryport.item.CreatureWaystoneItem.isBoundWaystone(stack)) {
                        if (!getMainHandItem().isEmpty()
                                && (stack.has(WitcheryComponents.BOUND_LOCATION) || stack.has(WitcheryComponents.BOUND_ENTITY))) {
                            delivery.send(stack);
                            level.sendParticles(ParticleTypes.WITCH, getX(), getY() + 0.4, getZ(), 12, 0.25, 0.25, 0.25, 0);
                            level.playSound(null, blockPosition(), SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.NEUTRAL, 1, 1);
                        }
                    } else if (!getMainHandItem().isEmpty()) {
                        dropCargo(level);
                    } else if (!stack.isEmpty()) {
                        setItemSlotAndDropWhenKilled(EquipmentSlot.MAINHAND, stack.copyWithCount(1));
                        stack.consume(1, player);
                    } else if (distanceToSqr(player) < 9.0) {
                        setOrderedToSit(!isOrderedToSit());
                        setInSittingPose(isOrderedToSit());
                        navigation.stop();
                        setTarget(null);
                    }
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

    public boolean hasDeliveryRoute() {
        return delivery.active();
    }

    /** Returns the held stack before an owner retrieves it or the familiar is dismissed. */
    public boolean dropCargo(ServerLevel level) {
        ItemStack cargo = getMainHandItem();
        if (cargo.isEmpty()) return true;
        ItemEntity drop = new ItemEntity(level, getX(), getY(), getZ(), cargo.copy(), 0, 0, 0);
        drop.setDefaultPickUpDelay();
        if (!level.addFreshEntity(drop)) return false;
        setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        return true;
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
        if (!Familiar.isFamiliar(this)) {
            setOrderedToSit(false);
            setInSittingPose(false);
        }
        return super.hurtServer(level, source, damage);
    }

    /** The temporary attackers shared by Hitchcock and Bodega. */
    public static void summonAttackers(ServerLevel level, LivingEntity victim, int count) {
        var random = level.getRandom();
        for (int i = 0; i < count; i++) {
            Owl owl = WitcheryEntities.OWL.get().create(level, EntitySpawnReason.MOB_SUMMONED);
            if (owl == null) continue;
            owl.snapTo(victim.getX() - 2 + random.nextInt(5), victim.getY() + victim.getBbHeight() + 1 + random.nextInt(2),
                    victim.getZ() - 2 + random.nextInt(5), 0, 0);
            owl.setTarget(victim);
            owl.setTimeToLive(400);
            if (level.addFreshEntity(owl)) {
                level.sendParticles(ParticleTypes.PORTAL, owl.getX(), owl.getY() + 0.5, owl.getZ(), 16, 0.5, 0.5, 0.5, 0.2);
            }
        }
        level.playSound(null, victim.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 1, 1);
    }

    /** A negative lifetime marks a permanent owl. */
    private int timeToLive = -1;

    public void setTimeToLive(int ticks) {
        timeToLive = ticks;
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
        if (!level().isClientSide() && timeToLive != -1 && --timeToLive == 0) {
            discard();
        }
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
        for (int i = random.nextInt(3); i > 0; i--) {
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
        return HURT;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
        playSound(SoundEvents.PARROT_STEP, 0.15F, 1.0F);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        delivery.save(output);
        output.putInt("SuicideIn", timeToLive);
        output.putInt("FeatherColor", familiarColor());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        delivery.load(input);
        timeToLive = input.getIntOr("SuicideIn", -1);
        setFamiliarColor(input.getIntOr("FeatherColor", 0));
    }
}
