package com.witcheryport.ritual.rite;

import java.util.List;

import com.witcheryport.entity.Toad;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.ritual.ActiveRitual;
import com.witcheryport.ritual.Rite;
import com.witcheryport.ritual.RitualStep;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.WeatherData;

/**
 * A rain of toads: four bolts of lightning (the fourth brings a storm), then for about a minute and a half poisonous
 * toads fall from the sky in a ring between {@code minRadius} and {@code maxRadius} blocks and burst after 1.5 seconds.
 * Needs at least one coven witch at the circle.
 */
public class RainOfToadsRite implements Rite {
    private final int minRadius;
    private final int maxRadius;
    private final int bolts;

    public RainOfToadsRite(int minRadius, int maxRadius, int bolts) {
        this.minRadius = minRadius;
        this.maxRadius = maxRadius;
        this.bolts = bolts;
    }

    @Override
    public void addSteps(List<RitualStep> steps) {
        steps.add(new RitualStep(true) {
            private int stage;

            @Override
            public int getCurrentStage() {
                return stage;
            }

            @Override
            protected Result process(ServerLevel level, BlockPos pos, long ticks, ActiveRitual ritual) {
                if (ticks % 30 != 0) {
                    return Result.STARTING;
                }
                if (ritual.covenSize() < 1) {
                    ritual.sendMessage(level, "witchery.rite.coventoosmall");
                    return Result.ABORTED_REFUND;
                }
                stage++;
                if (stage <= 4) {
                    if (stage == 4 && !level.isRaining()) {
                        WeatherData weather = level.getWeatherData();
                        int duration = (300 + level.getRandom().nextInt(600)) * 20;
                        weather.setClearWeatherTime(0);
                        weather.setRainTime(duration);
                        weather.setThunderTime(duration);
                        weather.setRaining(true);
                    }
                    bolt(level, pos);
                    return Result.STARTING;
                }
                int count = level.getRandom().nextInt(bolts) + 8;
                for (int i = 0; i < count; i++) {
                    int x = pos.getX() + offset(level);
                    int z = pos.getZ() + offset(level);
                    int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                    Toad toad = WitcheryEntities.TOAD.get().create(level, EntitySpawnReason.MOB_SUMMONED);
                    if (toad != null) {
                        toad.setPos(x + 0.5, y + 8 + level.getRandom().nextInt(7), z + 0.5);
                        toad.setTimeToLive(30, true);
                        level.addFreshEntity(toad);
                    }
                }
                return stage < 200 ? Result.UPKEEP : Result.COMPLETED;
            }
        });
    }

    /** A random offset between {@code minRadius} and {@code maxRadius} blocks, either side. */
    private int offset(ServerLevel level) {
        int distance = minRadius + level.getRandom().nextInt(maxRadius - minRadius + 1);
        return level.getRandom().nextBoolean() ? distance : -distance;
    }

    private void bolt(ServerLevel level, BlockPos pos) {
        LightningBolt lightning = EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.TRIGGERED);
        if (lightning != null) {
            lightning.setPos(pos.getX() + offset(level) + 0.5, pos.getY(), pos.getZ() + offset(level) + 0.5);
            level.addFreshEntity(lightning);
        }
    }
}
