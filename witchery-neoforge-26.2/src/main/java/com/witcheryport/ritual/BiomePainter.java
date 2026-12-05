package com.witcheryport.ritual;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Turns the land around a spot into another biome (the climate change rite and the shifting seasons brew) and sends the
 * changed chunks to the players. Biomes are stored per 4x4x4 cell in 26.2, so the circle is drawn in cells: a cell changes
 * when its middle is within the radius, and the cell of the centre always changes (the legacy changed single columns).
 * Only loaded chunks change; a cell changes from the bottom of the world to the top, as legacy biomes had no height.
 */
public final class BiomePainter {
    private BiomePainter() {
    }

    /**
     * Paints a circle of {@code radius} blocks around {@code centre}. With {@code clearSnow} a biome without rain or snow also
     * melts the snow layers on top of the circle (legacy BrewActionBiomeChange). Returns how many chunks changed.
     */
    @SuppressWarnings("unchecked")
    public static int paint(ServerLevel level, BlockPos centre, int radius, Holder<Biome> biome, boolean clearSnow) {
        List<ChunkAccess> changed = new ArrayList<>();
        int centreCellX = centre.getX() >> 2;
        int centreCellZ = centre.getZ() >> 2;
        for (int cx = (centre.getX() - radius) >> 4; cx <= (centre.getX() + radius) >> 4; cx++) {
            for (int cz = (centre.getZ() - radius) >> 4; cz <= (centre.getZ() + radius) >> 4; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) {
                    continue;
                }
                boolean touched = false;
                for (int x = 0; x < 4; x++) {
                    for (int z = 0; z < 4; z++) {
                        int cellX = (cx << 2) + x;
                        int cellZ = (cz << 2) + z;
                        double dx = (cellX << 2) + 2 - centre.getX();
                        double dz = (cellZ << 2) + 2 - centre.getZ();
                        boolean inside = dx * dx + dz * dz <= (double) radius * radius || cellX == centreCellX && cellZ == centreCellZ;
                        if (!inside) {
                            continue;
                        }
                        for (LevelChunkSection section : chunk.getSections()) {
                            for (int y = 0; y < 4; y++) {
                                ((PalettedContainer<Holder<Biome>>) section.getBiomes()).getAndSetUnchecked(x, y, z, biome);
                            }
                        }
                        touched = true;
                    }
                }
                if (touched) {
                    chunk.markUnsaved();
                    changed.add(chunk);
                }
            }
        }
        if (!changed.isEmpty()) {
            level.getChunkSource().chunkMap.resendBiomesForChunks(changed);
        }
        if (clearSnow && !biome.value().getModifiedClimateSettings().hasPrecipitation()) {
            meltSnow(level, centre, radius);
        }
        return changed.size();
    }

    private static void meltSnow(ServerLevel level, BlockPos centre, int radius) {
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (dx * dx + dz * dz > radius * radius) {
                    continue;
                }
                int x = centre.getX() + dx;
                int z = centre.getZ() + dz;
                if (level.getChunkSource().getChunkNow(x >> 4, z >> 4) == null) {
                    continue;
                }
                BlockPos top = new BlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1, z);
                if (level.getBlockState(top).is(Blocks.SNOW)) {
                    level.removeBlock(top, false);
                }
            }
        }
    }
}
