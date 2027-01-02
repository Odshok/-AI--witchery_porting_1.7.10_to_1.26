package com.witcheryport.entity;

import com.witcheryport.registry.WitcherySounds;
import net.minecraft.sounds.SoundEvent;

import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.witcheryport.dimension.MirrorWorld;
import com.witcheryport.registry.WitcheryDimensions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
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
 * A reflection: the dark double that steps out of a mirror. It copies the nearest player within 10 blocks (their armour,
 * their best weapon and every potion effect on them), fights with that weapon (a bow shoots, anything else strikes), is
 * fire immune, takes at most 6 per hit, pulls a target it can see towards itself, and slows a flying target. It lives for its
 * lifetime if one is set. TODO: wearing the owner's skin (it uses the plain mirror texture), the wolfman form of werewolf
 * owners, the vampire flag and the spells it casts (a pull stands in for Attraho).
 */
public class Reflection extends Monster implements RangedAttackMob {
    private static final SoundEvent AMBIENT = WitcherySounds.event("mob.reflection.say");
    private static final SoundEvent HURT = WitcherySounds.event("mob.reflection.hit");
    private static final SoundEvent DEATH = WitcherySounds.event("mob.reflection.death");

    @Override
    protected SoundEvent getAmbientSound() {
        return AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return DEATH;
    }

    private final RangedAttackGoal rangedGoal = new RangedAttackGoal(this, 1.0, 20, 60, 15.0F);
    private final MeleeAttackGoal meleeGoal = new MeleeAttackGoal(this, 1.2, false);
    private @Nullable UUID owner;
    private String ownerName = "";
    private int livingTicks = -1;
    private boolean ranged;
    private @Nullable BlockPos mirrorRoom;

