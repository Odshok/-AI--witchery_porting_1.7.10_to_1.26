package com.witcheryport.worldgen;

import com.mojang.datafixers.util.Pair;
import com.witcheryport.entity.CovenWitch;
import com.witcheryport.registry.WitcheryBlocks;
import java.util.List;
import java.util.Optional;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.flat.FlatLayerInfo;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.pools.alias.PoolAliasLookup;
import net.minecraft.world.level.levelgen.structure.structures.JigsawStructure;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;

/** Exercises real vanilla jigsaw village starts on controlled terrain and seed sets. */
public final class VillageHutSelfTest {
    private static final Identifier HUT = Identifier.fromNamespaceAndPath("witchery", "village/witch_hut");
    private static final List<String> VILLAGES = List.of("plains", "desert", "savanna", "snowy", "taiga");
    private static final List<ResourceKey<Biome>> BIOMES = List.of(Biomes.PLAINS, Biomes.DESERT, Biomes.SAVANNA, Biomes.SNOWY_PLAINS, Biomes.TAIGA);
    private static final int SAMPLES = 24;

    private VillageHutSelfTest() {}

    public static int plan(CommandSourceStack source, boolean enabled, boolean expectForeign) {
        ServerLevel level = source.getLevel();
        try {
            for (int type = 0; type < VILLAGES.size(); type++) {
                String village = VILLAGES.get(type);
                FlatLevelSource generator = flat(level, BIOMES.get(type));
                Holder<Structure> selected = village(level, village);
                int homes = 0;
                int zombie = 0;
                int foreign = 0;
                for (long seed = 0; seed < SAMPLES; seed++) {
                    StructureStart start = generate(level, selected, generator, seed, new ChunkPos(20, -17));
                    check(start.isValid(), "no vanilla village start for " + village + " seed " + seed);
                    List<StructurePiece> pieces = start.getPieces();
                    foreign += (int)pieces.stream().filter(piece -> location(piece).startsWith("fixture:")).count();
                    List<PoolElementStructurePiece> huts = huts(start);
                    boolean abandoned = location(pieces.getFirst()).contains("/zombie/");
                    if (abandoned) zombie++;
                    check(huts.size() <= 1, "more than one hut in a village");
                    check((enabled && !abandoned) || huts.isEmpty(), "hut generated with generation disabled or in abandoned village");
                    if (!huts.isEmpty()) {
                        homes++;
                        verifyPlan(level, start, huts.getFirst());
                    }
                }
                check(!enabled || homes > 0, "no witch hut generated in " + village + " in " + SAMPLES + " seeds");
                checkAbandoned(level, village, generator);
                if (expectForeign && type == 0) {
                    check(foreign > 0, "datapack house missing from generated villages");
                    var houses = level.registryAccess().lookupOrThrow(Registries.TEMPLATE_POOL)
                            .getValue(Identifier.withDefaultNamespace("village/plains/houses"));
                    check(houses.getFallback().unwrapKey().orElseThrow().identifier().equals(Identifier.parse("fixture:village/plains/fallback")), "datapack fallback lost");
                }
                String result = "Village " + village + ": huts=" + homes + "/" + SAMPLES + ", abandoned=" + zombie + ", external=" + foreign;
                source.sendSuccess(() -> Component.literal(result), true);
            }
            source.sendSuccess(() -> Component.literal("Village hut plan PASSED: five biomes, one-hut limit, vanilla neighbors and non-overlap"), true);
            return 1;
        } catch (RuntimeException error) {
            source.sendFailure(Component.literal("Village hut plan FAILED: " + error.getMessage()));
            return 0;
        }
    }

    static Holder<Structure> village(ServerLevel level, String type) {
        return level.registryAccess().lookupOrThrow(Registries.STRUCTURE)
                .getOrThrow(ResourceKey.create(Registries.STRUCTURE, Identifier.withDefaultNamespace("village_" + type)));
    }

