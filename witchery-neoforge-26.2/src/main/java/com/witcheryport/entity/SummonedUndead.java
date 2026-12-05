package com.witcheryport.entity;

import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * Base of the ghosts a witch can raise: remembers its summoner, can be given a time to live (it vanishes when that
 * runs out, or when it has lost its target), takes at most 15 damage per hit and now and then leaves spectral dust.
 */
public abstract class SummonedUndead extends Monster {
    private int timeToLive = -1;
    private @Nullable UUID summoner;

    protected SummonedUndead(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    public void setTimeToLive(int ticks) {
        timeToLive = ticks;
    }

    public boolean isTemp() {
        return timeToLive != -1;
    }

    public void setSummoner(@Nullable UUID summoner) {
        this.summoner = summoner;
        setPersistenceRequired();
    }

    public @Nullable UUID getSummoner() {
        return summoner;
    }

    /** Damage that ignores armour, as the legacy touch of death does (magic damage). */
    public static boolean touchOfDeath(Entity victim, LivingEntity attacker, float damage) {
        if (victim.level() instanceof ServerLevel level) {
            return victim.hurtServer(level, level.damageSources().indirectMagic(attacker, attacker), damage);
        }
        return false;
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (timeToLive != -1 && (--timeToLive == 0 || getTarget() == null || !getTarget().isAlive())) {
            level.sendParticles(ParticleTypes.POOF, getX(), getY() + 1.0, getZ(), 12, 0.3, 0.5, 0.3, 0.02);
            discard();
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        return super.hurtServer(level, source, Math.min(damage, 15.0F));
    }

    @Override
    protected void dropCustomDeathLoot(ServerLevel level, DamageSource source, boolean killedByPlayer) {
        super.dropCustomDeathLoot(level, source, killedByPlayer);
        if (!isTemp() && random.nextInt(3) == 0) {
            spawnAtLocation(level, new ItemStack(WitcheryItems.ALL.get("ingredient_spectraldust").get()));
        }
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("SuicideIn", timeToLive);
        if (summoner != null) {
            output.putString("Summoner", summoner.toString());
        }
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        timeToLive = input.getIntOr("SuicideIn", -1);
        String stored = input.getStringOr("Summoner", "");
        summoner = stored.isEmpty() ? null : UUID.fromString(stored);
    }
}
