package com.witcheryport.ritual.rite;

import java.util.List;

import com.witcheryport.ritual.ActiveRitual;
import com.witcheryport.ritual.Rite;
import com.witcheryport.ritual.RitualStep;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;

/** Summons a creature in the middle of the circle, if the three layers of air above it are free enough. */
public class SummonCreatureRite implements Rite {
    /** 1 = should be free (one obstruction is tolerated), 2 = the centre column that must be free. */
    private static final int[][] PATTERN = {
            {0, 0, 1, 1, 1, 0, 0},
            {0, 1, 1, 1, 1, 1, 0},
            {1, 1, 1, 1, 1, 1, 1},
            {1, 1, 1, 2, 1, 1, 1},
            {1, 1, 1, 1, 1, 1, 1},
            {0, 1, 1, 1, 1, 1, 0},
            {0, 0, 1, 1, 1, 0, 0}};

    private final EntityType<? extends Mob> type;
    private final boolean requiresCoven;
    private final boolean tameToInitiator;

    public SummonCreatureRite(EntityType<? extends Mob> type) {
        this(type, false);
    }

    /** An imp is only called when at least one coven witch stands with the summoner. */
    public SummonCreatureRite(EntityType<? extends Mob> type, boolean requiresCoven) {
        this(type, requiresCoven, false);
    }

    /** A creature that can be tamed (the spectral familiar) can come already tamed to the one who started the ritual. */
    public SummonCreatureRite(EntityType<? extends Mob> type, boolean requiresCoven, boolean tameToInitiator) {
        this.type = type;
        this.requiresCoven = requiresCoven;
        this.tameToInitiator = tameToInitiator;
    }

    @Override
    public void addSteps(List<RitualStep> steps) {
        steps.add(new RitualStep(false) {
            @Override
            protected Result process(ServerLevel level, BlockPos pos, long ticks, ActiveRitual ritual) {
                if (ticks % 20 != 0) {
                    return Result.STARTING;
                }
                if (requiresCoven && ritual.covenSize() < 1) {
                    ritual.sendMessage(level, "witchery.rite.coventoosmall");
                    return Result.ABORTED_REFUND;
                }
                int obstructions = 0;
                BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
                for (int y = pos.getY() + 1; y <= pos.getY() + 3; y++) {
                    for (int z = 0; z < PATTERN.length; z++) {
                        for (int x = 0; x < PATTERN[z].length; x++) {
                            int wanted = PATTERN[z][x];
                            if (wanted != 0 && level.getBlockState(cursor.set(pos.getX() - 3 + x, y, pos.getZ() - 3 + z)).blocksMotion()) {
                                obstructions += wanted == 2 ? 100 : 1;
                            }
                        }
                    }
                }
                if (obstructions > 1) {
                    level.sendParticles(ParticleTypes.LARGE_SMOKE, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 20, 0.5, 0.5, 0.5, 0.02);
                    ritual.sendMessage(level, "witchery.rite.obstructedcircle");
                    return Result.ABORTED_REFUND;
                }
                Entity entity = type.create(level, EntitySpawnReason.MOB_SUMMONED);
                if (entity == null) {
                    return Result.ABORTED_REFUND;
                }
                entity.setPos(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5);
                if (entity instanceof Mob mob) {
                    mob.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), EntitySpawnReason.MOB_SUMMONED, null);
                }
                if (tameToInitiator && entity instanceof net.minecraft.world.entity.TamableAnimal tamable) {
                    net.minecraft.server.level.ServerPlayer initiator = ritual.getInitiatingPlayer(level);
                    if (initiator != null) {
                        tamable.setTame(true, false);
                        tamable.setOwner(initiator);
                    }
                }
                level.addFreshEntity(entity);
                level.sendParticles(ParticleTypes.PORTAL, entity.getX(), entity.getY() + 0.5, entity.getZ(), 40, 0.5, 1.0, 0.5, 0.1);
                level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1.0F, 1.0F);
                return Result.COMPLETED;
            }
        });
    }
}