    static StructureStart generate(ServerLevel level, Holder<Structure> selected, ChunkGenerator generator, long seed, ChunkPos chunk) {
        return selected.value().generate(selected, level.dimension(), level.registryAccess(), generator,
                generator.getBiomeSource(), level.getChunkSource().randomState(), level.getStructureManager(), seed,
                chunk, 0, level, selected.value().biomes()::contains);
    }

    /** Force the real abandoned town center (normally only a small fraction of village starts). */
    private static void checkAbandoned(ServerLevel level, String type, FlatLevelSource generator) {
        var pieces = abandonedPieces(level, type, generator);
        check(pieces.stream().noneMatch(piece -> location(piece).equals(HUT.toString())), "witch hut in forced abandoned " + type);
    }

    static List<StructurePiece> abandonedPieces(ServerLevel level, String type, FlatLevelSource generator) {
        var pools = level.registryAccess().lookupOrThrow(Registries.TEMPLATE_POOL);
        StructureTemplatePool centers = pools.getValue(Identifier.withDefaultNamespace("village/" + type + "/town_centers"));
        var abandoned = centers.getTemplates().stream()
                .filter(entry -> VillageBuilding.isVillageCenter(entry.getFirst()) && !VillageBuilding.isOrdinaryCenter(entry.getFirst()))
                .findFirst().orElseThrow().getFirst();
        var forcedCenter = Holder.direct(new StructureTemplatePool(centers.getFallback(), List.of(Pair.of(abandoned, 1))));
        var context = new Structure.GenerationContext(level.registryAccess(), generator, generator.getBiomeSource(),
                level.getChunkSource().randomState(), level.getStructureManager(), 1729L, new ChunkPos(20, -17), level, b -> true);
        var plan = JigsawPlacement.addPieces(context, forcedCenter, Optional.empty(), 6, new BlockPos(320, 0, -272), true,
                Optional.of(Heightmap.Types.WORLD_SURFACE_WG), new JigsawStructure.MaxDistance(80), PoolAliasLookup.EMPTY,
                JigsawStructure.DEFAULT_DIMENSION_PADDING, JigsawStructure.DEFAULT_LIQUID_SETTINGS).orElseThrow();
        var pieces = plan.getPiecesBuilder().build().pieces();
        check(pieces.stream().anyMatch(piece -> location(piece).contains("/zombie/")), "abandoned village did not generate");
        return pieces;
    }

    static void verifyPlan(ServerLevel level, StructureStart start, PoolElementStructurePiece hut) {
        verifyPlan(level, start, hut, 1);
    }

    static void verifyPlan(ServerLevel level, StructureStart start, PoolElementStructurePiece hut, int entranceX) {
        BlockPos road = at(hut, entranceX, 0, 0).relative(hut.getRotation().rotate(Direction.NORTH));
        check(hut.getJunctions().size() == 1 && hut.getJunctions().getFirst().getSourceX() == road.getX()
                && hut.getJunctions().getFirst().getSourceZ() == road.getZ(), "hut disconnected from road");
        check(start.getPieces().stream().anyMatch(piece -> location(piece).startsWith("minecraft:village/")
                && location(piece).contains("/houses/")), "lost vanilla houses");
        // Jigsaw's expansion hack reserves vertical space for children. Compare real rigid template bounds.
        // Terrain-matching streets include air and junctions in their bounds, often below a house's floor.
        // The placed fixture checks the actual entrance, street height and interior after that projection.
        BoundingBox hutBox = actualBox(level, hut);
        for (StructurePiece piece : start.getPieces()) {
            if (piece == hut || !(piece instanceof PoolElementStructurePiece other)
                    || other.getElement().getProjection() != StructureTemplatePool.Projection.RIGID) continue;
            BoundingBox otherBox = actualBox(level, other);
            check(hutBox == null || otherBox == null || !otherBox.intersects(hutBox),
                    "hut overlaps " + location(piece) + " " + otherBox + " vs " + hutBox);
        }
    }

