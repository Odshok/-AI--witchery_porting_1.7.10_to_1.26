package com.witcheryport.ritual.rite;

import java.util.List;

import com.witcheryport.ritual.ActiveRitual;
import com.witcheryport.ritual.Rite;
import com.witcheryport.ritual.RitualStep;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.saveddata.WeatherData;

/** Calls lightning around the circle (or around a bound waystone) and, part way through, a thunderstorm. */
public class StormRite implements Rite {
    private final int minRadius;
    private final int maxRadius;
    private final int bolts;

    public StormRite(int minRadius, int maxRadius, int bolts) {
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
                stage++;
                switch (stage) {
                    case 1, 2 -> bolt(level, pos);
                    case 3 -> {
                        bolt(level, pos);
                        bolt(level, pos);
                    }
                    case 4 -> {
                        if (!level.isThundering()) {
                            WeatherData weather = level.getWeatherData();
                            int duration = (300 + level.getRandom().nextInt(600)) * 20;
                            weather.setClearWeatherTime(0);
                            weather.setRainTime(duration);
                            weather.setThunderTime(duration);
                            weather.setRaining(true);
                            weather.setThundering(true);
                        }
                        bolt(level, pos);
                    }
                    default -> {
                        int extra = level.getRandom().nextInt(4);
                        for (int i = 0; i < extra; i++) {
                            bolt(level, pos);
                            if (i > 0) {
                                stage++;
                            }
                        }
                    }
                }
                return stage < bolts ? Result.STARTING : Result.COMPLETED;
            }

            private void bolt(ServerLevel level, BlockPos pos) {
                int active = maxRadius - minRadius;
                int ax = level.getRandom().nextInt(active * 2 + 1);
                if (ax > active) {
                    ax += minRadius * 2;
                }
                int az = level.getRandom().nextInt(active * 2 + 1);
                if (az > active) {
                    az += minRadius * 2;
                }
                int x = pos.getX() - maxRadius + ax;
                int z = pos.getZ() - maxRadius + az;
                LightningBolt lightning = EntityTypes.LIGHTNING_BOLT.create(level, EntitySpawnReason.TRIGGERED);
                if (lightning != null) {
                    lightning.setPos(x + 0.5, pos.getY(), z + 0.5);
                    level.addFreshEntity(lightning);
                }
            }
        });
    }
}
