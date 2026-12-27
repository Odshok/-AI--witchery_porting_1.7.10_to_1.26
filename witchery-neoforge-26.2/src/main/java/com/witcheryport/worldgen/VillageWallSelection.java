package com.witcheryport.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.witcheryport.block.entity.WallGeneratorBlockEntity;
import com.witcheryport.registry.WitcheryBlocks;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/** Select a single tiny service piece after the complete jigsaw plan, using a start-local random stream. */
public final class VillageWallSelection {
    private VillageWallSelection() {}
    private static final long WALL_SALT = 0x57414c4cL;
    private static final Map<String, Set<String>> STREETS = Map.of(
        "plains", Set.of("corner_01","corner_02","corner_03","crossroad_01","crossroad_02","crossroad_03","crossroad_04","crossroad_05","crossroad_06","straight_01","straight_02","straight_03","straight_04","straight_05","straight_06","turn_01"),
        "desert", Set.of("corner_01","corner_02","crossroad_01","crossroad_02","crossroad_03","square_01","square_02","straight_01","straight_02","straight_03","turn_01"),
        "savanna", Set.of("corner_01","corner_03","crossroad_02","crossroad_03","crossroad_04","crossroad_05","crossroad_06","crossroad_07","split_01","split_02","straight_02","straight_04","straight_05","straight_06","straight_08","straight_09","straight_10","straight_11","turn_01"),
        "snowy", Set.of("corner_01","corner_02","corner_03","crossroad_01","crossroad_02","crossroad_03","crossroad_04","crossroad_05","crossroad_06","square_01","straight_01","straight_02","straight_03","straight_04","straight_06","straight_08","turn_01"),
        "taiga", Set.of("corner_01","corner_02","corner_03","crossroad_01","crossroad_02","crossroad_03","crossroad_04","crossroad_05","crossroad_06","straight_01","straight_02","straight_03","straight_04","straight_05","straight_06","turn_01"));