    private static BoundingBox actualBox(ServerLevel level, PoolElementStructurePiece piece) {
        return location(piece).isEmpty() ? null : piece.getElement().getBoundingBox(level.getStructureManager(), piece.getPosition(), piece.getRotation());
    }

    /** Place a real jigsaw start in a dedicated flat fixture with natural structure generation off. */
    public static int place(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        try {
            ChunkGenerator generator = level.getChunkSource().getGenerator();
            check(generator instanceof FlatLevelSource, "use a disposable plains flat world with structures off");
            ChunkPos chunk = ChunkPos.containing(BlockPos.containing(source.getPosition()));
            Holder<Structure> selected = village(level, "plains");
            StructureStart start = null;
            long seed;
            for (seed = 0; seed < 100; seed++) {
                StructureStart candidate = generate(level, selected, generator, seed, chunk);
                if (candidate.isValid() && huts(candidate).size() == 1) {
                    BoundingBox candidateBox = huts(candidate).getFirst().getBoundingBox();
                    if ((candidateBox.minX() >> 4) != (candidateBox.maxX() >> 4)
                            || (candidateBox.minZ() >> 4) != (candidateBox.maxZ() >> 4)) {
                        start = candidate;
                        break;
                    }
                }
            }
            check(start != null, "could not choose a fixture village with a hut");
            PoolElementStructurePiece hut = huts(start).getFirst();
            verifyPlan(level, start, hut);
            BoundingBox box = start.getBoundingBox();
            BlockPos min = new BlockPos(box.minX(), box.minY(), box.minZ());
            BlockPos max = new BlockPos(box.maxX(), box.maxY(), box.maxZ());
            check(level.hasChunksAt(min, max), "load all fixture chunks " + min.toShortString() + " through " + max.toShortString());
            check(level.getBlockState(at(hut, 2, 1, 4)).isAir(), "fixture is already occupied");
            for (int x = box.minX() >> 4; x <= box.maxX() >> 4; x++) {
                for (int z = box.minZ() >> 4; z <= box.maxZ() >> 4; z++) {
                    ChunkPos part = new ChunkPos(x, z);
                    BoundingBox clip = new BoundingBox(part.getMinBlockX(), level.getMinY(), part.getMinBlockZ(),
                            part.getMaxBlockX(), level.getMaxY(), part.getMaxBlockZ());
                    start.placeInChunk(level, level.structureManager(), generator, RandomSource.create(seed), clip, part);
                }
            }
            String result = "Village hut fixture PASSED: plan seed=" + seed + " chunk=" + chunk + " " + verifyLayout(level, start, hut);
            source.sendSuccess(() -> Component.literal(result), true);
            return 1;
        } catch (RuntimeException error) {
            source.sendFailure(Component.literal("Village hut fixture FAILED: " + error.getMessage()));
            return 0;
        }
    }

