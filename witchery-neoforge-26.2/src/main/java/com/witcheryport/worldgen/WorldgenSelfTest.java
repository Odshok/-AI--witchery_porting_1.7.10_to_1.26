package com.witcheryport.worldgen;

import com.witcheryport.Witchery;
import com.witcheryport.entity.CovenWitch;
import com.witcheryport.entity.Goblin;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.flat.FlatLayerInfo;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.phys.AABB;

/** Inspects completed chunks without creating or changing any blocks. */
public final class WorldgenSelfTest {
    private static final Identifier SET = Identifier.fromNamespaceAndPath(Witchery.MODID, "independent");
    private static final Identifier WICKER = Identifier.fromNamespaceAndPath(Witchery.MODID, "wicker_man");

    private WorldgenSelfTest() {}

    public static int grid(CommandSourceStack source, int frequency) {
        try {
            var set = source.getLevel().registryAccess().lookupOrThrow(Registries.STRUCTURE_SET).getValue(SET);
            check(set != null && set.placement() instanceof RandomSpreadStructurePlacement, "independent structure set missing");
            var placement = (RandomSpreadStructurePlacement) set.placement();
            int spacing = 8 + frequency;
            check(placement.spacing() == spacing && placement.separation() == 8, "wrong spacing or separation");
            long seed = source.getLevel().getSeed();
            for (int x = -4; x <= 4; x++) {
                for (int z = -4; z <= 4; z++) {
                    Random random = new Random(seed + 341873128712L * x + 132897987541L * z + 10387312L);
                    ChunkPos expected = new ChunkPos(x * spacing + random.nextInt(frequency), z * spacing + random.nextInt(frequency));
                    for (int dx : new int[]{0, spacing - 1}) {
                        for (int dz : new int[]{0, spacing - 1}) {
                            check(placement.getPotentialStructureChunk(seed, x * spacing + dx, z * spacing + dz).equals(expected),
                                    "wrong candidate for cell " + x + ", " + z);
                        }
                    }
                }
            }
            source.sendSuccess(() -> Component.literal("Worldgen grid PASSED: seed=" + seed + " spacing=" + spacing
                    + " separation=8; 81 cells including negative coordinates"), true);
            return 1;
        } catch (RuntimeException error) {
            source.sendFailure(Component.literal("Worldgen grid FAILED: " + error.getMessage()));
            return 0;
        }
    }

    /** Exercise real structure-start creation against controlled generator columns and biomes. */
    public static int eligibility(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        try {
            check(level.dimension().equals(Level.OVERWORLD), "run in the Overworld with wicker generation enabled");
            var structures = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
            List<FlatLayerInfo> dry = List.of(new FlatLayerInfo(4, Blocks.DIRT));
            for (String id : List.of("wicker_man", "shack", "coven", "goblin_hut")) {
                Holder<Structure> selected = structures.get(Identifier.fromNamespaceAndPath(Witchery.MODID, id)).orElseThrow();
                int height = switch (id) { case "shack" -> 10; case "coven" -> 4; case "goblin_hut" -> 7; default -> 8; };
                for (ResourceKey<Biome> biome : List.of(Biomes.PLAINS, Biomes.DESERT)) {
                    checkStart(level, selected, biome, dry, 0, true, id + " " + biome.identifier());
                }
                for (ResourceKey<Biome> biome : List.of(Biomes.SWAMP, Biomes.MANGROVE_SWAMP, Biomes.RIVER,
                        Biomes.OCEAN, Biomes.JAGGED_PEAKS, Biomes.WINDSWEPT_HILLS, Biomes.JUNGLE, Biomes.BEACH)) {
                    checkStart(level, selected, biome, dry, 0, false, id + " " + biome.identifier());
                }
                checkStart(level, selected, Biomes.PLAINS, List.of(new FlatLayerInfo(4, Blocks.DIRT),
                        new FlatLayerInfo(1, Blocks.WATER)), 0, false, id + " water above ground");
                checkStart(level, selected, Biomes.PLAINS, List.of(new FlatLayerInfo(4, Blocks.AIR)), 0, false, id + " no ground");
                checkStart(level, selected, Biomes.PLAINS, List.of(new FlatLayerInfo(1, Blocks.STONE)), 0, false, id + " no room below foundation");
                checkStart(level, selected, Biomes.PLAINS, List.of(new FlatLayerInfo(level.getHeight() - height + 1, Blocks.STONE)),
                        0, true, id + " last valid foundation height");
                checkStart(level, selected, Biomes.PLAINS, List.of(new FlatLayerInfo(level.getHeight() - height + 2, Blocks.STONE)),
                        0, false, id + " structure above build height");
                checkStart(level, selected, Biomes.PLAINS, dry, 4, true, id + " four-block slope");
                checkStart(level, selected, Biomes.PLAINS, dry, 5, false, id + " five-block slope");
                checkStart(level, selected, Biomes.PLAINS, dry, 0, true, !id.equals("coven"), id + " wet outer coven corner");
            }
            source.sendSuccess(() -> Component.literal("Worldgen eligibility PASSED: wicker, shack, coven and goblin hut; dry plains/desert, eight excluded biomes, water, support, height, slope and wet outer corner boundaries"), true);
            return 1;
        } catch (RuntimeException error) {
            source.sendFailure(Component.literal("Worldgen eligibility FAILED: " + error.getMessage()));
            return 0;
        }
    }

