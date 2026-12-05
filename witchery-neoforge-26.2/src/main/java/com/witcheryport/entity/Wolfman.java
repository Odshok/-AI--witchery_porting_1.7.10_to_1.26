package com.witcheryport.entity;

import org.jspecify.annotations.Nullable;

import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.BreakDoorGoal;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * A wolfman: the beast a werevillager becomes on a full moon night. Ordinary weapons barely scratch it (one point of
 * damage a hit), silver weapons hurt 1.5 times, at most 15. It hunts players and villagers, is immune to poison, and
 * turns back into the villager it was when the moon wanes (unless wolfsbane keeps it a beast). An infectious wolfman
 * curses villagers it mauls below a quarter of their health. TODO: infecting players (player lycanthropy is not ported),
 * the sitting pose, armour layers.
 */
public class Wolfman extends Monster {
    public static final SoundEvent SAY = sound("mob.wolfman.say");
    public static final SoundEvent HOWL = sound("mob.wolfman.howl");
    private static final SoundEvent HIT = sound("mob.wolfman.hit");
    private static final SoundEvent DEATH = sound("mob.wolfman.death");

    private @Nullable CompoundTag former;
    private boolean infectious;

    public Wolfman(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 20;
        getNavigation().setCanOpenDoors(true);
        setPersistenceRequired();
    }

    private static SoundEvent sound(String name) {
        return SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(Witchery.MODID, name));
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 80.0).add(Attributes.MOVEMENT_SPEED, 0.4).add(Attributes.ATTACK_DAMAGE, 5.0)
                .add(Attributes.FOLLOW_RANGE, 40.0).add(Attributes.ARMOR, 10.0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new BreakDoorGoal(this, difficulty -> true));
        goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0, true));
        goalSelector.addGoal(7, new WaterAvoidingRandomStrollGoal(this, 1.0));
        goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 8.0F));
        goalSelector.addGoal(8, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Villager.class, 10, false, false, (target, level) -> !(target instanceof WerewolfVillager)));
    }

    public void setFormer(@Nullable CompoundTag former) {
        this.former = former;
    }

    public @Nullable CompoundTag getFormer() {
        return former;
    }

    public void setInfectious(boolean infectious) {
        this.infectious = infectious;
    }

    public boolean isInfectious() {
        return infectious;
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return super.hurtServer(level, source, amount);
        }
        float capped = Werewolves.isSilverDamage(source) ? Math.min(amount * 1.5F, 15.0F) : Math.min(amount, 1.0F);
        return super.hurtServer(level, source, capped);
    }

    @Override
    public boolean canBeAffected(MobEffectInstance effect) {
        return !effect.is(MobEffects.POISON) && super.canBeAffected(effect);
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (former != null && tickCount % 100 == 3 && !Werewolves.isFullMoon(level, position()) && !Werewolves.hasWolfsbane(this)) {
            turnBackIntoVillager(level, false);
        }
    }

    /** Back into the villager that was saved when it changed (a fresh villager when there is none). */
    public void turnBackIntoVillager(ServerLevel level, boolean cured) {
        EntityType<? extends Villager> type = cured ? net.minecraft.world.entity.EntityTypes.VILLAGER : WitcheryEntities.WEREVILLAGER.get();
        Villager villager = Werewolves.create(level, type, former, this, v -> {
            if (v instanceof WerewolfVillager were) {
                were.setInfectious(infectious);
            }
            v.setPersistenceRequired();
        });
        if (villager != null) {
            Werewolves.replace(level, this, villager);
        }
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        swing(InteractionHand.MAIN_HAND);
        boolean hit = super.doHurtTarget(level, target);
        if (hit && infectious && target instanceof Villager villager && !(target instanceof WerewolfVillager) && villager.isAlive()
                && villager.getHealth() < villager.getMaxHealth() * 0.25F) {
            curse(level, villager, false);
        }
        return hit;
    }

    /** Turns a villager into a werevillager. */
    public static @Nullable WerewolfVillager curse(ServerLevel level, Villager villager, boolean infectious) {
        WerewolfVillager were = Werewolves.create(level, WitcheryEntities.WEREVILLAGER.get(), Werewolves.save(level, villager), villager, w -> {
            w.setInfectious(infectious);
            w.setPersistenceRequired();
        });
        if (were != null) {
            Werewolves.replace(level, villager, were);
        }
        return were;
    }

    /** Turns a werevillager back into an ordinary villager. */
    public static @Nullable Villager cure(ServerLevel level, WerewolfVillager were) {
        Villager villager = Werewolves.create(level, net.minecraft.world.entity.EntityTypes.VILLAGER, Werewolves.save(level, were), were, v -> v.setPersistenceRequired());
        if (villager != null) {
            Werewolves.replace(level, were, villager);
        }
        return villager;
    }

    @Override
    public int getAmbientSoundInterval() {
        return super.getAmbientSoundInterval() * 4;
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return random.nextInt(20) == 0 ? HOWL : SAY;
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
    public boolean removeWhenFarAway(double distanceToClosestPlayer) {
        return false;
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean killedByPlayer) {
        super.dropCustomDeathLoot(level, source, killedByPlayer);
        spawnAtLocation(level, new ItemStack(Items.BONE, random.nextInt(3)));
        switch (random.nextInt(3)) {
            case 0 -> spawnAtLocation(level, new ItemStack(WitcheryItems.ALL.get("ingredient_silverdust").get(), random.nextInt(3) + 1));
            case 1 -> spawnAtLocation(level, new ItemStack(Items.BONE));
            default -> spawnAtLocation(level, new ItemStack(Items.LEATHER));
        }
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putBoolean("Infectious", infectious);
        if (former != null) {
            output.store("FormerVillager", CompoundTag.CODEC, former);
        }
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        infectious = input.getBooleanOr("Infectious", false);
        former = input.read("FormerVillager", CompoundTag.CODEC).orElse(null);
    }
}
