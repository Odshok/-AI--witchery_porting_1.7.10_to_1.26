package com.witcheryport.entity;

import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.phys.AABB;
import org.jspecify.annotations.Nullable;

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
    private @Nullable UUID summoningTarget;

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
        if (summoningTarget != null && getTarget() == null && level.getPlayerByUUID(summoningTarget) instanceof ServerPlayer player && !player.isCreative() && canAttack(player)) {
            setTarget(player);
        }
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

    /** Search for either god around the statue, then try the original randomly chosen spawn column. */
    public static boolean summonPair(ServerLevel level, BlockPos statue, Player target, int detectDistance, int spawnDistance) {
        Vec3 center = Vec3.atCenterOf(statue);
        if (!level.getEntitiesOfClass(GoblinBoss.class, new AABB(center, center).inflate(detectDistance)).isEmpty()) return false;
        if (level.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL) return false;
        GoblinMog mog = com.witcheryport.registry.WitcheryEntities.GOBLINMOG.get().create(level, EntitySpawnReason.MOB_SUMMONED);
        GoblinGulg gulg = com.witcheryport.registry.WitcheryEntities.GOBLINGULG.get().create(level, EntitySpawnReason.MOB_SUMMONED);
        if (mog == null || gulg == null) return false;

        BlockPos column = statue.offset(level.getRandom().nextInt(spawnDistance * 2 + 1) - spawnDistance, 0,
                level.getRandom().nextInt(spawnDistance * 2 + 1) - spawnDistance);
        BlockPos spawn = findSpawn(level, column);
        if (spawn == null) return false;
        Vec3 location = Vec3.atBottomCenterOf(spawn).add(0, 0.05, 0);
        for (GoblinBoss boss : List.of(mog, gulg)) {
            boss.snapTo(location.x, location.y, location.z, 0.0F, 0.0F);
            if (!level.getWorldBorder().isWithinBounds(boss.getBoundingBox()) || !level.noCollision(boss, boss.getBoundingBox(), true)
                    || !level.getEntitiesOfClass(LivingEntity.class, boss.getBoundingBox(), entity -> entity.isAlive() && !entity.isSpectator()).isEmpty()) {
                return false;
            }
            boss.finalizeSpawn(level, level.getCurrentDifficultyAt(spawn), EntitySpawnReason.MOB_SUMMONED, null);
            boss.startInvulnerability();
            boss.summoningTarget = target.getUUID();
            if (target.level() == level) boss.setTarget(target);
        }
        if (!level.addFreshEntity(mog) || !level.addFreshEntity(gulg)) {
            mog.discard();
            gulg.discard();
            return false;
        }
        level.sendParticles(ParticleTypes.FLAME, location.x, location.y + 0.9, location.z, 16, 1, 0.9, 1, 0.05);
        level.playSound(null, location.x, location.y, location.z, SoundEvents.WITHER_SPAWN, net.minecraft.sounds.SoundSource.HOSTILE, 1.0F, 1.0F);
        return true;
    }

    private static @Nullable BlockPos findSpawn(ServerLevel level, BlockPos column) {
        if (!level.hasChunksAt(column.offset(-1, 0, -1), column.offset(1, 0, 1))) return null;
        BlockPos.MutableBlockPos pos = column.mutable();
        int ceiling = Math.min(column.getY() + 8, level.getMaxY() - 3);
        while (pos.getY() < ceiling && !level.isEmptyBlock(pos)) pos.move(Direction.UP);
        while (pos.getY() > level.getMinY() && level.isEmptyBlock(pos)) pos.move(Direction.DOWN);
        if (!level.getBlockState(pos).isFaceSturdy(level, pos, Direction.UP)) return null;
        BlockPos spawn = pos.above();
        if (level.isOutsideBuildHeight(spawn.above()) || !level.isEmptyBlock(spawn) || !level.isEmptyBlock(spawn.above())) return null;
        return spawn;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("Invul", invulnerableTicks);
        output.storeNullable("SummoningTarget", UUIDUtil.CODEC, summoningTarget);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        invulnerableTicks = input.getIntOr("Invul", 0);
        summoningTarget = input.read("SummoningTarget", UUIDUtil.CODEC).orElse(null);
        if (hasCustomName()) {
            bossEvent.setName(getDisplayName());
        }
    }
}
