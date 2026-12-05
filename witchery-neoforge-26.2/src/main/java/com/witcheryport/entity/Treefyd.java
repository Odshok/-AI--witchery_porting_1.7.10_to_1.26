package com.witcheryport.entity;

import java.util.UUID;

import com.witcheryport.Witchery;
import com.witcheryport.familiar.Familiar;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import org.jspecify.annotations.Nullable;

/**
 * A treefyd: a walking guard plant. It attacks every living thing near it except its owner, other plant guardians,
 * flyers, fish and familiars, and its bite blinds players for five seconds. Feed it a treefyd seed to grow a new one with
 * the same owner, a creeper heart for 100 health, a demon heart for 150. Drops a dandelion and rarely a seed. TODO: the
 * list of friends (taglock kit), the boline sentinel mode, planting it from a plant block.
 */
public class Treefyd extends PathfinderMob {
    private static final SoundEvent SAY = SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(Witchery.MODID, "mob.treefyd.treefyd_say"));

    private @Nullable UUID owner;

    public Treefyd(EntityType<? extends PathfinderMob> type, Level level) {
        super(type, level);
        this.xpReward = 5;
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 50.0).add(Attributes.MOVEMENT_SPEED, 0.25).add(Attributes.ATTACK_DAMAGE, 3.0)
                .add(Attributes.FOLLOW_RANGE, 16.0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new FloatGoal(this));
        goalSelector.addGoal(4, new MeleeAttackGoal(this, 1.0, false));
        goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8));
        goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(6, new RandomLookAroundGoal(this));
        targetSelector.addGoal(2, new HurtByTargetGoal(this));
        targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, LivingEntity.class, 0, false, true, (target, level) -> isEnemy(target)));
    }

    public void setOwner(UUID uuid) {
        owner = uuid;
    }

    public @Nullable UUID getOwner() {
        return owner;
    }

    private boolean isEnemy(LivingEntity entity) {
        if (entity instanceof Treefyd || entity instanceof HornedHuntsman || entity instanceof Ent || entity instanceof Ghast || entity instanceof Phantom
                || isWaterOrAmbient(entity.getType().getCategory()) || entity instanceof CovenWitch || Familiar.isFamiliar(entity)) {
            return false;
        }
        return !entity.getUUID().equals(owner);
    }

    private static boolean isWaterOrAmbient(MobCategory category) {
        return category == MobCategory.AMBIENT || category == MobCategory.WATER_CREATURE || category == MobCategory.UNDERGROUND_WATER_CREATURE
                || category == MobCategory.WATER_AMBIENT;
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        if (target instanceof Player player && !player.hasEffect(MobEffects.BLINDNESS)) {
            player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 100, 0));
        }
        return super.doHurtTarget(level, target);
    }

    @Override
    public int getMaxFallDistance() {
        return getTarget() == null ? 3 : 3 + (int) (getHealth() - 1.0F);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!(level() instanceof ServerLevel level)) {
            return stack.isEmpty() ? InteractionResult.PASS : InteractionResult.SUCCESS;
        }
        if (stack.is(WitcheryItems.ALL.get("ingredient_seedstreefyd").get())) {
            Treefyd young = WitcheryEntities.TREEFYD.get().create(level, EntitySpawnReason.MOB_SUMMONED);
            if (young != null) {
                young.snapTo(getX() + 0.5, getY(), getZ() + 0.5, 0.0F, 0.0F);
                young.setOwner(player.getUUID());
                level.addFreshEntity(young);
                level.sendParticles(ParticleTypes.ITEM_SLIME, getX(), getY() + 1.0, getZ(), 15, 0.4, 0.5, 0.4, 0.05);
                playSound(SoundEvents.SILVERFISH_DEATH, 1.0F, 1.0F);
            }
            stack.consume(1, player);
            return InteractionResult.SUCCESS;
        }
        if (stack.is(WitcheryItems.ALL.get("ingredient_creeperheart").get())) {
            upgrade(level, 100.0, 4.0, ParticleTypes.ITEM_SLIME);
            stack.consume(1, player);
            return InteractionResult.SUCCESS;
        }
        if (stack.is(WitcheryItems.ALL.get("ingredient_demonheart").get())) {
            upgrade(level, 150.0, 5.0, ParticleTypes.FLAME);
            stack.consume(1, player);
            return InteractionResult.SUCCESS;
        }
        return super.mobInteract(player, hand);
    }

    private void upgrade(ServerLevel level, double health, double attack, net.minecraft.core.particles.SimpleParticleType particle) {
        getAttribute(Attributes.MAX_HEALTH).setBaseValue(health);
        setHealth((float) health);
        getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(attack);
        level.sendParticles(particle, getX(), getY() + 1.0, getZ(), 15, 0.4, 0.5, 0.4, 0.05);
    }

    @Override
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    public int getAmbientSoundInterval() {
        return super.getAmbientSoundInterval() * 2;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SAY;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource source) {
        return SoundEvents.SILVERFISH_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.CREEPER_DEATH;
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean killedByPlayer) {
        super.dropCustomDeathLoot(level, source, killedByPlayer);
        spawnAtLocation(level, new ItemStack(Items.DANDELION));
        if (random.nextInt(40) == 0) {
            spawnAtLocation(level, new ItemStack(WitcheryItems.ALL.get("ingredient_seedstreefyd").get()));
        }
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
