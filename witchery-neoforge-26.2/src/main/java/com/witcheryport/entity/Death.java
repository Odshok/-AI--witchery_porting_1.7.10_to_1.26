package com.witcheryport.entity;

import java.util.Optional;
import java.util.UUID;

import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.resources.Identifier;

/**
 * Death himself: a thousand health, boss bar, immune to fire. He only wakes when a player looks at him for a moment;
 * then he hunts that player, running at a great speed and teleporting away whenever they stare back while he is close,
 * or after them when they are far. Arrows make him blink away instead of hurting. His touch takes 15 percent of the
 * victim's health. Takes at most 15 from a hit, heals one a second, and a flying target is slowed. TODO: the death
 * animation, the sword of death name in the language file for other languages.
 */
public class Death extends Monster {
    private static final Identifier BOOST_ID = Identifier.fromNamespaceAndPath("witchery", "death_attacking_speed");
    private static final AttributeModifier ATTACKING_BOOST = new AttributeModifier(BOOST_ID, 6.2, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);

    private final ServerBossEvent bossEvent = new ServerBossEvent(UUID.randomUUID(), getDisplayName(), BossEvent.BossBarColor.PURPLE, BossEvent.BossBarOverlay.PROGRESS);
    private int teleportDelay;
    private int stareTimer;
    private boolean boosted;

