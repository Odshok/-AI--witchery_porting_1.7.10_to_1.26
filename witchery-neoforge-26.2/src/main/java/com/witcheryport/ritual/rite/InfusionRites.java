package com.witcheryport.ritual.rite;

import java.util.List;

import com.witcheryport.infusion.Infusions;
import com.witcheryport.power.PowerSources;
import com.witcheryport.ritual.ActiveRitual;
import com.witcheryport.ritual.Rite;
import com.witcheryport.ritual.RitualStep;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;

/** Rites that give players an infusion or top it up. */
public final class InfusionRites {
    private InfusionRites() {
    }

    /**
     * Infuses every player standing within the radius: the body is overwhelmed (a hundred points of damage, so a player
     * at full health does not survive without protection), and a survivor is left with a full infusion of this kind.
     */
    public static class InfusePlayers implements Rite {
        private final int infusionId;
        private final int charges;
        private final int radius;

        public InfusePlayers(int infusionId, int charges, int radius) {
            this.infusionId = infusionId;
            this.charges = charges;
            this.radius = radius;
        }

        @Override
        public void addSteps(List<RitualStep> steps) {
            steps.add(new RitualStep(false) {
                @Override
                protected Result process(ServerLevel level, BlockPos pos, long ticks, ActiveRitual ritual) {
                    if (ticks % 20 != 0) {
                        return Result.STARTING;
                    }
                    for (Player player : playersNear(level, pos, radius)) {
                        player.hurtServer(level, level.damageSources().magic(), 100.0F);
                        if (player.getHealth() > 0.1F) {
                            Infusions.infuse(player, infusionId, charges);
                        }
                    }
                    level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 1, 0, 0, 0, 0);
                    level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1.0F, 1.0F);
                    return Result.COMPLETED;
                }
            });
        }
    }

    /**
     * Tops up the infusion of players near the circle every second, drawing power from the nearest altar for each pass;
     * ends when the power runs dry (or after {@code secondsToLive} seconds when that is above zero).
     */
    public static class RechargeInfusion implements Rite {
        private final int charges;
        private final int radius;
        private final float upkeepPowerCost;
        private final int secondsToLive;

        public RechargeInfusion(int charges, int radius, float upkeepPowerCost, int secondsToLive) {
            this.charges = charges;
            this.radius = radius;
            this.upkeepPowerCost = upkeepPowerCost;
            this.secondsToLive = secondsToLive;
        }

        @Override
        public void addSteps(List<RitualStep> steps) {
            steps.add(new RitualStep(false) {
                private int seconds;

                @Override
                protected Result process(ServerLevel level, BlockPos pos, long ticks, ActiveRitual ritual) {
                    if (ticks % 20 != 0) {
                        return Result.STARTING;
                    }
                    if (upkeepPowerCost > 0.0F && !PowerSources.consume(level, circle, upkeepPowerCost)) {
                        return Result.ABORTED;
                    }
                    if (secondsToLive > 0 && ++seconds >= secondsToLive) {
                        return Result.COMPLETED;
                    }
                    for (Player player : playersNear(level, pos, radius)) {
                        if (Infusions.recharge(player, charges)) {
                            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, player.getX(), player.getY() + 1.0, player.getZ(), 8, 0.4, 0.6, 0.4, 0.05);
                        }
                    }
                    return Result.UPKEEP;
                }
            });
        }
    }

    private static List<Player> playersNear(ServerLevel level, BlockPos pos, int radius) {
        AABB bounds = new AABB(pos.getX() - radius, pos.getY(), pos.getZ() - radius, pos.getX() + radius + 1, pos.getY() + 1, pos.getZ() + radius + 1);
        double cx = pos.getX() + 0.5;
        double cz = pos.getZ() + 0.5;
        return level.getEntitiesOfClass(Player.class, bounds).stream()
                .filter(p -> Math.hypot(p.getX() - cx, p.getZ() - cz) <= radius)
                .toList();
    }
}