    private static void checkStart(ServerLevel level, Holder<Structure> wicker, ResourceKey<Biome> biome,
                                   List<FlatLayerInfo> layers, int slope, boolean expected, String description) {
        checkStart(level, wicker, biome, layers, slope, false, expected, description);
    }

    private static void checkStart(ServerLevel level, Holder<Structure> wicker, ResourceKey<Biome> biome,
                                   List<FlatLayerInfo> layers, int slope, boolean floodedCorner, boolean expected, String description) {
        Holder<Biome> fixedBiome = level.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(biome);
        FlatLevelGeneratorSettings settings = new FlatLevelGeneratorSettings(Optional.empty(), fixedBiome, List.of());
        settings.getLayersInfo().addAll(layers);
        settings.updateLayers();
        FlatLevelSource generator = new FlatLevelSource(settings) {
            @Override
            public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor height, RandomState state) {
                // The 11-wide coven reaches this outer corner; the centered 6/7-wide buildings do not.
                if (floodedCorner && x == -46 && z == 82) {
                    return new NoiseColumn(height.getMinY(), new BlockState[]{Blocks.DIRT.defaultBlockState(),
                            Blocks.DIRT.defaultBlockState(), Blocks.WATER.defaultBlockState(), Blocks.DIRT.defaultBlockState()});
                }
                if (slope == 0 || (x & 1) == 0) return super.getBaseColumn(x, z, height, state);
                BlockState[] blocks = new BlockState[4 + slope];
                Arrays.fill(blocks, Blocks.DIRT.defaultBlockState());
                return new NoiseColumn(height.getMinY(), blocks);
            }
        };
        Structure structure = wicker.value();
        StructureStart start = structure.generate(wicker, level.dimension(), level.registryAccess(), generator,
                generator.getBiomeSource(), level.getChunkSource().randomState(), level.getStructureManager(),
                level.getSeed(), new ChunkPos(-3, 5), 0, level, structure.biomes()::contains);
        check(start.isValid() == expected, "wrong generation result for " + description);
    }

    public static int inspect(CommandSourceStack source, boolean absent) {
        return inspect(source, absent, "run");
    }

    public static int inspect(CommandSourceStack source, boolean absent, String mode) {
        ServerLevel level = source.getLevel();
        BlockPos at = BlockPos.containing(source.getPosition());
        ChunkPos pos = new ChunkPos(at.getX() >> 4, at.getZ() >> 4);
        try {
            var registry = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
            var wicker = registry.getValue(WICKER);
            check(wicker != null, "wicker structure definition missing");
            var chunk = level.getChunkSource().getChunkNow(pos.x(), pos.z());
            check(chunk != null, "load candidate chunk before the test");
            List<StructureStart> starts = new ArrayList<>();
            chunk.getAllStarts().forEach((structure, start) -> {
                Identifier id = registry.getKey(structure);
                if (id != null && Witchery.MODID.equals(id.getNamespace()) && start.isValid()) starts.add(start);
            });
            if (absent) {
                check(starts.isEmpty(), "unexpected Witchery structure start");
                source.sendSuccess(() -> Component.literal("Worldgen absent PASSED: " + level.dimension().identifier() + " chunk=" + pos), true);
                return 1;
            }
            check(starts.size() == 1, "expected exactly one Witchery start, got " + starts.size());
            StructureStart start = starts.getFirst();
            check(start.getPieces().size() == 1, "unexpected disconnected pieces");
            if (start.getPieces().getFirst() instanceof WitchBuildingStructure.Piece piece) {
                var box = start.getBoundingBox();
                BlockPos min = new BlockPos(box.minX(), box.minY(), box.minZ());
                BlockPos max = new BlockPos(box.maxX(), box.maxY(), box.maxZ());
                check(box.maxX() - box.minX() + 1 == piece.building.size
                        && box.maxZ() - box.minZ() + 1 == piece.building.size
                        && box.maxY() - box.minY() + 1 == piece.building.height, "wrong witch building dimensions");
                check(level.hasChunksAt(min, max), "load the whole witch building");
                if (piece.building == WitchBuilding.GOBLIN_HUT) {
                    GoblinHutSelfTest.verifyLayout(level, min, piece.rotation);
                    List<Goblin> residents = residents(level, pos, mode, Goblin.class, min, max, 1);
                    check(residents.size() == 1 && residents.getFirst().isAlive(), "missing or duplicate goblin hut resident");
                    String result = "Worldgen PASSED: seed=" + level.getSeed() + " chunk=" + pos + " type=" + piece.building
                            + " min=" + min.toShortString() + " rotation=" + piece.rotation + " sand=" + piece.sand
                            + " resident=" + residents.size() + " uuid=" + residents.getFirst().getUUID();
                    report(source, pos, mode, result);
                    return 1;
                }
                var container = WitchBuildingSelfTest.verifyLayout(level, min, piece.building, piece.rotation, piece.sand);
                List<CovenWitch> residents = residents(level, pos, mode, CovenWitch.class, min, max, piece.spawnResident ? 1 : 0);
                check(residents.size() == (piece.spawnResident ? 1 : 0), "wrong number of initial residents");
                for (CovenWitch witch : residents) check(witch.isPersistenceRequired(), "resident is not persistent");
                String result = "Worldgen PASSED: seed=" + level.getSeed() + " chunk=" + pos + " type=" + piece.building
                        + " min=" + min.toShortString() + " rotation=" + piece.rotation + " sand=" + piece.sand
                        + " resident=" + residents.size() + " uuids=" + residents.stream().map(witch -> witch.getUUID().toString()).sorted().toList()
                        + " lootSeed=" + container.getLootTableSeed();
                report(source, pos, mode, result);
                return 1;
            }
            check(start.getStructure() == wicker, "expected an independent Witchery structure");
            var box = start.getBoundingBox();
            int width = box.maxX() - box.minX() + 1;
            int depth = box.maxZ() - box.minZ() + 1;
            check((width == 6 && depth == 5 || width == 5 && depth == 6)
                    && box.maxY() - box.minY() == 7, "wrong wicker dimensions");
            check(level.hasChunksAt(new BlockPos(box.minX(), box.minY(), box.minZ()), new BlockPos(box.maxX(), box.maxY(), box.maxZ())),
                    "load the whole structure");
            int hay = 0;
            int[] axes = new int[Direction.Axis.values().length];
            String mob = null;
            BlockPos spawnerPos = null;
            StringBuilder signature = new StringBuilder();
            for (BlockPos block : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
                BlockState state = level.getBlockState(block);
                if (state.is(Blocks.HAY_BLOCK)) {
                    hay++;
                    Direction.Axis axis = state.getValue(BlockStateProperties.AXIS);
                    axes[axis.ordinal()]++;
                    signature.append(block.asLong()).append(axis.getName());
                } else if (state.is(Blocks.SPAWNER)) {
                    check(mob == null && block.getY() == box.minY(), "extra or misplaced spawner");
                    check(level.getBlockEntity(block) instanceof SpawnerBlockEntity, "missing spawner block entity");
                    var spawner = (SpawnerBlockEntity) level.getBlockEntity(block);
                    mob = spawner.getUpdateTag(level.registryAccess()).getCompoundOrEmpty("SpawnData")
                            .getCompoundOrEmpty("entity").getStringOr("id", "");
                    spawnerPos = block.immutable();
                    signature.append(block.asLong()).append(mob);
                }
            }
            check(hay == 20 && axes[Direction.Axis.Y.ordinal()] == 6
                    && axes[(width == 6 ? Direction.Axis.X : Direction.Axis.Z).ordinal()] == 8
                    && axes[(width == 6 ? Direction.Axis.Z : Direction.Axis.X).ordinal()] == 6, "missing hay or wrong axes");
            check(mob != null && !mob.isEmpty(), "no configured spawner");
            check(level.getBlockState(spawnerPos.below()).isFaceSturdy(level, spawnerPos.below(), Direction.UP), "spawner lacks footing");
            // Recover the rotation independently from the spawner's asymmetric local position.
            int localX = spawnerPos.getX() - box.minX();
            int localZ = spawnerPos.getZ() - box.minZ();
            int rotation = width == 6 ? (localX == 2 ? 0 : 2) : (localZ == 2 ? 1 : 3);
            int[][] plants = {{1, 0}, {4, 0}, {0, 2}, {5, 2}, {4, 4}, {1, 4}};
            for (int[] plant : plants) {
                int x = plant[0];
                int z = plant[1];
                BlockPos base = switch (rotation) {
                    case 0 -> new BlockPos(box.minX() + x, box.minY(), box.minZ() + z);
                    case 1 -> new BlockPos(box.minX() + 4 - z, box.minY(), box.minZ() + x);
                    case 2 -> new BlockPos(box.minX() + 5 - x, box.minY(), box.minZ() + 4 - z);
                    default -> new BlockPos(box.minX() + z, box.minY(), box.minZ() + 5 - x);
                };
                BlockState soil = level.getBlockState(base);
                boolean sand = soil.is(Blocks.SAND);
                check(sand || soil.is(Blocks.GRASS_BLOCK) || soil.is(Blocks.DIRT), "wrong plant foundation at " + base);
                check(level.getBlockState(base.above()).is(sand ? Blocks.DEAD_BUSH : Blocks.POPPY),
                        "missing plant on finished terrain at " + base.above());
                check(level.getBlockState(base.below()).isFaceSturdy(level, base.below(), Direction.UP), "plant footing at " + base);
            }
            String result = "Worldgen PASSED: seed=" + level.getSeed() + " chunk=" + pos + " min="
                    + box.minX() + "," + box.minY() + "," + box.minZ() + " spawner=" + spawnerPos.toShortString()
                    + " mob=" + mob + " signature=" + signature.toString().hashCode();
            report(source, pos, mode, result);
            return 1;
        } catch (RuntimeException error) {
            source.sendFailure(Component.literal("Worldgen FAILED: " + error.getMessage()));
            return 0;
        }
    }

    private static <T extends net.minecraft.world.entity.Mob> List<T> residents(ServerLevel level, ChunkPos pos, String mode,
            Class<T> type, BlockPos min, BlockPos max, int expected) {
        AABB immediate = AABB.encapsulatingFullBlocks(min, max).inflate(8);
        List<T> nearby = level.getEntitiesOfClass(type, immediate, entity -> entity.isAlive() && entity.isPersistenceRequired());
        if (mode.equals("resume")) {
            // A saved resident can wander well outside the footprint, and other structures may have residents nearby.
            // Match the exact previously observed UUID; retain the local duplicate check.
            String saved = readSnapshot(level, pos);
            var matcher = java.util.regex.Pattern.compile("[0-9a-f]{8}\\-[0-9a-f]{4}\\-[0-9a-f]{4}\\-[0-9a-f]{4}\\-[0-9a-f]{12}").matcher(saved);
            List<T> matched = new ArrayList<>();
            while (matcher.find()) {
                var entity = level.getEntity(java.util.UUID.fromString(matcher.group()));
                check(type.isInstance(entity) && entity.isAlive() && type.cast(entity).isPersistenceRequired(),
                        "saved resident is missing, not persistent or its chunk is unloaded");
                matched.add(type.cast(entity));
            }
            check(matched.size() == expected && matched.containsAll(nearby), "missing or duplicate structure resident");
            return matched;
        }
        if (nearby.isEmpty() && expected == 1) {
            return level.getEntitiesOfClass(type, AABB.encapsulatingFullBlocks(min, max).inflate(32),
                    entity -> entity.isAlive() && entity.isPersistenceRequired());
        }
        return nearby;
    }

    private static java.nio.file.Path snapshot(ServerLevel level, ChunkPos pos) {
        String dimension = level.dimension().identifier().toString().replace(':', '_').replace('/', '_');
        return level.getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)
                .resolve("witchery-worldgen-selftest-" + dimension + "-" + pos.x() + "-" + pos.z() + ".txt");
    }

    private static String readSnapshot(ServerLevel level, ChunkPos pos) {
        var file = snapshot(level, pos);
        check(java.nio.file.Files.exists(file), "no saved worldgen snapshot for " + pos);
        try {
            return java.nio.file.Files.readString(file);
        } catch (java.io.IOException error) {
            throw new IllegalStateException("worldgen snapshot: " + error.getMessage(), error);
        }
    }

    private static void report(CommandSourceStack source, ChunkPos pos, String mode, String result) {
        if (!mode.equals("run")) {
            var level = source.getLevel();
            var file = snapshot(level, pos);
            try {
                if (mode.equals("save")) {
                    java.nio.file.Files.writeString(file, result);
                } else {
                    String saved = readSnapshot(level, pos);
                    check(saved.equals(result), "worldgen restart mismatch: saved " + saved + "; current " + result);
                    java.nio.file.Files.delete(file);
                }
            } catch (java.io.IOException error) {
                throw new IllegalStateException("worldgen snapshot: " + error.getMessage(), error);
            }
        }
        String message = mode.equals("run") ? result : result + " [" + mode + "]";
        Witchery.LOGGER.info(message);
        source.sendSuccess(() -> Component.literal(message), true);
    }

    private static void check(boolean condition, String detail) {
        if (!condition) throw new IllegalStateException(detail);
    }
}
