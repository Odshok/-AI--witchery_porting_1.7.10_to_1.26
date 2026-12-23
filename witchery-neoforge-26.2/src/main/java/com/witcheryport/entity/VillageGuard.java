package com.witcheryport.entity;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsRestrictionGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * A village guard: a robed watchman with a bow (or fists) who defends the villagers, hunting hostile mobs (not creepers) and
 * witch hunters, and guards the place it was made. Guard type 1 is the big fire guard: 2.34 blocks tall, fire immune, shoots
 * flaming arrows. 40 health, heals a point every few seconds while at peace, and never hurts or is hurt by hunters and other
 * guards. The village defender responds to shared village aggression and reputation. TODO: blood for vampires, door restrictions.
 */
public class VillageGuard extends PathfinderMob implements RangedAttackMob {
    private static final EntityDataAccessor<Integer> DATA_TYPE = SynchedEntityData.defineId(VillageGuard.class, EntityDataSerializers.INT);

    private final RangedAttackGoal rangedGoal = new RangedAttackGoal(this, 1.0, 20, 60, 15.0F);
    private final MeleeAttackGoal meleeGoal = new MeleeAttackGoal(this, 1.2, false);
    private int healTimer;
    private final GoblinVillage.Tracker villageTracker = new GoblinVillage.Tracker();

    public VillageGuard(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.xpReward = 5;
        getNavigation().setCanOpenDoors(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 40.0).add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.ATTACK_DAMAGE, 4.0)
                .add(Attributes.FOLLOW_RANGE, 40.0);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder entityData) {
        super.defineSynchedData(entityData);
        entityData.define(DATA_TYPE, 0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new FloatGoal(this));
        goalSelector.addGoal(7, new MoveTowardsRestrictionGoal(this, 1.0));
        goalSelector.addGoal(9, new OpenDoorGoal(this, true));
        goalSelector.addGoal(10, new WaterAvoidingRandomStrollGoal(this, 0.7));
        goalSelector.addGoal(11, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(12, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this,LivingEntity.class,10,false,true,(target,level) -> threatensVillage(target)) {
            @Override public boolean canContinueToUse() { return getTarget()!=null && threatensVillage(getTarget()) && super.canContinueToUse(); }
        });
        targetSelector.addGoal(2, new HurtByTargetGoal(this, VillageGuard.class, WitchHunter.class));
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, LivingEntity.class, 0, false, true, (target, level) -> isThreat(target)));
    }

    private boolean threatensVillage(LivingEntity target) {
        if (!(level() instanceof ServerLevel level) || target instanceof VillageGuard || target instanceof WitchHunter) return false;
        var village=villageTracker.get(this);
        if(village==null) return false;
        var data=GoblinVillageData.get(level);
        return data.isAggressor(village.center(),target.getUUID(),level.getGameTime())
                || (target instanceof Player && data.reputation(village.center(),target.getUUID())<=-15);
    }

    @Override public void die(DamageSource source) {
        var village=villageTracker.get(this);
        if(village!=null && level() instanceof ServerLevel level && source.getEntity() instanceof Player player) {
            GoblinVillageData.get(level).adjust(village.center(),player.getUUID(),-5);
        }
        super.die(source);
    }

    private static boolean isThreat(LivingEntity entity) {
        return entity instanceof Enemy && !(entity instanceof Creeper) || entity instanceof WitchHunter || entity instanceof Goblin;
    }

    public int getGuardType() {
        return entityData.get(DATA_TYPE);
    }

    public void setGuardType(int type) {
        entityData.set(DATA_TYPE, type);
        refreshDimensions();
    }

    @Override
    public boolean fireImmune() {
        return getGuardType() == 1 || super.fireImmune();
    }

    @Override
    protected net.minecraft.world.entity.EntityDimensions getDefaultDimensions(net.minecraft.world.entity.Pose pose) {
        return getGuardType() == 1 ? net.minecraft.world.entity.EntityDimensions.scalable(0.72F, 2.34F) : super.getDefaultDimensions(pose);
    }

    @Override
    public @Nullable SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason, @Nullable SpawnGroupData groupData) {
        SpawnGroupData data = super.finalizeSpawn(level, difficulty, reason, groupData);
        setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
        setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.LEATHER_BOOTS));
        setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.LEATHER_LEGGINGS));
        setItemSlot(EquipmentSlot.CHEST, new ItemStack(random.nextInt(5) == 0 ? Items.IRON_CHESTPLATE : Items.LEATHER_CHESTPLATE));
        setItemSlot(EquipmentSlot.HEAD, new ItemStack(random.nextInt(5) == 0 ? Items.IRON_HELMET : Items.LEATHER_HELMET));
        setHome(blockPosition());
        setCombatTask();
        return data;
    }

    /** The place the guard defends. */
    public void setHome(BlockPos pos) {
        setHomeTo(pos, 32);
    }

    public void setCombatTask() {
        if (level() == null || level().isClientSide()) {
            return;
        }
        goalSelector.removeGoal(meleeGoal);
        goalSelector.removeGoal(rangedGoal);
        goalSelector.addGoal(4, getMainHandItem().is(Items.BOW) ? rangedGoal : meleeGoal);
    }

    @Override
    public void setItemSlot(EquipmentSlot slot, ItemStack stack) {
        super.setItemSlot(slot, stack);
        if (slot == EquipmentSlot.MAINHAND) {
            setCombatTask();
        }
    }

    @Override
    public void aiStep() {
        updateSwingTime();
        super.aiStep();
        if (!level().isClientSide() && getTarget() == null && ++healTimer >= 70) {
            healTimer = 0;
            heal(1.0F);
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.getEntity() instanceof VillageGuard || source.getEntity() instanceof WitchHunter) {
            return false;
        }
        return super.hurtServer(level, source, amount);
    }

    @Override
    public void performRangedAttack(LivingEntity target, float power) {
        if (!(level() instanceof ServerLevel serverLevel)) {
            return;
        }
        ItemStack bow = getMainHandItem().isEmpty() ? new ItemStack(Items.BOW) : getMainHandItem();
        AbstractArrow arrow = ProjectileUtil.getMobArrow(this, new ItemStack(Items.ARROW), power, bow);
        arrow.setBaseDamage(power * 2.0 + random.nextGaussian() * 0.25 + serverLevel.getDifficulty().getId() * 0.11);
        if (getGuardType() == 1) {
            arrow.igniteForSeconds(5.0F);
        }
        double dx = target.getX() - getX();
        double dy = target.getY(0.3333) - arrow.getY();
        double dz = target.getZ() - getZ();
        double flat = Math.sqrt(dx * dx + dz * dz);
        Projectile.spawnProjectileUsingShoot(arrow, serverLevel, new ItemStack(Items.ARROW), dx, dy + flat * 0.2, dz, 1.6F, 16 - serverLevel.getDifficulty().getId() * 4);
        playSound(SoundEvents.SKELETON_SHOOT, 1.0F, 1.0F / (random.nextFloat() * 0.4F + 0.8F));
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.VILLAGER_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.VILLAGER_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.VILLAGER_DEATH;
    }

    @Override
    public float getVoicePitch() {
        return 0.8F;
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean killedByPlayer) {
        super.dropCustomDeathLoot(level, source, killedByPlayer);
        spawnAtLocation(level, new ItemStack(Items.ARROW, random.nextInt(3)));
        if (random.nextInt(40) == 0) {
            spawnAtLocation(level, new ItemStack(Items.LEATHER_HELMET));
        }
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("GuardType", getGuardType());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        setGuardType(input.getIntOr("GuardType", 0));
        setCombatTask();
    }
}
