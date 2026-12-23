package com.witcheryport.worldgen;

import com.witcheryport.Config;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.neoforged.neoforge.common.Tags;

/** Common eligibility for the independent Witchery structure set. */
public abstract class IndependentStructure extends Structure {
    private static final Identifier TWILIGHT_FOREST = Identifier.fromNamespaceAndPath("twilightforest", "twilight_forest");

    protected IndependentStructure(StructureSettings settings) {
        super(settings);
    }

    protected abstract boolean enabled();

    private static boolean allowedDimension(ResourceKey<Level> dimension) {
        return dimension.equals(Level.OVERWORLD)
                || (dimension.identifier().equals(TWILIGHT_FOREST) && Config.WORLD_GEN_IN_TWILIGHT_FOREST.get());
    }

    @Override
    public StructureStart generate(Holder<Structure> selected, ResourceKey<Level> dimension, RegistryAccess registryAccess,
                                   ChunkGenerator generator, BiomeSource biomeSource, RandomState randomState,
                                   StructureTemplateManager templates, long seed, ChunkPos chunk, int references,
                                   LevelHeightAccessor height, Predicate<Holder<Biome>> validBiome) {
        if (!enabled() || !allowedDimension(dimension)) return StructureStart.INVALID_START;
        return super.generate(selected, dimension, registryAccess, generator, biomeSource, randomState, templates,
                seed, chunk, references, height, validBiome);
    }

    @Override
    public Optional<GenerationStub> findValidGenerationPoint(GenerationContext context) {
        // StructureCheck uses the actual ServerLevel as the height accessor for /locate.
        // During chunk generation the accessor is a protochunk, and generate() receives its dimension explicitly.
        if (!enabled() || context.heightAccessor() instanceof ServerLevel level && !allowedDimension(level.dimension())) {
            return Optional.empty();
        }
        return super.findValidGenerationPoint(context);
    }

    private static boolean allowedBiome(Holder<Biome> biome) {
        return !biome.is(BiomeTags.IS_OCEAN) && !biome.is(Tags.Biomes.IS_OCEAN)
                && !biome.is(BiomeTags.IS_RIVER) && !biome.is(Tags.Biomes.IS_RIVER)
                && !biome.is(BiomeTags.IS_BEACH) && !biome.is(Tags.Biomes.IS_BEACH)
                && !biome.is(BiomeTags.IS_JUNGLE) && !biome.is(Tags.Biomes.IS_JUNGLE)
                && !biome.is(BiomeTags.IS_MOUNTAIN) && !biome.is(Tags.Biomes.IS_MOUNTAIN)
                && !biome.is(Tags.Biomes.IS_SWAMP) && !biome.is(Biomes.SWAMP) && !biome.is(Biomes.MANGROVE_SWAMP)
                && !biome.is(Biomes.WINDSWEPT_HILLS) && !biome.is(Biomes.WINDSWEPT_GRAVELLY_HILLS)
                && !biome.is(Biomes.WINDSWEPT_FOREST);
    }

    /**
     * Sample undecorated terrain from the generator, never from neighboring loaded chunks.
     * Reject a wet, unsupported or excessively steep footprint before recording a start.
     */
    protected static Optional<Site> findSite(GenerationContext context, int width, int height, int depth, int maxSlope) {
        int minX = context.chunkPos().getMinBlockX() + (16 - width) / 2;
        int minZ = context.chunkPos().getMinBlockZ() + (16 - depth) / 2;
        int minY = context.heightAccessor().getMinY();
        int maxY = context.heightAccessor().getMaxY();
        int low = Integer.MAX_VALUE;
        int high = Integer.MIN_VALUE;
        int sum = 0;
        boolean sand = false;
        for (int dx = 0; dx < width; dx++) {
            for (int dz = 0; dz < depth; dz++) {
                int x = minX + dx;
                int z = minZ + dz;
                var column = context.chunkGenerator().getBaseColumn(x, z, context.heightAccessor(), context.randomState());
                int y = maxY;
                while (y >= minY && column.getBlock(y).isAir()) y--;
                if (y < minY || !column.getBlock(y).blocksMotion() || !column.getBlock(y).getFluidState().isEmpty()) {
                    return Optional.empty();
                }
                Holder<Biome> biome = context.biomeSource().getNoiseBiome(
                        QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z), context.randomState().sampler());
                if (!context.validBiome().test(biome) || !allowedBiome(biome)) return Optional.empty();
                if (dx == width / 2 && dz == depth / 2) sand = biome.is(Biomes.DESERT) || biome.is(Tags.Biomes.IS_DESERT);
                low = Math.min(low, y);
                high = Math.max(high, y);
                if (high - low > maxSlope) return Optional.empty();
                sum += y;
            }
        }
        int baseY = Math.floorDiv(sum, width * depth);
        if (baseY <= minY || baseY + height - 1 > maxY) return Optional.empty();
        return Optional.of(new Site(new BlockPos(minX, baseY, minZ), sand));
    }

    protected record Site(BlockPos min, boolean sand) {}
}
