package com.witcheryport.entity;

import com.witcheryport.block.BloodCrucibleBlock;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.vampire.Vampirism;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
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
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import org.jspecify.annotations.Nullable;

/**
 * A vampire: an undead noble in black clothes who hunts players and villagers by night and retreats to the place it was
 * born at (its coffin) at dawn. Sunlight sets it on fire. Ordinary damage cannot kill it: it drops to half a heart and
 * lives on; only fire, sunlight, the void, a boss or drowning and suffocating damage finish it. A completed village
 * hunt supplies a blood crucible near its coffin.
 */
public class Vampire extends PathfinderMob {
    private static final int FEEDS_PER_HUNT = 5;
    private BlockPos coffin = BlockPos.ZERO;
    private boolean hunting;
    private int feeds;

    public Vampire(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.xpReward = 20;
        getNavigation().setCanOpenDoors(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 20.0).add(Attributes.MOVEMENT_SPEED, 0.4).add(Attributes.ATTACK_DAMAGE, 5.0)
                .add(Attributes.FOLLOW_RANGE, 40.0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new FloatGoal(this));
        goalSelector.addGoal(8, new MeleeAttackGoal(this, 1.2, false));
        goalSelector.addGoal(9, new OpenDoorGoal(this, true));
        goalSelector.addGoal(10, new WaterAvoidingRandomStrollGoal(this, 1.0));
        goalSelector.addGoal(11, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(12, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Villager.class, true));
    }

    @Override
    public @Nullable SpawnGroupData finalizeSpawn(ServerLevelAccessor level, DifficultyInstance difficulty, EntitySpawnReason reason, @Nullable SpawnGroupData data) {
        coffin = blockPosition();
        setItemSlot(EquipmentSlot.FEET, new ItemStack(item("vampireboots")));
        boolean male = random.nextBoolean();
        if (male) {
            setItemSlot(EquipmentSlot.LEGS, new ItemStack(item(random.nextInt(3) == 0 ? "vampirelegs_kilt" : "vampirelegs")));
            setItemSlot(EquipmentSlot.CHEST, new ItemStack(item(random.nextInt(3) == 0 ? "vampirechaincoat" : "vampirecoat")));
        } else {
            setItemSlot(EquipmentSlot.LEGS, new ItemStack(item(random.nextInt(4) != 0 ? "vampirelegs_kilt" : "vampirelegs")));
            setItemSlot(EquipmentSlot.CHEST, new ItemStack(item(random.nextInt(3) == 0 ? "vampirechaincoat_female" : "vampirecoat_female")));
        }
        return super.finalizeSpawn(level, difficulty, reason, data);
    }

    private static Item item(String name) {
        return WitcheryItems.ALL.get(name).get();
    }

    public BlockPos getCoffin() {
        return coffin;
    }

    public void setCoffin(BlockPos pos) {
        coffin = pos.immutable();
    }

    @Override
    public boolean canAttack(LivingEntity target) {
        return (!(target instanceof Villager) || hunting)
                && (!(target instanceof Player player) || !Vampirism.isVampire(player))
                && super.canAttack(target);
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (!(level() instanceof ServerLevel level)) {
            return;
        }
        boolean daylight = level.dimensionType().hasSkyLight() && level.isBrightOutside();
        boolean sunlight = daylight && isInSunlight(level);
        if (sunlight) {
            if (tickCount % 20 == 2) igniteForSeconds(2.0F);
            if (getTarget() != null && getLastHurtByMob() == null) {
                setTarget(null);
            }
        }
        if (daylight) {
            if (tickCount % 100 == 2) {
                feeds = 0;
                if (hunting || sunlight) {
                    if (returnToCoffin(level)) hunting = false;
                }
            }
        } else if (hunting && feeds >= FEEDS_PER_HUNT && tickCount % 20 == 2) {
            if (returnToCoffin(level)) {
                hunting = false;
                BloodCrucibleBlock.collectFromHunt(level, coffin);
            }
        } else if (level.dimensionType().hasSkyLight() && !hunting && feeds < FEEDS_PER_HUNT && tickCount % 500 == 2) {
            startVillageHunt(level);
        }
    }

