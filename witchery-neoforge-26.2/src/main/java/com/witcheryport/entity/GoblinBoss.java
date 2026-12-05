package com.witcheryport.entity;

import java.util.List;

import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * Shared part of the two goblin gods, Mog and Gulg: 400 health, a boss bar, a teleport towards the target, slow healing
 * and damage that depends on how close the partner god is (nothing within 3 blocks, a fifth within 6, half within 9,
 * four fifths within 16), never more than 15 per hit. They never despawn.
 */
public abstract class GoblinBoss extends Monster {
    private static final int INVULNERABLE_TICKS = 150;

    private final ServerBossEvent bossEvent = new ServerBossEvent(java.util.UUID.randomUUID(), getDisplayName(), BossEvent.BossBarColor.GREEN, BossEvent.BossBarOverlay.PROGRESS);
    private final int teleportInterval;
    private int invulnerableTicks;
    private long lastTeleport;

    protected GoblinBoss(EntityType<? extends Monster> type, Level level, int teleportInterval) {
        super(type, level);
        this.teleportInterval = teleportInterval;
        this.xpReward = 35;
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createBossAttributes(double armor) {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 400.0).add(Attributes.MOVEMENT_SPEED, 0.3).add(Attributes.FOLLOW_RANGE, 50.0)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0).add(Attributes.ARMOR, armor).add(Attributes.ATTACK_DAMAGE, 7.0);
    }

    /** The other kind of goblin god. */
    protected abstract Class<? extends GoblinBoss> partnerClass();

    protected abstract double healPerSecond();

    protected abstract Item trophy();

    @Override
    public boolean fireImmune() {
        return true;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    /** Starts the spawn phase: invulnerable for 7.5 seconds while the health refills. */
    public void startInvulnerability() {
        invulnerableTicks = INVULNERABLE_TICKS;
        setHealth(getMaxHealth() / 4.0F);
    }

    protected final boolean isSpawnProtected() {
        return invulnerableTicks > 0;
    }

    @Override
    public void setLastHurtByMob(LivingEntity hurtBy) {
        if (!(hurtBy instanceof GoblinBoss) && !(hurtBy instanceof Goblin)) {
            super.setLastHurtByMob(hurtBy);
        }
    }

    protected void onInvulnerabilityEnd(ServerLevel level) {
    }

    protected double partnerDistanceSqr() {
        double best = Double.MAX_VALUE;
        for (GoblinBoss partner : level().getEntitiesOfClass(partnerClass(), getBoundingBox().inflate(16.0))) {
            best = Math.min(best, distanceToSqr(partner));
        }
        return best;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return super.hurtServer(level, source, damage);
        }
        if (invulnerableTicks > 0) {
            return false;
        }
        double distance = partnerDistanceSqr();
        double scale = 1.0;
        if (distance <= 9.0) {
            return false;
        } else if (distance <= 36.0) {
            scale = 0.2;
        } else if (distance <= 81.0) {
            scale = 0.5;
        } else if (distance <= 256.0) {
            scale = 0.8;
        }
        return super.hurtServer(level, source, (float) Math.min(damage * scale, 15.0));
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        if (invulnerableTicks > 0) {
            if (--invulnerableTicks == 0) {
                onInvulnerabilityEnd(level);
            }
            if (tickCount % 10 == 0) {
                heal(20.0F);
            }
        } else {
            super.customServerAiStep(level);
            if (tickCount % 20 == 0) {
                heal((float) healPerSecond());
            }
            LivingEntity target = getTarget();
            if (target != null && getNavigation().isDone() && tickCount - lastTeleport > teleportInterval) {
                lastTeleport = tickCount;
                teleportTowards(level, target);
            }
        }
        bossEvent.setProgress(getHealth() / getMaxHealth());
    }

    private void teleportTowards(ServerLevel level, Entity target) {
        Vec3 away = new Vec3(getX() - target.getX(), getY(0.5) - target.getEyeY(), getZ() - target.getZ()).normalize();
        double x = getX() + (random.nextDouble() - 0.5) * 8.0 - away.x * 16.0;
        double y = getY() + (random.nextInt(16) - 8) - away.y * 16.0;
        double z = getZ() + (random.nextDouble() - 0.5) * 8.0 - away.z * 16.0;
        double fromX = getX();
        double fromY = getY();
        double fromZ = getZ();
        if (randomTeleport(x, y, z, true)) {
            level.sendParticles(ParticleTypes.PORTAL, fromX, fromY + 1.0, fromZ, 40, 0.4, 0.8, 0.4, 0.2);
            level.sendParticles(ParticleTypes.PORTAL, getX(), getY() + 1.0, getZ(), 40, 0.4, 0.8, 0.4, 0.2);
            level.playSound(null, fromX, fromY, fromZ, SoundEvents.ENDERMAN_TELEPORT, getSoundSource(), 1.0F, 1.0F);
            playSound(SoundEvents.ENDERMAN_TELEPORT, 1.0F, 1.0F);
        }
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        swing(InteractionHand.MAIN_HAND);
        boolean hit = target.hurtServer(level, damageSources().mobAttack(this), attackDamage());
        if (hit) {
            target.setDeltaMovement(target.getDeltaMovement().add(0.0, attackLift(), 0.0));
            target.hurtMarked = true;
        }
        playSound(SoundEvents.IRON_GOLEM_ATTACK, 1.0F, 1.0F);
        return hit;
    }

    protected abstract float attackDamage();

    protected abstract double attackLift();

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
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.ZOMBIE_HORSE_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.WITHER_DEATH;
    }

    @Override
    protected void playStepSound(net.minecraft.core.BlockPos pos, BlockState state) {
        playSound(SoundEvents.IRON_GOLEM_STEP, 1.0F, 1.0F);
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean killedByPlayer) {
        super.dropCustomDeathLoot(level, source, killedByPlayer);
        dropBossLoot(level);
    }

    protected void dropBossLoot(ServerLevel level) {
        spawnAtLocation(level, new ItemStack(WitcheryItems.ALL.get("ingredient_kobolditenugget").get(), random.nextInt(3) + 1));
        Item armour = List.of(Items.IRON_HELMET, Items.IRON_LEGGINGS, Items.IRON_CHESTPLATE, Items.IRON_BOOTS).get(random.nextInt(4));
        ItemStack stack = EnchantmentHelper.enchantItem(random, new ItemStack(armour), 30, level.registryAccess(), java.util.Optional.empty());
        spawnAtLocation(level, stack);
        if (random.nextBoolean()) {
            spawnAtLocation(level, new ItemStack(trophy()));
        }
    }

    /** Summons both gods next to each other, hunting the given player. Returns false when gods are already near. */
    public static boolean summonPair(ServerLevel level, double x, double y, double z, Player target) {
        if (!level.getEntitiesOfClass(GoblinMog.class, new net.minecraft.world.phys.AABB(x - 64, y - 64, z - 64, x + 64, y + 64, z + 64)).isEmpty()
                || !level.getEntitiesOfClass(GoblinGulg.class, new net.minecraft.world.phys.AABB(x - 64, y - 64, z - 64, x + 64, y + 64, z + 64)).isEmpty()) {
            return false;
        }
        GoblinMog mog = com.witcheryport.registry.WitcheryEntities.GOBLINMOG.get().create(level, net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);
        GoblinGulg gulg = com.witcheryport.registry.WitcheryEntities.GOBLINGULG.get().create(level, net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);
        if (mog == null || gulg == null) {
            return false;
        }
        mog.snapTo(x, y, z, 0.0F, 0.0F);
        gulg.snapTo(x + 1.5, y, z, 0.0F, 0.0F);
        for (GoblinBoss boss : new GoblinBoss[] {mog, gulg}) {
            boss.startInvulnerability();
            boss.setTarget(target);
            level.addFreshEntity(boss);
        }
        level.playSound(null, x, y, z, SoundEvents.WITHER_SPAWN, net.minecraft.sounds.SoundSource.HOSTILE, 1.0F, 1.0F);
        return true;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("Invul", invulnerableTicks);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        invulnerableTicks = input.getIntOr("Invul", 0);
        if (hasCustomName()) {
            bossEvent.setName(getDisplayName());
        }
    }
}
