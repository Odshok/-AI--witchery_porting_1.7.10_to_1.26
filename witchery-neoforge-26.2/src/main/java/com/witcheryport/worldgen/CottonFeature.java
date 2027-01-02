package com.witcheryport.worldgen;

import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryDimensions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.neoforged.neoforge.common.Tags;

/**
 * Creates small, sparse patches in newly decorated Spirit World chunks.
 * A height lottery keeps the initial source much rarer than the chance of attempting a patch.
 * No shared random state, neighbour-chunk writes, retrogen or replacement of existing blocks.
 */
public final class CottonFeature extends Feature<NoneFeatureConfiguration> {
    public CottonFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    static boolean allowedBiome(Holder<Biome> biome) {
        // Jungle is intentionally allowed even though it is excluded for independent structures.
        return biome.is(BiomeTags.IS_JUNGLE) || biome.is(Tags.Biomes.IS_JUNGLE)
                || (!biome.is(BiomeTags.IS_OCEAN) && !biome.is(Tags.Biomes.IS_OCEAN)
                && !biome.is(BiomeTags.IS_RIVER) && !biome.is(Tags.Biomes.IS_RIVER)
                && !biome.is(BiomeTags.IS_BEACH) && !biome.is(Tags.Biomes.IS_BEACH)
                && !biome.is(BiomeTags.IS_MOUNTAIN) && !biome.is(Tags.Biomes.IS_MOUNTAIN)
                && !biome.is(Tags.Biomes.IS_SWAMP) && !biome.is(Biomes.SWAMP) && !biome.is(Biomes.MANGROVE_SWAMP));
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        var level = context.level();
        if (!level.getLevel().dimension().equals(WitcheryDimensions.SPIRIT_WORLD)) return false;
        var random = context.random();
        if (random.nextInt(4) == 0) return false;
        var chunk = ChunkPos.containing(context.origin());
        int cx = chunk.getMinBlockX() + random.nextInt(16);
        int cz = chunk.getMinBlockZ() + random.nextInt(16);
        int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, cx, cz);
        if (!allowedBiome(level.getBiome(new BlockPos(cx, surface, cz)))) return false;
        // Adapt the old random-height attempt to modern negative Y: a 96-block window
        // around the surface avoids changing its effective rarity with world height.
        int altitude = surface - 64 + random.nextInt(96);
        var cotton = WitcheryBlocks.ALL.get("somniancotton").get().defaultBlockState();
        boolean placed = false;
        for (int i = 0; i < 32; i++) {
            int x = cx + random.nextInt(6) - random.nextInt(6);
            int z = cz + random.nextInt(6) - random.nextInt(6);
            if (x < chunk.getMinBlockX() || x > chunk.getMaxBlockX()
                    || z < chunk.getMinBlockZ() || z > chunk.getMaxBlockZ()) continue;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
            if (Math.abs(y - altitude) > 3) continue;
            var pos = new BlockPos(x, y, z);
            if (level.isOutsideBuildHeight(pos) || !level.isEmptyBlock(pos) || !allowedBiome(level.getBiome(pos))) continue;
            var soil = level.getBlockState(pos.below());
            if ((soil.is(Blocks.GRASS_BLOCK) || soil.is(Blocks.DIRT)) && cotton.canSurvive(level, pos)) {
                placed |= level.setBlock(pos, cotton, Block.UPDATE_CLIENTS);
            }
        }
        return placed;
    }
}