    public record Job(BlockPos village, String type, String biome, List<VillageWallPlan.Road> roads) {
        public static final Codec<Job> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockPos.CODEC.fieldOf("village").forGetter(Job::village), Codec.STRING.fieldOf("type").forGetter(Job::type),
                Codec.STRING.fieldOf("biome").forGetter(Job::biome), VillageWallPlan.Road.CODEC.listOf().fieldOf("roads").forGetter(Job::roads)
        ).apply(i, Job::new));
        public Job { village = village.immutable(); roads = List.copyOf(roads); }
    }

    public static boolean isStreet(String type, Identifier id) {
        if (id == null || !id.getNamespace().equals("minecraft") || !STREETS.containsKey(type)) return false;
        String prefix = "village/" + type + "/streets/";
        return id.getPath().startsWith(prefix) && STREETS.get(type).contains(id.getPath().substring(prefix.length()));
    }

    static String typeFor(Identifier structure) {
        if (structure == null || !structure.getNamespace().equals("minecraft")) return "";
        for (String type : STREETS.keySet()) if (structure.getPath().equals("village_" + type)) return type;
        return "";
    }

    public static StructureStart select(StructureStart start, Identifier structure, RegistryAccess registries,
                                        ChunkGenerator generator, BiomeSource biomes, RandomState state,
                                        LevelHeightAccessor height, long seed, ChunkPos chunk, int references, int mode, int weight) {
        if (mode == 0 || weight == 0 || !start.isValid()) return start;
        String type = typeFor(structure);
        if (type.isEmpty() || !(start.getPieces().getFirst() instanceof PoolElementStructurePiece center)
                || !VillageBuilding.isOrdinaryCenter(center.getElement())
                || !VillageBuilding.location(center.getElement()).getPath().startsWith("village/" + type + "/town_centers/")) return start;
        if (start.getPieces().stream().anyMatch(Piece.class::isInstance)) return start;
        var random = new WorldgenRandom(new LegacyRandomSource(0));
        random.setLargeFeatureSeed(seed ^ WALL_SALT, chunk.x(), chunk.z());
        if (mode == 1 && !random.nextBoolean()) return start;
        var pool = registries.lookupOrThrow(Registries.TEMPLATE_POOL).getValue(Identifier.withDefaultNamespace("village/" + type + "/houses"));
        if (pool == null) return start;
        int ordinaryWeight = pool.getTemplates().stream().mapToInt(entry -> entry.getSecond()).sum();
        if (random.nextDouble() >= weight / (double)(Math.max(1, ordinaryWeight) + weight)) return start;
        var roads = new ArrayList<VillageWallPlan.Road>();
        for (var piece : start.getPieces()) if (piece instanceof PoolElementStructurePiece p && isStreet(type, VillageBuilding.location(p.getElement()))) {
            var b = p.getBoundingBox(); roads.add(new VillageWallPlan.Road(b.minX(), b.minZ(), b.maxX(), b.maxZ()));
        }
        if (roads.isEmpty()) return start;
        try { if (VillageWallPlan.calculate(roads).columns().isEmpty()) return start; }
        catch (IllegalArgumentException invalid) { return start; }
        // Scan free 2x2 positions inside the completed start, near the center, without loading terrain chunks.
        var bounds = start.getBoundingBox();
        BlockPos village = center.getBoundingBox().getCenter();
        int radius = 32;
        for (int ring = 0; ring <= radius; ring++) {
            for (int dx = -ring; dx <= ring; dx++) for (int dz = -ring; dz <= ring; dz++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                int x = village.getX() + dx, z = village.getZ() + dz;
                if (x < bounds.minX() || z < bounds.minZ() || x + 1 > bounds.maxX() || z + 1 > bounds.maxZ()
                        || Math.floorMod(x, 16) == 15 || Math.floorMod(z, 16) == 15) continue;
                if (start.getPieces().stream().anyMatch(p -> overlaps(p.getBoundingBox(), x, z))) continue;
                int y = generator.getBaseHeight(x + 1, z + 1, Heightmap.Types.WORLD_SURFACE_WG, height, state) - 1;
                if (y < height.getMinY() || y + 6 > height.getMaxY()) continue;
                String biome = biomes.getNoiseBiome(QuartPos.fromBlock(x + 1), QuartPos.fromBlock(y + 1), QuartPos.fromBlock(z + 1), state.sampler())
                        .unwrapKey().map(k -> k.identifier().toString()).orElse("unknown");
                var job = new Job(village, type, biome, roads);
                var pieces = new ArrayList<>(start.getPieces());
                pieces.add(new Piece(new BlockPos(x, y, z), job));
                return new StructureStart(start.getStructure(), chunk, references, new PiecesContainer(pieces));
            }
        }
        return start;
    }

    static boolean overlaps(BoundingBox b, int x, int z) {
        return x <= b.maxX() && x + 1 >= b.minX() && z <= b.maxZ() && z + 1 >= b.minZ();
    }

    public static final class Piece extends StructurePiece {
        private final Job job;
        Piece(BlockPos min, Job job) {
            super(WitcheryStructures.WALL_GENERATOR_PIECE.get(), 0, new BoundingBox(min.getX(), min.getY(), min.getZ(), min.getX()+1, min.getY()+6, min.getZ()+1));
            this.job = job;
        }
        public Piece(CompoundTag tag) {
            super(WitcheryStructures.WALL_GENERATOR_PIECE.get(), tag);
            job = tag.read("Job", Job.CODEC).orElseThrow();
        }
        public Job job() { return job; }
        public BlockPos marker() { return new BlockPos(boundingBox.minX()+1, boundingBox.minY()+1, boundingBox.minZ()+1); }
        @Override protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) { tag.store("Job", Job.CODEC, job); }
        @Override public void postProcess(WorldGenLevel level, StructureManager manager, ChunkGenerator generator, RandomSource random,
                                          BoundingBox clip, ChunkPos chunk, BlockPos reference) {
            BlockPos pos = marker();
            if (!clip.isInside(pos)) return;
            if (level.getBlockEntity(pos) instanceof WallGeneratorBlockEntity) return;
            if (!level.getBlockState(pos).isAir()) return;
            if (level.setBlock(pos, WitcheryBlocks.ALL.get("wallgen").get().defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE)
                    && level.getBlockEntity(pos) instanceof WallGeneratorBlockEntity entity) entity.initialize(job);
        }
    }
}
