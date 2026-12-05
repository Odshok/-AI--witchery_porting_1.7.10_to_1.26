package com.witcheryport.entity;

import java.util.UUID;

import com.witcheryport.registry.WitcheryEffects;

import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * What Leonard and Lilith share: a fire immune demonic boss with a boss bar that rises at a quarter of its health and is
 * invulnerable for 7.5 seconds while it heals up, fights from a distance with fire and with heavy blows, and never
 * despawns. Each subclass provides its ranged spell selection.
 */
public abstract class HellBoss extends Monster implements RangedAttackMob {
    private final ServerBossEvent bossEvent;
    protected int invulnerableTicks;
    protected int lifetime;

    protected HellBoss(EntityType<? extends Monster> type, Level level, BossEvent.BossBarColor color) {
        super(type, level);
        this.bossEvent = new ServerBossEvent(UUID.randomUUID(), getDisplayName(), color, BossEvent.BossBarOverlay.PROGRESS);
        setPersistenceRequired();
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new FloatGoal(this));
        goalSelector.addGoal(2, new RangedAttackGoal(this, 1.0, 20, 60, 30.0F));
        goalSelector.addGoal(3, new WaterAvoidingRandomStrollGoal(this, 1.0));
        goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 6.0F));
        goalSelector.addGoal(5, new RandomLookAroundGoal(this));
        targetSelector.addGoal(1, new HurtByTargetGoal(this));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    }

    @Override
    public boolean fireImmune() {
        return true;
    }

    /** The boss starts the fight at a quarter of its health and is untouchable while it recovers. */
    public void startInvulnerability() {
        invulnerableTicks = 150;
        setHealth(getMaxHealth() / 4.0F);
    }

    public boolean isInvulnerableStart() {
        return invulnerableTicks > 0;
    }

    protected static Holder<MobEffect> effect(String name) {
        return WitcheryEffects.ALL.get(name);
    }

    /** The boss's own behaviour once the opening phase is over. */
    protected abstract void bossTick(ServerLevel level);

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        bossEvent.setProgress(getHealth() / getMaxHealth());
        if (invulnerableTicks > 0) {
            invulnerableTicks--;
            if (invulnerableTicks == 0) {
                level.levelEvent(1013, blockPosition(), 0);
            }
            if (tickCount % 10 == 0) {
                heal(getMaxHealth() * 0.75F / 15.0F);
            }
            return;
        }
        lifetime++;
        bossTick(level);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        if (invulnerableTicks > 0 && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return false;
        }
        return super.hurtServer(level, source, amount);
    }

    @Override
    public boolean doHurtTarget(ServerLevel level, Entity target) {
        swing(InteractionHand.MAIN_HAND);
        boolean hit = target.hurtServer(level, level.damageSources().mobAttack(this), 7 + random.nextInt(15));
        if (hit) {
            target.setDeltaMovement(target.getDeltaMovement().add(0.0, 0.4, 0.0));
            target.hurtMarked = true;
        }
        playSound(SoundEvents.IRON_GOLEM_ATTACK, 1.0F, 1.0F);
        return hit;
    }

    @Override
    public void performRangedAttack(LivingEntity target, float power) {
        if (level() instanceof ServerLevel level && target.isAlive() && random.nextBoolean()) {
            swing(InteractionHand.MAIN_HAND);
            level.levelEvent(1016, blockPosition(), 0);
            castRangedSpell(level, target, power);
        }
    }

    protected abstract void castRangedSpell(ServerLevel level, LivingEntity target, float power);

    @Override
    public float getLightLevelDependentMagicValue() {
        return 1.0F;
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

    protected void hideBossBar() {
        bossEvent.removeAllPlayers();
        bossEvent.setVisible(false);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("Invul", invulnerableTicks);
        output.putInt("Lifetime", lifetime);
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        invulnerableTicks = input.getIntOr("Invul", 0);
        lifetime = input.getIntOr("Lifetime", 0);
    }
}
