package com.witcheryport.entity;

import java.util.Optional;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.RangedAttackGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownSplashPotion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * Baba Yaga: the witch of the woods, 500 health, boss bar, fights from range with splash potions (harming, poison, slowness,
 * weakness), teleports to her target, slows a flying target, takes at most 15 from a hit and only 15% of magic damage. She
 * punishes undead and wild animals that hit her by turning them into a cave spider, and non-wooden weapons sting the
 * player (a quarter of the damage comes back). A Baba Yaga called by a player (an owner) never fights that player, drops
 * witch ingredients nearby every five seconds and leaves after thirty. TODO: her brews (the brew projectiles and brews of
 * webs, thorns, frog's tongue, ink, Hitchcock, bats and wasting are not ported: vanilla potions instead), drinking potions,
 * the summoning ritual.
 */
public class BabaYaga extends Monster implements RangedAttackMob {
    private static final SoundEvent LIVING = sound("mob.baba.baba_living");
    private static final SoundEvent DEATH = sound("mob.baba.baba_death");
    private static final String[] WITCH_DROPS = { "ingredient_spectraldust", "ingredient_batwool", "ingredient_toeoffrog", "ingredient_owletswing", "ingredient_wormwood",
            "ingredient_belladonna", "ingredient_dogtongue", "ingredient_icyneedle", "ingredient_creeperheart", "ingredient_mutandis" };

    private final ServerBossEvent bossEvent = new ServerBossEvent(UUID.randomUUID(), getDisplayName(), BossEvent.BossBarColor.GREEN, BossEvent.BossBarOverlay.PROGRESS);
    private @Nullable UUID owner;
    private int lastTeleport;

    public BabaYaga(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 70;
        setPersistenceRequired();
    }

    private static SoundEvent sound(String name) {
        return SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(Witchery.MODID, name));
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 500.0).add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.ARMOR, 4.0)
                .add(Attributes.FOLLOW_RANGE, 32.0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new FloatGoal(this));
        goalSelector.addGoal(2, new RangedAttackGoal(this, 1.0, 60, 10.0F));
        goalSelector.addGoal(2, new WaterAvoidingRandomStrollGoal(this, 1.0));
        goalSelector.addGoal(3, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(3, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, 0, false, true, (target, level) -> !target.getUUID().equals(owner)));
    }

    public void setOwner(@Nullable UUID uuid) {
        owner = uuid;
    }

    public @Nullable UUID getOwner() {
        return owner;
    }

    @Override
    public boolean fireImmune() {
        return false;
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        bossEvent.setProgress(getHealth() / getMaxHealth());
        LivingEntity target = getTarget();
        if (target != null && (getNavigation().isDone() || random.nextDouble() < 0.02) && tickCount - lastTeleport > 100) {
            lastTeleport = tickCount;
            teleportToEntity(target);
        }
        if (target != null && random.nextDouble() < 0.05 && (target.isFallFlying() || target instanceof Player p && p.getAbilities().flying)
                && !target.hasEffect(MobEffects.SLOWNESS)) {
            target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 200, 5));
        }
        if (random.nextFloat() < 7.5E-4F) {
            level.sendParticles(ParticleTypes.WITCH, getX(), getEyeY() + 0.5, getZ(), 25, 0.15, 0.15, 0.15, 0.0);
        }
        Player master = owner == null ? null : level.getPlayerByUUID(owner);
        if (master != null) {
            if (distanceToSqr(master) < 64.0 && tickCount % 100 == 0) {
                int count = random.nextInt(3);
                for (int i = 0; i < count; i++) {
                    spawnAtLocation(level, new ItemStack(WitcheryItems.ALL.get(WITCH_DROPS[random.nextInt(WITCH_DROPS.length - 3)]).get()));
                }
            }
            if (tickCount > 600) {
                level.sendParticles(ParticleTypes.PORTAL, getX(), getY() + 1.0, getZ(), 40, 0.4, 0.8, 0.4, 0.2);
                discard();
            }
        }
    }

    private void teleportToEntity(Entity target) {
        Vec3 away = new Vec3(getX() - target.getX(), getY(0.5) - target.getEyeY(), getZ() - target.getZ()).normalize();
        double x = getX() + (random.nextDouble() - 0.5) * 8.0 - away.x * 8.0;
        double y = getY() + (random.nextInt(16) - 8) - away.y * 8.0;
        double z = getZ() + (random.nextDouble() - 0.5) * 8.0 - away.z * 8.0;
        double ox = getX();
        double oy = getY();
        double oz = getZ();
        if (randomTeleport(x, y, z, true) && level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.PORTAL, ox, oy + 1.0, oz, 40, 0.4, 0.8, 0.4, 0.2);
        }
    }

    @Override
    public void performRangedAttack(LivingEntity target, float power) {
        if (!(level() instanceof ServerLevel serverLevel)) {
            return;
        }
        Vec3 movement = target.getDeltaMovement();
        double xd = target.getX() + movement.x - getX();
        double yd = target.getEyeY() - 1.1F - getY();
        double zd = target.getZ() + movement.z - getZ();
        double dist = Math.sqrt(xd * xd + zd * zd);
        Holder<net.minecraft.world.item.alchemy.Potion> potion = Potions.HARMING;
        if (dist >= 8.0 && !target.hasEffect(MobEffects.SLOWNESS)) {
            potion = Potions.SLOWNESS;
        } else if (target.getHealth() >= 8.0F && !target.hasEffect(MobEffects.POISON)) {
            potion = Potions.POISON;
        } else if (dist <= 3.0 && !target.hasEffect(MobEffects.WEAKNESS) && random.nextFloat() < 0.25F) {
            potion = Potions.WEAKNESS;
        }
        ItemStack stack = PotionContents.createItemStack(Items.SPLASH_POTION, potion);
        Projectile.spawnProjectileUsingShoot(ThrownSplashPotion::new, serverLevel, stack, this, xd, yd + dist * 0.2, zd, dist <= 2.0 ? 0.45F : 0.75F, 8.0F);
        playSound(SoundEvents.WITCH_THROW, 1.0F, 0.8F + random.nextFloat() * 0.4F);
    }

    private static boolean isWooden(ItemStack stack) {
        if (stack.isEmpty()) {
            return false;
        }
        String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        return path.startsWith("wooden_") || path.equals("stick") || path.contains("stake");
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return super.hurtServer(level, source, amount);
        }
        if (source.getEntity() == this) {
            return false;
        }
        if (source.is(DamageTypes.MAGIC) || source.is(DamageTypes.INDIRECT_MAGIC)) {
            amount *= 0.15F;
        }
        boolean result = super.hurtServer(level, source, Math.min(amount, 15.0F));
        if (source.getEntity() instanceof Mob attacker && (attacker.is(EntityTypeTags.UNDEAD) || attacker instanceof TamableAnimal pet && !pet.isTame())) {
            var spider = EntityTypes.CAVE_SPIDER.create(level, EntitySpawnReason.MOB_SUMMONED);
            if (spider != null) {
                spider.snapTo(attacker.getX(), attacker.getY(), attacker.getZ(), attacker.getYRot(), attacker.getXRot());
                spider.setTarget(getTarget());
                level.addFreshEntity(spider);
                level.sendParticles(ParticleTypes.WITCH, spider.getX(), spider.getY() + 0.5, spider.getZ(), 20, 0.3, 0.3, 0.3, 0.02);
                attacker.discard();
            }
        }
        if (source.getEntity() instanceof Player player && !isWooden(player.getMainHandItem())) {
            player.hurtServer(level, level.damageSources().thorns(this), amount * 0.25F);
        }
        return result;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return LIVING;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.WITCH_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return DEATH;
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
        int stacks = random.nextInt(3) + 2;
        for (int i = 0; i < stacks; i++) {
            spawnAtLocation(level, new ItemStack(WitcheryItems.ALL.get(WITCH_DROPS[random.nextInt(WITCH_DROPS.length)]).get(), random.nextInt(3) + 1));
        }
        spawnAtLocation(level, EnchantmentHelper.enchantItem(random, new ItemStack(Items.BOOK), 30 + random.nextInt(8), level.registryAccess(), Optional.empty()));
        spawnAtLocation(level, new ItemStack(WitcheryItems.ALL.get("babashat").get()));
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putString("Owner", owner == null ? "" : owner.toString());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        String stored = input.getStringOr("Owner", "");
        owner = stored.isEmpty() ? null : UUID.fromString(stored);
    }
}