    /** Inspect a natural start in its origin chunk. Plan mode only reports where to load the house. */
    public static int inspect(CommandSourceStack source, String mode) {
        ServerLevel level = source.getLevel();
        ChunkPos chunk = ChunkPos.containing(BlockPos.containing(source.getPosition()));
        try {
            var loaded = level.getChunkSource().getChunkNow(chunk.x(), chunk.z());
            check(loaded != null, "load the village start chunk first");
            var registry = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
            StructureStart start = loaded.getAllStarts().entrySet().stream()
                    .filter(entry -> registry.getKey(entry.getKey()) != null && registry.getKey(entry.getKey()).getPath().startsWith("village_"))
                    .map(java.util.Map.Entry::getValue).filter(StructureStart::isValid).findFirst().orElseThrow(() -> new IllegalStateException("no village start in chunk " + chunk));
            var huts = huts(start);
            if (mode.equals("absent")) {
                check(huts.isEmpty(), "village unexpectedly contains a witch hut");
                check(start.getPieces().stream().anyMatch(piece -> location(piece).startsWith("minecraft:village/")
                        && location(piece).contains("/houses/")), "lost vanilla village houses");
                source.sendSuccess(() -> Component.literal("Village hut absent PASSED: chunk=" + chunk), true);
                return 1;
            }
            check(huts.size() == 1, "village has " + huts.size() + " witch huts");
            PoolElementStructurePiece hut = huts.getFirst();
            verifyPlan(level, start, hut);
            String result = "Village hut " + (mode.equals("verify") ? "natural PASSED: " + verifyLayout(level, start, hut)
                    : "plan: " + describe(hut) + " neighborDoor=" + neighborDoor(level, start, hut).toShortString());
            source.sendSuccess(() -> Component.literal(result), true);
            return 1;
        } catch (RuntimeException error) {
            source.sendFailure(Component.literal("Village hut inspect FAILED: " + error.getMessage()));
            return 0;
        }
    }

