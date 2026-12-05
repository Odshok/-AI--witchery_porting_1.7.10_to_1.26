package com.witcheryport.ritual.rite;

import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.witcheryport.curse.Curses;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryComponents.BoundEntity;
import com.witcheryport.ritual.ActiveRitual;
import com.witcheryport.ritual.Rite;
import com.witcheryport.ritual.RitualStep;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/**
 * Lays a curse on (or lifts one from) the creature whose hair is in the taglock kit that was sacrificed. A bigger coven
 * makes a curse stronger (so does a cat familiar); lifting only works against a curse that is not stronger than the rite. A curse
 * alerts witch hunters and the victim's anti-voodoo poppets can turn it away (the ingredients are spent all the same).
 * TODO: protection by hunter clothes and area markers.
 */
public class CurseCreatureRite implements Rite {
    private final boolean curse;
    private final String curseType;
    private final int level;

    public CurseCreatureRite(boolean curse, String curseType, int level) {
        this.curse = curse;
        this.curseType = curseType;
        this.level = level;
    }

    @Override
    public void addSteps(List<RitualStep> steps) {
        steps.add(new RitualStep(false) {
            @Override
            protected Result process(ServerLevel level, BlockPos pos, long ticks, ActiveRitual ritual) {
                if (ticks % 20 != 0) {
                    return Result.STARTING;
                }
                int buff = ritual.covenSize() == 6 ? 2 : ritual.covenSize() >= 3 ? 1 : 0;
                net.minecraft.server.level.ServerPlayer master = ritual.getInitiatingPlayer(level);
                if (master != null && com.witcheryport.familiar.Familiar.hasCurseMastery(master)) {
                    buff++;
                }
                for (RitualStep.SacrificedItem sacrificed : ritual.sacrificedItems()) {
                    BoundEntity bound = sacrificed.stack().get(WitcheryComponents.BOUND_ENTITY.get());
                    if (bound == null) {
                        continue;
                    }
                    LivingEntity victim = com.witcheryport.item.Taglocks.find(level.getServer(), bound.id());
                    if (victim == null) {
                        ritual.sendMessage(level, "witchery.rite.victimnotfound");
                        return Result.ABORTED_REFUND;
                    }
                    int current = Curses.level(victim, curseType);
                    if (curse) {
                        com.witcheryport.entity.WitchHunter.blackMagicPerformed(master);
                        if ((curseType.equals("witcheryCursed") || curseType.equals("witcheryWakingNightmare"))
                                && com.witcheryport.poppet.Poppets.hunterCurseProtection(victim)) {
                            return Result.COMPLETED;
                        }
                        if (com.witcheryport.poppet.Poppets.voodooProtection(master, null, victim, voodooStrength(buff))) {
                            ritual.sendMessage(level, "witchery.rite.voodooprotectionactivated");
                            level.sendParticles(ParticleTypes.ENCHANT, pos.getX() + 0.5, pos.getY() + 0.1, pos.getZ() + 0.5, 16, 1.0, 1.0, 1.0, 0.1);
                            return Result.COMPLETED;
                        }
                        Curses.set(victim, curseType, Math.max(CurseCreatureRite.this.level + buff, current));
                    } else {
                        remove(level, victim, current, buff);
                    }
                    level.sendParticles(curse ? ParticleTypes.SMOKE : ParticleTypes.HAPPY_VILLAGER, victim.getX(), victim.getY() + 1.0, victim.getZ(), 20, 0.4, 0.8, 0.4, 0.02);
                    return Result.COMPLETED;
                }
                return Result.ABORTED_REFUND;
            }
        });
    }

    /** Anti-voodoo protections needed to turn the curse away: 3 once the coven or a cat makes it stronger, else 1 (legacy). */
    public static int voodooStrength(int buff) {
        return buff > 0 ? 3 : 1;
    }

    private void remove(ServerLevel world, LivingEntity victim, int current, int buff) {
        int newLevel = 0;
        if (current > 0) {
            int strength = level + buff;
            if (strength > current) {
                newLevel = world.getRandom().nextInt(20) == 0 ? current + 1 : 0;
            } else if (strength < current) {
                newLevel = world.getRandom().nextInt(4) == 0 ? 0 : current + 1;
            } else {
                newLevel = world.getRandom().nextInt(4) == 0 ? current + 1 : 0;
            }
        }
        Curses.set(victim, curseType, newLevel);
        if (newLevel == 0) {
            victim.removeEffect(MobEffects.POISON);
            victim.removeEffect(MobEffects.WEAKNESS);
            victim.removeEffect(MobEffects.BLINDNESS);
            victim.removeEffect(MobEffects.MINING_FATIGUE);
            victim.removeEffect(MobEffects.SLOWNESS);
        }
    }
}
