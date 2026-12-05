package com.witcheryport.entity;

import java.util.Optional;
import java.util.UUID;

import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.MoveTowardsTargetGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

/**
 * The Horned Huntsman, the god of the hunt: 400 health, a boss bar, fire immune, never more than 15 damage per hit, heals
 * a point a second, shoots arrows from afar, hits for 7 to 21 and throws the target up, teleports to its target when
 * stuck and every so often calls a wolf that hunts it. Drops wither skulls, an enchanted book, infernal blood and, a
 * quarter of the time, the huntsman's spear. Shares the god rules of {@link GoblinBoss} except the partner scaling.
 */
public class HornedHuntsman extends GoblinBoss implements RangedAttackMob {
    private boolean explosiveEntrance;
    private @Nullable UUID huntCaller;

    public HornedHuntsman(EntityType<? extends Monster> type, Level level) {
        super(type, level, 200);
        this.xpReward = 70;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createBossAttributes(4.0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0, true));
        goalSelector.addGoal(3, new MoveTowardsTargetGoal(this, 1.0, 48.0F));
        goalSelector.addGoal(4, new RangedAttackGoal(this, 1.0, 20, 60, 30.0F));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 1.0));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 6.0F));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, 0, false, false,
                (candidate, level) -> candidate.getUUID().equals(huntCaller)) {
            @Override
            public boolean canUse() {
                return huntCaller != null && super.canUse();
            }
        });
        targetSelector.addGoal(2, new HurtByTargetGoal(this));
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    public void huntCaller(Player caller) {
        huntCaller = caller.getUUID();
        setTarget(caller);
    }

    @Override
    public void startInvulnerability() {
        super.startInvulnerability();
        updateControlFlags();
    }

    @Override
    protected void updateControlFlags() {
        super.updateControlFlags();
        if (isSpawnProtected()) {
            goalSelector.disableControlFlag(Goal.Flag.MOVE);
            goalSelector.disableControlFlag(Goal.Flag.LOOK);
            goalSelector.disableControlFlag(Goal.Flag.JUMP);
        }
    }

    /** The next spawn phase ends with an explosion (the ritual entrance). */
    public void causeExplosiveEntrance() {
        explosiveEntrance = true;
    }

    @Override
    protected void onInvulnerabilityEnd(ServerLevel level) {
        updateControlFlags();
        if (explosiveEntrance) {
            level.explode(this, getX(), getEyeY(), getZ(), 6.0F, false, Level.ExplosionInteraction.MOB);
        }
        level.levelEvent(1023, blockPosition(), 0);
    }

    @Override
    protected Class<? extends GoblinBoss> partnerClass() {
        return HornedHuntsman.class;
    }

    @Override
    protected double partnerDistanceSqr() {
        return Double.MAX_VALUE;
    }

    @Override
    protected double healPerSecond() {
        return 1.0;
    }

    @Override
    protected Item trophy() {
        return WitcheryItems.ALL.get("huntsmanspear").get();
    }

    @Override
    protected float attackDamage() {
        return 7.0F + random.nextInt(15);
    }

    @Override
    protected double attackLift() {
        return 0.4;
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        boolean entering = isSpawnProtected();
        super.customServerAiStep(level);
        if (entering) {
            return;
        }
        LivingEntity target = getTarget();
        if (target != null && isAlive() && tickCount % (200 + random.nextInt(4) * 100) == 0 && distanceToSqr(target) <= 256.0 && hasLineOfSight(target)) {
            Wolf wolf = EntityTypes.WOLF.create(level, EntitySpawnReason.MOB_SUMMONED);
            if (wolf != null) {
                wolf.snapTo(getX() - 0.5 + random.nextDouble(), getY(), getZ() - 0.5 + random.nextDouble(), getYHeadRot(), getXRot());
                wolf.setTarget(target);
                wolf.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 20000, 1));
                level.sendParticles(ParticleTypes.WITCH, wolf.getX(), wolf.getY() + 0.5, wolf.getZ(), 15, 0.5, 0.5, 0.5, 0.05);
                level.addFreshEntity(wolf);
            }
        }
    }

    @Override
    public void performRangedAttack(LivingEntity target, float power) {
        if (!(level() instanceof ServerLevel serverLevel)) {
            return;
        }
        ItemStack bow = new ItemStack(Items.BOW);
        AbstractArrow arrow = ProjectileUtil.getMobArrow(this, new ItemStack(Items.ARROW), power, bow);
        arrow.setBaseDamage(power * 8.0 + random.nextGaussian() * 0.25 + serverLevel.getDifficulty().getId() * 0.11);
        double dx = target.getX() - getX();
        double dy = target.getY(0.3333) - arrow.getY();
        double dz = target.getZ() - getZ();
        double flat = Math.sqrt(dx * dx + dz * dz);
        Projectile.spawnProjectileUsingShoot(arrow, serverLevel, new ItemStack(Items.ARROW), dx, dy + flat * 0.2, dz, 1.6F, 14 - serverLevel.getDifficulty().getId() * 4);
        playSound(SoundEvents.SKELETON_SHOOT, 1.0F, 1.0F / (random.nextFloat() * 0.4F + 0.8F));
    }

    @Override
    protected void dropBossLoot(ServerLevel level) {
        spawnAtLocation(level, new ItemStack(Items.WITHER_SKELETON_SKULL, random.nextInt(3) == 0 ? 3 : 2));
        spawnAtLocation(level, EnchantmentHelper.enchantItem(random, new ItemStack(Items.BOOK), 30, level.registryAccess(), Optional.empty()));
        spawnAtLocation(level, new ItemStack(WitcheryItems.ALL.get("ingredient_infernalblood").get()));
        if (random.nextInt(4) == 0) {
            spawnAtLocation(level, new ItemStack(trophy()));
        }
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.ENDER_DRAGON_GROWL;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("ExplosiveEntrance", explosiveEntrance);
        output.storeNullable("HuntCaller", UUIDUtil.CODEC, huntCaller);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        explosiveEntrance = input.getBooleanOr("ExplosiveEntrance", false);
        huntCaller = input.read("HuntCaller", UUIDUtil.CODEC).orElse(null);
        updateControlFlags();
    }
}
