package com.witcheryport.entity;

import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.SpawnGroupData;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.DifficultyInstance;

import org.jspecify.annotations.Nullable;

/**
 * Mog, the archer goblin god: a bow that appears and vanishes at random, fast shots with strong damage, hits for 7 to 21
 * when cornered. Drops Mog's quiver half of the time. See {@link GoblinBoss} for the shared rules.
 */
public class GoblinMog extends GoblinBoss implements RangedAttackMob {
    private static final SoundEvent IDLE = SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(Witchery.MODID, "mob.goblin.mog_idle"));

    public GoblinMog(EntityType<? extends Monster> type, Level level) {
        super(type, level, 300);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return createBossAttributes(5.0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new FloatGoal(this));
        goalSelector.addGoal(4, new RangedAttackGoal(this, 1.0, 40, 80, 30.0F));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 1.0));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 6.0F));
        goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    public @Nullable SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason, @Nullable SpawnGroupData data) {
        setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
        return super.finalizeSpawn(level, difficulty, reason, data);
    }

    @Override
    protected Class<? extends GoblinBoss> partnerClass() {
        return GoblinGulg.class;
    }

    @Override
    protected double healPerSecond() {
        return 1.0;
    }

    @Override
    protected Item trophy() {
        return WitcheryItems.ALL.get("quiverofmog").get();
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
        super.customServerAiStep(level);
        if (getMainHandItem().isEmpty() && random.nextInt(100) == 0) {
            setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
            level.sendParticles(ParticleTypes.WITCH, getX(), getY() + 1.0, getZ(), 10, 0.4, 0.5, 0.4, 0.05);
        }
    }

    @Override
    public void performRangedAttack(LivingEntity target, float power) {
        ItemStack bow = getMainHandItem();
        if (!bow.is(Items.BOW) || !(level() instanceof ServerLevel serverLevel)) {
            return;
        }
        AbstractArrow arrow = ProjectileUtil.getMobArrow(this, new ItemStack(Items.ARROW), power, bow);
        double factor = target.isFallFlying() ? 2.5 : 1.5;
        double dx = target.getX() - getX();
        double dy = target.getY(0.3333) - arrow.getY();
        double dz = target.getZ() - getZ();
        double flat = Math.sqrt(dx * dx + dz * dz);
        arrow.setBaseDamage(power * 8.0 + random.nextGaussian() * 0.25 + serverLevel.getDifficulty().getId() * 0.11);
        Projectile.spawnProjectileUsingShoot(arrow, serverLevel, new ItemStack(Items.ARROW), dx, dy + flat * 0.2, dz, (float) (1.6 * factor),
                14 - serverLevel.getDifficulty().getId() * 4);
        playSound(SoundEvents.SKELETON_SHOOT, 1.0F, 1.0F / (random.nextFloat() * 0.4F + 0.8F));
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return IDLE;
    }
}
