package com.witcheryport.entity;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.witcheryport.Witchery;
import com.witcheryport.dimension.Torment;
import com.witcheryport.infusion.BossSpells;
import com.witcheryport.registry.WitcheryDamage;
import com.witcheryport.registry.WitcheryDimensions;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomFlyingGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.PathNavigation;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;

/**
 * The Lord of Torment: a winged, horned demon that hovers and hurls bursts of fire (three balls, now and then nine) from
 * range. 500 health, boss bar, fire immune, takes at most 5 from a hit and nothing from explosions; slows a flying player.
 * At half health the fight moves to the Torment maze with nearby players and previous direct attackers.
 */
public class LordOfTorment extends Monster implements RangedAttackMob {
    private static final SoundEvent LAUGH = sound("mob.torment.laugh");
    private static final SoundEvent HIT = sound("mob.torment.hit");
    private static final SoundEvent DEATH = sound("mob.torment.death");

    private final ServerBossEvent bossEvent = new ServerBossEvent(UUID.randomUUID(), getDisplayName(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.PROGRESS);
    private final Set<UUID> attackers = new HashSet<>();

    public LordOfTorment(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        moveControl = new FlyingMoveControl(this, 10, true);
        setNoGravity(true);
        this.xpReward = 80;
        setPersistenceRequired();
    }

    private static SoundEvent sound(String name) {
        return SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(Witchery.MODID, name));
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 500.0).add(Attributes.MOVEMENT_SPEED, 0.2).add(Attributes.FLYING_SPEED, 0.4)
                .add(Attributes.ATTACK_DAMAGE, 8.0).add(Attributes.FOLLOW_RANGE, 50.0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new FloatGoal(this));
        goalSelector.addGoal(2, new RangedAttackGoal(this, 1.0, 20, 60, 12.0F));
        goalSelector.addGoal(6, new WaterAvoidingRandomFlyingGoal(this, 0.8));
        goalSelector.addGoal(7, new LookAtPlayerGoal(this, Player.class, 8.0F));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    protected PathNavigation createNavigation(Level level) {
        FlyingPathNavigation navigation = new FlyingPathNavigation(this, level);
        navigation.setCanOpenDoors(false);
        navigation.setCanFloat(true);
        return navigation;
    }

    @Override
    public boolean fireImmune() {
        return true;
    }

    @Override
    public void aiStep() {
        if (level().isClientSide()) {
            level().addParticle(ParticleTypes.FLAME, getRandomX(0.5), getY() + 0.1 + random.nextDouble() * 2.0, getRandomZ(0.5), 0.0, 0.0, 0.0);
        }
        super.aiStep();
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        bossEvent.setProgress(getHealth() / getMaxHealth());
        LivingEntity target = getTarget();
        boolean flying = target != null && (target.isFallFlying() || target instanceof Player p && p.getAbilities().flying);
        if (flying && random.nextDouble() < 0.05 && !target.hasEffect(MobEffects.SLOWNESS)) {
            target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 200, 5));
        }
    }

    @Override
    public void performRangedAttack(LivingEntity target, float power) {
        if (level() instanceof ServerLevel level && target.isAlive()) {
            swing(InteractionHand.MAIN_HAND);
            BossSpells.torment(level, this, target, power);
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.is(DamageTypeTags.IS_EXPLOSION)) {
            return false;
        }
        if (source.getDirectEntity() instanceof ServerPlayer player) attackers.add(player.getUUID());
        float damage = source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) ? amount
                : Math.min(amount, source.is(WitcheryDamage.DEMONIC) ? 8.0F : 5.0F);
        boolean damaged = super.hurtServer(level, source, damage);
        if (damaged && isAlive() && level.dimension() != WitcheryDimensions.TORMENT && getHealth() <= getMaxHealth() * 0.5F) {
            int floor = Torment.randomFloor(level);
            var nearby = new AABB(getX() - 16, getY() - 32, getZ() - 16, getX() + 16, getY() + 32, getZ() + 16);
            for (var player : level.players()) {
                if (attackers.contains(player.getUUID()) || nearby.intersects(player.getBoundingBox())) {
                    Torment.requestFight(player, floor);
                }
            }
            Torment.effects(level, position());
            discard();
        }
        return damaged;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if (!attackers.isEmpty()) output.store("Attackers", UUIDUtil.CODEC.listOf(), List.copyOf(attackers));
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        attackers.clear();
        input.read("Attackers", UUIDUtil.CODEC.listOf()).ifPresent(attackers::addAll);
    }

    @Override
    public int getAmbientSoundInterval() {
        return 200;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return LAUGH;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return HIT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return DEATH;
    }

    @Override
    protected float getSoundVolume() {
        return 2.0F;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public void startSeenByPlayer(ServerPlayer player) {
        super.startSeenByPlayer(player);
        bossEvent.addPlayer(player);
    }

    @Override
    public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        bossEvent.removePlayer(player);
    }

    @Override
    public void setCustomName(Component name) {
        super.setCustomName(name);
        bossEvent.setName(getDisplayName());
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean killedByPlayer) {
        super.dropCustomDeathLoot(level, source, killedByPlayer);
        spawnAtLocation(level, EnchantmentHelper.enchantItem(random, new ItemStack(Items.BOOK), 33 + random.nextInt(8), level.registryAccess(), Optional.empty()));
        spawnAtLocation(level, EnchantmentHelper.enchantItem(random, new ItemStack(Items.BOOK), 31 + random.nextInt(6), level.registryAccess(), Optional.empty()));
        spawnAtLocation(level, new ItemStack(WitcheryItems.ALL.get("ingredient_demonheart").get()));
        spawnAtLocation(level, new ItemStack(WitcheryItems.ALL.get("ingredient_brewsoultorment").get()));
    }
}
