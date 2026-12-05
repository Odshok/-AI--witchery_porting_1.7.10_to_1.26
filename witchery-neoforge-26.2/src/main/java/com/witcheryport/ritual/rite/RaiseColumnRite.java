package com.witcheryport.ritual.rite;

import java.util.List;

import com.witcheryport.block.entity.CircleBlockEntity;
import com.witcheryport.ritual.ActiveRitual;
import com.witcheryport.ritual.Rite;
import com.witcheryport.ritual.RitualStep;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * Pushes a disc of the ground and everything on it up by one block every quarter second, {@code height} times, leaving
 * a pillar of earth. Blocks that cannot move (bedrock) are left in place; block entities move with their block.
 */
public class RaiseColumnRite implements Rite {
    private final int radius;
    private final int height;

    public RaiseColumnRite(int radius, int height) {
        this.radius = radius;
        this.height = height;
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
                if (ticks % 5 != 0) {
                    return Result.STARTING;
                }
                if (++stage == 1) {
                    level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1.0F, 1.0F);
                    level.sendParticles(ParticleTypes.PORTAL, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 40, 1.0, 1.0, 1.0, 0.1);
                }
                int effectiveRadius = radius + ritual.covenSize() * 2;
                int airSpace = radius * 2;
                for (int y = pos.getY() + airSpace; y >= pos.getY() - height; y--) {
                    drawFilledCircle(level, pos.getX(), y, pos.getZ(), effectiveRadius, y == pos.getY() - 1);
                }
                AABB bounds = new AABB(pos.getX() - effectiveRadius, pos.getY(), pos.getZ() - effectiveRadius, pos.getX() + effectiveRadius + 1,
                        pos.getY() + airSpace, pos.getZ() + effectiveRadius + 1);
                for (Entity entity : level.getEntitiesOfClass(Entity.class, bounds)) {
                    double dx = entity.getX() - (pos.getX() + 0.5);
                    double dz = entity.getZ() - (pos.getZ() + 0.5);
                    if (dx * dx + dz * dz <= (double) effectiveRadius * effectiveRadius) {
                        if (entity instanceof LivingEntity) {
                            entity.teleportTo(entity.getX(), entity.getY() + 1.0, entity.getZ());
                        } else {
                            entity.setPos(entity.getX(), entity.getY() + 1.0, entity.getZ());
                        }
                    }
                }
                return stage < height - 1 ? Result.UPKEEP : Result.COMPLETED;
            }

            private void drawFilledCircle(ServerLevel level, int x0, int y, int z0, int circleRadius, boolean topLayer) {
                int x = circleRadius;
                int z = 0;
                int radiusError = 1 - circleRadius;
                while (x >= z) {
                    drawLine(level, -x + x0, x + x0, y, z + z0, topLayer, circleRadius, z0);
                    drawLine(level, -z + x0, z + x0, y, x + z0, topLayer, circleRadius, z0);
                    drawLine(level, -x + x0, x + x0, y, -z + z0, topLayer, circleRadius, z0);
                    drawLine(level, -z + x0, z + x0, y, -x + z0, topLayer, circleRadius, z0);
                    z++;
                    if (radiusError < 0) {
                        radiusError += 2 * z + 1;
                    } else {
                        x--;
                        radiusError += 2 * (z - x + 1);
                    }
                }
            }

            private void drawLine(ServerLevel level, int x1, int x2, int y, int z, boolean topLayer, int circleRadius, int midZ) {
                BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
                for (int x = x1; x <= x2; x++) {
                    BlockState block = level.getBlockState(cursor.set(x, y, z));
                    if (block.isAir() || isImmovable(level, new BlockPos(x, y, z)) || isImmovable(level, new BlockPos(x, y + 1, z))
                            || isImmovable(level, new BlockPos(x, y - 1, z))) {
                        continue;
                    }
                    boolean edgeZ = midZ + circleRadius == z || midZ - circleRadius == z;
                    // the rim of the pillar is ragged: now and then a rim block stays behind
                    if (topLayer || !edgeZ && x != x1 && x != x2 || level.getRandom().nextInt(7) != 0) {
                        moveUp(level, new BlockPos(x, y, z), block);
                    }
                }
            }

            /** Moves a block one up, taking its block entity (chest contents, a ritual circle...) along. */
            private void moveUp(ServerLevel level, BlockPos from, BlockState state) {
                BlockPos to = from.above();
                BlockEntity entity = level.getBlockEntity(from);
                CompoundTag saved = entity == null ? null : entity.saveWithFullMetadata(level.registryAccess());
                level.removeBlockEntity(from);
                // flag 16: no neighbour shape updates, so decals (glyphs, the circle) are not knocked off while the ground under them moves
                level.setBlock(to, state, 18);
                if (saved != null) {
                    BlockEntity moved = BlockEntity.loadStatic(to, state, saved, level.registryAccess());
                    if (moved != null) {
                        level.setBlockEntity(moved);
                        if (entity instanceof CircleBlockEntity oldCircle && moved instanceof CircleBlockEntity newCircle) {
                            newCircle.adoptRituals(oldCircle);
                        }
                    }
                }
                level.setBlock(from, Blocks.AIR.defaultBlockState(), 18);
            }

            private boolean isImmovable(ServerLevel level, BlockPos pos) {
                BlockState state = level.getBlockState(pos);
                return !state.isAir() && state.getDestroySpeed(level, pos) < 0;
            }
        });
    }
}