    public Reflection(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 50;
        getNavigation().setCanOpenDoors(true);
        setPersistenceRequired();
        goalSelector.addGoal(2, meleeGoal);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 100.0).add(Attributes.MOVEMENT_SPEED, 0.35).add(Attributes.FOLLOW_RANGE, 50.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0).add(Attributes.ATTACK_DAMAGE, 2.0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new FloatGoal(this));
        goalSelector.addGoal(3, new WaterAvoidingRandomStrollGoal(this, 1.0));
        goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 6.0F));
        goalSelector.addGoal(5, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true));
        targetSelector.addGoal(2, new HurtByTargetGoal(this));
    }

    public void setOwner(@Nullable Player player) {
        owner = player == null ? null : player.getUUID();
        ownerName = player == null ? "" : player.getGameProfile().name();
        setPersistenceRequired();
    }

    public void setLifetime(int ticks) {
        livingTicks = ticks;
    }

    public void bindMirrorRoom(BlockPos room) {
        mirrorRoom = room.immutable();
    }

    @Override
    public void tick() {
        if (mirrorRoom != null && level() instanceof ServerLevel server && server.dimension() != WitcheryDimensions.MIRROR) {
            discard();
            return;
        }
        super.tick();
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (isDeadOrDying() && level() instanceof ServerLevel server) MirrorWorld.reflectionSlain(server, mirrorRoom, blockPosition());
    }

    @Override
    public Component getName() {
        return hasCustomName() || ownerName.isEmpty() ? super.getName() : Component.literal(ownerName);
    }

    @Override
    public boolean fireImmune() {
        return true;
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (tickCount % 30 == 1) {
            if (livingTicks > -1 && (livingTicks -= 30) <= 0) {
                discard();
                return;
            }
            Player ownerEntity = owner == null ? null : level.getPlayerByUUID(owner);
            Player nearest = level.getNearestPlayer(this, 10.0);
            if (nearest != null && (ownerEntity == null || ownerEntity.distanceToSqr(this) > 100.0)) {
                setOwner(nearest);
                ownerEntity = nearest;
            }
            if (ownerEntity == null) {
                for (EquipmentSlot slot : new EquipmentSlot[] { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND }) {
                    setItemSlot(slot, ItemStack.EMPTY);
                }
            } else {
                mirror(ownerEntity);
            }
            chooseCombat();
            LivingEntity target = getTarget();
            if (target != null && isAlive() && getNavigation().isDone() && hasLineOfSight(target)) {
                level.sendParticles(ParticleTypes.WITCH, target.getX(), target.getY() + 1.0, target.getZ(), 12, 0.3, 0.5, 0.3, 0.02);
                target.setDeltaMovement(target.getDeltaMovement().add(position().subtract(target.position()).normalize().scale(0.6)));
                target.hurtMarked = true;
            }
        }
        LivingEntity target = getTarget();
        if (target != null && random.nextDouble() < 0.05 && (target.isFallFlying() || target instanceof Player p && p.getAbilities().flying)
                && !target.hasEffect(MobEffects.SLOWNESS)) {
            target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 200, 5));
        }
    }

    private static boolean isWeapon(ItemStack stack) {
        return stack.is(ItemTags.SWORDS) || stack.is(ItemTags.AXES) || stack.is(Items.BOW) || stack.is(Items.CROSSBOW) || stack.is(Items.TRIDENT);
    }

    private void mirror(Player player) {
        for (EquipmentSlot slot : new EquipmentSlot[] { EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET }) {
            setItemSlot(slot, player.getItemBySlot(slot).copy());
        }
        ItemStack best = player.getMainHandItem();
        for (int slot = 0; slot < 9 && !isWeapon(best); slot++) {
            ItemStack stack = player.getInventory().getItem(slot);
            if (isWeapon(stack)) {
                best = stack;
            }
        }
        setItemSlot(EquipmentSlot.MAINHAND, best.copy());
        if (tickCount % 60 == 1) {
            removeAllEffects();
            for (MobEffectInstance effect : player.getActiveEffects()) {
                addEffect(new MobEffectInstance(effect));
            }
        }
    }

    private void chooseCombat() {
        ItemStack held = getMainHandItem();
        boolean wantRanged = held.is(Items.BOW) || held.is(Items.CROSSBOW);
        if (wantRanged != ranged) {
            ranged = wantRanged;
            goalSelector.removeGoal(ranged ? meleeGoal : rangedGoal);
            goalSelector.addGoal(2, ranged ? rangedGoal : meleeGoal);
        }
    }

    @Override
    public void performRangedAttack(LivingEntity target, float power) {
        if (!(level() instanceof ServerLevel serverLevel)) {
            return;
        }
        ItemStack weapon = getMainHandItem();
        AbstractArrow arrow = ProjectileUtil.getMobArrow(this, new ItemStack(Items.ARROW), power, weapon);
        arrow.setBaseDamage(power * 2.0 + random.nextGaussian() * 0.25 + serverLevel.getDifficulty().getId() * 0.11);
        double dx = target.getX() - getX();
        double dy = target.getY(0.3333) - arrow.getY();
        double dz = target.getZ() - getZ();
        double flat = Math.sqrt(dx * dx + dz * dz);
        Projectile.spawnProjectileUsingShoot(arrow, serverLevel, new ItemStack(Items.ARROW), dx, dy + flat * 0.2, dz, 1.6F, 14 - serverLevel.getDifficulty().getId() * 4);
        playSound(SoundEvents.SKELETON_SHOOT, 1.0F, 1.0F / (random.nextFloat() * 0.4F + 0.8F));
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return super.hurtServer(level, source, amount);
        }
        return super.hurtServer(level, source, Math.min(amount, 6.0F));
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putString("Owner", owner == null ? "" : owner.toString());
        output.putString("OwnerName", ownerName);
        output.putInt("LivingTicks", livingTicks);
        output.storeNullable("MirrorRoom", BlockPos.CODEC, mirrorRoom);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        String stored = input.getStringOr("Owner", "");
        owner = stored.isEmpty() ? null : UUID.fromString(stored);
        ownerName = input.getStringOr("OwnerName", "");
        livingTicks = input.getIntOr("LivingTicks", -1);
        mirrorRoom = input.read("MirrorRoom", BlockPos.CODEC).orElse(null);
    }
}
