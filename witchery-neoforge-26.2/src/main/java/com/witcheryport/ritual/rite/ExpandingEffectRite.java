package com.witcheryport.ritual.rite;

import java.util.List;

import org.jspecify.annotations.Nullable;

import com.witcheryport.ritual.ActiveRitual;
import com.witcheryport.ritual.Rite;
import com.witcheryport.ritual.RitualStep;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/**
 * A rite whose effect spreads outwards from the circle, one ring every quarter second, up to a maximum radius. Each
 * ring first gets a radius action (for entities) and then a block action for the surface block in every column of
 * the ring (a few blocks up or down to follow the terrain). Ported from the legacy {@code RiteExpandingEffect}.
 */
public abstract class ExpandingEffectRite implements Rite {
    private static final int MAX_STAGES = 250;
    /** the first ring has this radius plus one */
    private static final int START_RADIUS = 3;

    protected final int maxRadius;
    protected final int height;
    protected final boolean curse;

    protected ExpandingEffectRite(int maxRadius, int height, boolean curse) {
        this.maxRadius = maxRadius;
        this.height = height;
        this.curse = curse;
    }

    /** Called for the surface block found in a column of the ring. */
    protected abstract void doBlockAction(ServerLevel level, BlockPos pos, int currentRadius, @Nullable ServerPlayer player);

    /** Called once per ring, centred on the circle. Returning false aborts the ritual. */
    protected abstract boolean doRadiusAction(ServerLevel level, BlockPos centre, int radius, @Nullable ServerPlayer player);

    @Override
    public void addSteps(List<RitualStep> steps) {
        steps.add(new Expansion());
    }

    private final class Expansion extends RitualStep {
        private int stage;
        private boolean activated;

        Expansion() {
            super(true);
        }

        @Override
        public int getCurrentStage() {
            return stage;
        }

        @Override
        protected Result process(ServerLevel level, BlockPos pos, long ticks, ActiveRitual ritual) {
            if (!activated) {
                if (ticks % 20 != 0) {
                    return Result.STARTING;
                }
                activated = true;
                level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1.0F, 1.0F);
            }
            if (ticks % 5 != 0) {
                return Result.UPKEEP;
            }
            stage++;
            float maxRadiusForCoven = maxRadius + 2 * ritual.covenSize();
            ServerPlayer player = ritual.getInitiatingPlayer(level);
            int currentRadius = stage + START_RADIUS;
            if (currentRadius <= maxRadiusForCoven && !applyRing(level, pos, currentRadius, player)) {
                return Result.ABORTED;
            }
            return stage <= MAX_STAGES && currentRadius < maxRadiusForCoven ? Result.UPKEEP : Result.COMPLETED;
        }

        /** Midpoint circle: every pixel of the ring outline gets {@link #drawColumn}. */
        private boolean applyRing(ServerLevel level, BlockPos centre, int radius, @Nullable ServerPlayer player) {
            if (!doRadiusAction(level, centre, radius, player)) {
                return false;
            }
            int x = radius;
            int z = 0;
            int radiusError = 1 - radius;
            while (x >= z) {
                drawColumn(level, centre.getX() + x, centre.getZ() + z, centre.getY(), radius, player);
                drawColumn(level, centre.getX() + z, centre.getZ() + x, centre.getY(), radius, player);
                drawColumn(level, centre.getX() - x, centre.getZ() + z, centre.getY(), radius, player);
                drawColumn(level, centre.getX() - z, centre.getZ() + x, centre.getY(), radius, player);
                drawColumn(level, centre.getX() - x, centre.getZ() - z, centre.getY(), radius, player);
                drawColumn(level, centre.getX() - z, centre.getZ() - x, centre.getY(), radius, player);
                drawColumn(level, centre.getX() + x, centre.getZ() - z, centre.getY(), radius, player);
                drawColumn(level, centre.getX() + z, centre.getZ() - x, centre.getY(), radius, player);
                z++;
                if (radiusError < 0) {
                    radiusError += 2 * z + 1;
                } else {
                    x--;
                    radiusError += 2 * (z - x + 1);
                }
            }
            return true;
        }

        /** Finds the surface in this column near the circle height (searching up, then down) and acts on it. */
        private void drawColumn(ServerLevel level, int x, int z, int y, int radius, @Nullable ServerPlayer player) {
            BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
            for (int i = 0; i < height; i++) {
                if (!level.getBlockState(cursor.set(x, y + i, z)).isAir() && level.getBlockState(cursor.set(x, y + i + 1, z)).isAir()) {
                    act(level, new BlockPos(x, y + i, z), radius, player);
                    return;
                }
                if (i > 0 && !level.getBlockState(cursor.set(x, y - i, z)).isAir() && level.getBlockState(cursor.set(x, y - i + 1, z)).isAir()) {
                    act(level, new BlockPos(x, y - i, z), radius, player);
                    return;
                }
            }
        }

        private void act(ServerLevel level, BlockPos surface, int radius, @Nullable ServerPlayer player) {
            level.sendParticles(curse ? ParticleTypes.SMOKE : ParticleTypes.WITCH, surface.getX() + 0.5, surface.getY() + 1.1, surface.getZ() + 0.5, 1, 0.2, 0.1, 0.2, 0.0);
            doBlockAction(level, surface, radius, player);
        }
    }
}