    private void startVillageHunt(ServerLevel level) {
        var village = level.getPoiManager().findClosest(type -> type.is(PoiTypes.MEETING), level::hasChunkAt,
                blockPosition(), 128, PoiManager.Occupancy.ANY);
        if (village.isEmpty()) return;
        BlockPos bell = village.get();
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (jumpTo(level, bell.relative(side))) {
                hunting = true;
                setHomeTo(bell, 32);
                return;
            }
        }
    }

    private boolean returnToCoffin(ServerLevel level) {
        setTarget(null);
        setLastHurtByMob(null);
        getNavigation().stop();
        if (isInSunlight(level) && level.hasChunkAt(coffin)
                && level.getBlockState(coffin).getBlock() instanceof com.witcheryport.vampire.CoffinBlock) {
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockPos spot = coffin.relative(side);
                if (level.hasChunkAt(spot) && !level.canSeeSky(spot.above()) && jumpTo(level, spot)) {
                    setHomeTo(coffin, 4);
                    return true;
                }
            }
        }
        if (coffin.distSqr(blockPosition()) > 16 && !jumpTo(level, coffin)) {
            for (Direction side : Direction.Plane.HORIZONTAL) {
                if (jumpTo(level, coffin.relative(side))) {
                    setHomeTo(coffin, 4);
                    return true;
                }
            }
            return false;
        }
        setHomeTo(coffin, 4);
        return true;
    }

    private boolean jumpTo(ServerLevel level, BlockPos destination) {
        if (!level.hasChunkAt(destination)) return false;
        double x = getX();
        double y = getY();
        double z = getZ();
        if (!randomTeleport(destination.getX() + 0.5, destination.getY(), destination.getZ() + 0.5, true)) return false;
        level.sendParticles(ParticleTypes.SMOKE, x, y + 1.5, z, 20, 0.4, 0.6, 0.4, 0.02);
        level.sendParticles(ParticleTypes.SMOKE, getX(), getY() + 1.5, getZ(), 20, 0.4, 0.6, 0.4, 0.02);
        return true;
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        if (hunting && target instanceof Villager villager) {
            if (feeds < FEEDS_PER_HUNT && random.nextInt(10) == 0) {
                feeds++;
                if (Vampirism.takeVillagerBlood(villager, 30) > 0) {
                    heal(4);
                    level.sendParticles(new DustParticleOptions(0xAA0000, 1.0F),
                            villager.getX(), villager.getY(0.8), villager.getZ(), 16, 0.3, 0.2, 0.3, 0);
        level.playSound(null, blockPosition(), com.witcheryport.registry.WitcherySounds.DRINK, SoundSource.HOSTILE, 0.8F, 1.0F);
                }
            }
            return true;
        }
        return super.doHurtTarget(level, target);
    }

    /** A day and open sky: the sun burns undead. Rain protects. */
    public boolean isInSunlight(ServerLevel level) {
        if (!level.dimensionType().hasSkyLight() || !level.isBrightOutside() || level.isRaining()) {
            return false;
        }
        BlockPos pos = BlockPos.containing(getX(), getEyeY(), getZ());
        return level.canSeeSky(pos);
    }

    /** Vampires shrug off ordinary death: they are left at half a heart unless the damage is of the lethal kind. */
    @Override
    public void die(DamageSource source) {
        if (isLethal(source)) {
            super.die(source);
            return;
        }
        setHealth(1.0F);
        if (source.is(DamageTypeTags.IS_FIRE) && random.nextInt(4) == 0) {
            igniteForSeconds(2.0F);
        }
    }

    private boolean isLethal(DamageSource source) {
        if (source.is(DamageTypeTags.IS_FIRE) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || source.is(DamageTypeTags.IS_DROWNING)) {
            return true;
        }
        if (source.is(net.minecraft.world.damagesource.DamageTypes.IN_WALL)) {
            return true;
        }
        return source.getEntity() instanceof GoblinBoss || source.getEntity() instanceof Demon;
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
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
        return 0.6F;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean killedByPlayer) {
        super.dropCustomDeathLoot(level, source, killedByPlayer);
        spawnAtLocation(level, new ItemStack(Items.SHEARS));
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("BaseX", coffin.getX());
        output.putInt("BaseY", coffin.getY());
        output.putInt("BaseZ", coffin.getZ());
        output.putBoolean("Hunting", hunting);
        output.putInt("HuntFeeds", feeds);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        coffin = new BlockPos(input.getIntOr("BaseX", 0), input.getIntOr("BaseY", 0), input.getIntOr("BaseZ", 0));
        hunting = input.getBooleanOr("Hunting", false);
        feeds = net.minecraft.util.Mth.clamp(input.getIntOr("HuntFeeds", 0), 0, FEEDS_PER_HUNT);
    }
}