    public Death(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 80;
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 1000.0).add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.ATTACK_DAMAGE, 7.0)
                .add(Attributes.FOLLOW_RANGE, 64.0).add(Attributes.STEP_HEIGHT, 1.0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0, false));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
    }

    @Override
    public boolean fireImmune() {
        return true;
    }

    /** True when the player's eyes are on him. */
    private boolean isWatchedBy(Player player) {
        Vec3 look = player.getViewVector(1.0F).normalize();
        Vec3 toDeath = new Vec3(getX() - player.getX(), getY() + getBbHeight() / 2.0 - (player.getY() + player.getEyeHeight()), getZ() - player.getZ());
        double distance = toDeath.length();
        return look.dot(toDeath.normalize()) > 1.0 - 0.025 / distance;
    }

    @Override
    public void aiStep() {
        if (level().isClientSide()) {
            for (int i = 0; i < 2; i++) {
                level().addParticle(ParticleTypes.PORTAL, getRandomX(0.5), getRandomY() - 0.25, getRandomZ(0.5), (random.nextDouble() - 0.5) * 2.0, -random.nextDouble(),
                        (random.nextDouble() - 0.5) * 2.0);
            }
        }
        super.aiStep();
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        bossEvent.setProgress(getHealth() / getMaxHealth());
        if (tickCount % 20 == 0) {
            heal(1.0F);
        }
        LivingEntity target = getTarget();
        if (target == null) {
            Player player = level.getNearestPlayer(this, 64.0);
            if (player != null && isWatchedBy(player)) {
                if (stareTimer == 0) {
                    level.playSound(null, player.blockPosition(), SoundEvents.WITHER_SPAWN, net.minecraft.sounds.SoundSource.HOSTILE, 1.0F, 1.0F);
                }
                if (stareTimer++ == 5) {
                    stareTimer = 0;
                    setTarget(player);
                }
            } else {
                stareTimer = 0;
            }
        }
        target = getTarget();
        if (boosted != (target != null)) {
            var speed = getAttribute(Attributes.MOVEMENT_SPEED);
            speed.removeModifier(BOOST_ID);
            if (target != null) {
                speed.addTransientModifier(ATTACKING_BOOST);
            }
            boosted = target != null;
        }
        if (target != null) {
            getLookControl().setLookAt(target, 100.0F, 100.0F);
            if (target.isAlive()) {
                boolean looking = target instanceof Player player && isWatchedBy(player);
                if (!looking && random.nextInt(100) != 0) {
                    if (target.distanceToSqr(this) > 256.0 && teleportDelay++ >= 30 && teleportToEntity(target)) {
                        teleportDelay = 0;
                    }
                } else {
                    if (target.distanceToSqr(this) < 16.0) {
                        teleportRandomly();
                    }
                    teleportDelay = 0;
                }
                boolean flying = target.isFallFlying() || target instanceof Player p && p.getAbilities().flying;
                if (flying && random.nextDouble() < 0.05 && !target.hasEffect(MobEffects.SLOWNESS)) {
                    target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 200, 5));
                }
            }
        } else {
            teleportDelay = 0;
        }
    }

    boolean teleportRandomly() {
        double x = getX() + (random.nextDouble() - 0.5) * 32.0;
        double y = getY() + (random.nextInt(64) - 32);
        double z = getZ() + (random.nextDouble() - 0.5) * 32.0;
        return blinkTo(x, y, z);
    }

    private boolean teleportToEntity(Entity target) {
        Vec3 away = new Vec3(getX() - target.getX(), getY(0.5) - target.getEyeY(), getZ() - target.getZ()).normalize();
        double x = getX() + (random.nextDouble() - 0.5) * 8.0 - away.x * 16.0;
        double y = getY() + (random.nextInt(16) - 8) - away.y * 16.0;
        double z = getZ() + (random.nextDouble() - 0.5) * 8.0 - away.z * 16.0;
        return blinkTo(x, y, z);
    }

    private boolean blinkTo(double x, double y, double z) {
        double ox = getX();
        double oy = getY();
        double oz = getZ();
        if (!randomTeleport(x, y, z, true)) {
            return false;
        }
        if (level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.PORTAL, ox, oy + 1.0, oz, 40, 0.4, 0.8, 0.4, 0.2);
            server.sendParticles(ParticleTypes.PORTAL, getX(), getY() + 1.0, getZ(), 40, 0.4, 0.8, 0.4, 0.2);
        }
        return true;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return super.hurtServer(level, source, amount);
        }
        if (isInvulnerableTo(level, source)) {
            return false;
        }
        if (source.getEntity() instanceof Player && getTarget() == null && source.getEntity() instanceof LivingEntity attacker) {
            setTarget(attacker);
        }
        if (source.is(DamageTypeTags.IS_PROJECTILE) || source.getDirectEntity() != source.getEntity() && source.getDirectEntity() != null) {
            for (int i = 0; i < 64; i++) {
                if (teleportRandomly()) {
                    return true;
                }
            }
        }
        return super.hurtServer(level, source, Math.min(amount, 15.0F));
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        float damage = target instanceof LivingEntity living ? Math.max(living.getMaxHealth() * 0.15F, 1.0F) : (float) getAttributeValue(Attributes.ATTACK_DAMAGE);
        return SummonedUndead.touchOfDeath(target, this, damage);
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.SKELETON_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.SKELETON_DEATH;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return null;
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
        spawnAtLocation(level, new ItemStack(Items.SKELETON_SKULL));
        spawnAtLocation(level, new ItemStack(Items.BONE, 5));
        spawnAtLocation(level, EnchantmentHelper.enchantItem(random, new ItemStack(Items.BOOK), 30 + random.nextInt(10), level.registryAccess(), Optional.empty()));
        if (random.nextInt(4) == 0) {
            ItemStack sword = EnchantmentHelper.enchantItem(random, new ItemStack(Items.DIAMOND_SWORD), 40, level.registryAccess(), Optional.empty());
            sword.set(DataComponents.CUSTOM_NAME, Component.translatable("item.witchery.swordofdeath.customname"));
            spawnAtLocation(level, sword);
        }
        switch (random.nextInt(5)) {
            case 0 -> {
                spawnAtLocation(level, new ItemStack(Items.SADDLE));
                spawnAtLocation(level, new ItemStack(WitcheryItems.ALL.get("ingredient_binkyhead").get()));
            }
            case 1 -> spawnAtLocation(level, new ItemStack(WitcheryItems.ALL.get("deathscowl").get()));
            case 2 -> spawnAtLocation(level, new ItemStack(WitcheryItems.ALL.get("deathsrobe").get()));
            case 3 -> spawnAtLocation(level, new ItemStack(WitcheryItems.ALL.get("deathsfeet").get()));
            default -> spawnAtLocation(level, new ItemStack(WitcheryItems.ALL.get("deathshand").get()));
        }
    }
}