    private static String verifyLayout(ServerLevel level, StructureStart start, PoolElementStructurePiece hut) {
        BoundingBox box = hut.getBoundingBox();
        BlockPos min = new BlockPos(box.minX(), box.minY(), box.minZ());
        BlockPos max = new BlockPos(box.maxX(), box.maxY(), box.maxZ());
        check(level.hasChunksAt(min.offset(-1, 0, -1), max.offset(1, 0, 1)), "load hut and its road");
        BlockPos step = at(hut, 1, 0, 0);
        var stairs = level.getBlockState(step);
        check(stairs.is(Blocks.COBBLESTONE_STAIRS) && stairs.getValue(BlockStateProperties.HORIZONTAL_FACING) == hut.getRotation().rotate(Direction.SOUTH), "missing or reversed entrance stair");
        var door = level.getBlockState(at(hut, 1, 1, 1));
        var upper = level.getBlockState(at(hut, 1, 2, 1));
        check(door.is(Blocks.OAK_DOOR) && upper.is(Blocks.OAK_DOOR)
                && door.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER
                && upper.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER
                && door.getValue(BlockStateProperties.HORIZONTAL_FACING) == hut.getRotation().rotate(Direction.SOUTH), "missing entrance door");
        check(level.getBlockState(at(hut, 1, 1, 2)).isAir() && level.getBlockState(at(hut, 1, 2, 2)).isAir()
                && level.getBlockState(at(hut, 1, 0, 2)).is(Blocks.COBBLESTONE), "entrance blocked or floor missing");
        for (int x = 0; x < 4; x++) for (int z = 1; z <= 5; z++) {
            BlockPos floor = at(hut, x, 0, z);
            check(level.getBlockState(floor).is(Blocks.COBBLESTONE) && level.getBlockState(floor.below()).isFaceSturdy(level, floor.below(), Direction.UP),
                    "unsupported floor at " + floor.toShortString());
        }
        check(level.getBlockState(at(hut, 1, 1, 4)).is(Blocks.WATER_CAULDRON)
                && level.getBlockState(at(hut, 2, 1, 4)).is(WitcheryBlocks.ALL.get("witchlog").get())
                && level.getBlockState(at(hut, 2, 2, 4)).is(Blocks.POTTED_SPRUCE_SAPLING), "missing furniture or rowan log");
        check(level.getBlockState(at(hut, 0, 2, 3)).is(Blocks.GLASS_PANE)
                && level.getBlockState(at(hut, 3, 2, 3)).is(Blocks.GLASS_PANE)
                && level.getBlockState(at(hut, 1, 5, 3)).is(Blocks.SPRUCE_PLANKS), "missing windows or roof");
        BlockPos road = step.relative(hut.getRotation().rotate(Direction.NORTH));
        int roadY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, road.getX(), road.getZ()) - 1;
        check(Math.abs(step.getY() - roadY) <= 1, "unreachable road at " + road.atY(roadY) + " from step " + step);
        // The resident may walk out of the hut while the village remains loaded.
        List<CovenWitch> residents = level.getEntitiesOfClass(CovenWitch.class, AABB.encapsulatingFullBlocks(min, max).inflate(24));
        check(residents.size() == 1 && residents.getFirst().isAlive() && residents.getFirst().isPersistenceRequired(), "missing or duplicate persistent resident");
        BlockPos neighbor = neighborDoor(level, start, hut);
        check(level.hasChunkAt(neighbor) && level.getBlockState(neighbor).is(BlockTags.WOODEN_DOORS), "load and verify vanilla neighbor door at " + neighbor.toShortString());
        return describe(hut) + " roadY=" + roadY + " neighborDoor=" + neighbor.toShortString() + " resident=" + residents.getFirst().getUUID();
    }

    static BlockPos neighborDoor(ServerLevel level, StructureStart start, PoolElementStructurePiece hut) {
        BlockPos closest = null;
        for (StructurePiece piece : start.getPieces()) {
            String name = location(piece);
            if (!name.startsWith("minecraft:village/") || !name.contains("/houses/")
                    || !(piece instanceof PoolElementStructurePiece house)) continue;
            var template = level.getStructureManager().get(Identifier.parse(name)).orElseThrow();
            var settings = new StructurePlaceSettings().setRotation(house.getRotation());
            for (var door : List.of(Blocks.OAK_DOOR, Blocks.SPRUCE_DOOR, Blocks.BIRCH_DOOR, Blocks.JUNGLE_DOOR, Blocks.ACACIA_DOOR, Blocks.DARK_OAK_DOOR)) {
                for (var info : template.filterBlocks(house.getPosition(), settings, door)) {
                    if (info.state().getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER
                            && (closest == null || info.pos().distSqr(hut.getPosition()) < closest.distSqr(hut.getPosition()))) closest = info.pos();
                }
            }
        }
        check(closest != null, "no vanilla neighboring house with a door");
        return closest;
    }

    static BlockPos at(PoolElementStructurePiece hut, int x, int y, int z) {
        return StructureTemplate.transform(new BlockPos(x, y, z), Mirror.NONE, hut.getRotation(), BlockPos.ZERO).offset(hut.getPosition());
    }

    static String describe(PoolElementStructurePiece hut) {
        BlockPos step = at(hut, 1, 0, 0);
        return "origin=" + hut.getPosition().toShortString() + " rotation=" + hut.getRotation() + " step=" + step.toShortString()
                + " door=" + at(hut, 1, 1, 1).toShortString() + " road=" + step.relative(hut.getRotation().rotate(Direction.NORTH)).toShortString();
    }

    static FlatLevelSource flat(ServerLevel level, ResourceKey<Biome> biome) {
        FlatLevelGeneratorSettings settings = new FlatLevelGeneratorSettings(Optional.empty(),
                level.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(biome), List.of());
        settings.getLayersInfo().add(new FlatLayerInfo(64, Blocks.DIRT));
        settings.getLayersInfo().add(new FlatLayerInfo(1, Blocks.GRASS_BLOCK));
        settings.updateLayers();
        return new FlatLevelSource(settings);
    }

    static String location(StructurePiece piece) {
        if (piece instanceof PoolElementStructurePiece pool) {
            Identifier id = VillageBuilding.location(pool.getElement());
            if (id != null) return id.toString();
        }
        return "";
    }

    private static List<PoolElementStructurePiece> huts(StructureStart start) {
        return start.getPieces().stream().filter(piece -> location(piece).equals(HUT.toString()))
                .map(PoolElementStructurePiece.class::cast).toList();
    }

    private static void check(boolean condition, String detail) {
        if (!condition) throw new IllegalStateException(detail);
    }
}
