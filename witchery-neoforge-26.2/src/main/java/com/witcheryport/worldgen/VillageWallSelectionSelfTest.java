package com.witcheryport.worldgen;

import com.witcheryport.Config;
import com.witcheryport.block.entity.WallGeneratorBlockEntity;
import com.witcheryport.registry.WitcheryBlocks;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.storage.TagValueInput;

public final class VillageWallSelectionSelfTest {
    private VillageWallSelectionSelfTest() {}
    public static int run(CommandSourceStack source) {
        var level = source.getLevel();
        var types = List.of("plains", "desert", "savanna", "snowy", "taiga");
        var biomes = List.of(Biomes.PLAINS, Biomes.DESERT, Biomes.SAVANNA, Biomes.SNOWY_PLAINS, Biomes.TAIGA);
        var context = StructurePieceSerializationContext.fromLevel(level);
        try {
            VillageWallSelection.Job fixture = null;
            for (int i = 0; i < types.size(); i++) {
                String type = types.get(i);
                var village = VillageHutSelfTest.village(level, type);
                var generator = VillageHutSelfTest.flat(level, biomes.get(i));
                var id = Identifier.withDefaultNamespace("village_" + type);
                var chunk = new ChunkPos(20, -17);
                int weak = 0, normal = 0, strong = 0;
                var fingerprints = new ArrayList<String>();
                var generatedFingerprints = new ArrayList<String>();
                var baselines = new ArrayList<StructureStart>();
                for (long seed = 0; seed < 16; seed++) {
                    var generated = VillageHutSelfTest.generate(level, village, generator, seed, chunk);
                    check(generated.isValid(), "invalid village " + type);
                    var base = new StructureStart(generated.getStructure(), chunk, 0, new PiecesContainer(generated.getPieces().stream()
                            .filter(p -> !(p instanceof VillageWallSelection.Piece)).toList()));
                    baselines.add(base);
                    generatedFingerprints.add(layout(generated));
                    check(select(level, base, id, generator, seed, chunk, 0, 1000) == base, "mode zero");
                    check(select(level, base, id, generator, seed, chunk, 2, 0) == base, "weight zero");
                    check(select(level, base, Identifier.parse("fixture:village_" + type), generator, seed, chunk, 2, 1000) == base, "foreign village");
                    var expected = select(level, base, id, generator, seed, chunk, Config.TOWN_WALL_MODE.get(), Config.TOWN_WALL_WEIGHT.get());
                    check(fingerprint(expected).equals(fingerprint(generated)), "generate hook disagrees with selection");
                    var mode1 = select(level, base, id, generator, seed, chunk, 1, 100);
                    var mode2 = select(level, base, id, generator, seed, chunk, 2, 100);
                    var max = select(level, base, id, generator, seed, chunk, 2, 1000);
                    weak += pieces(mode1).size(); normal += pieces(mode2).size(); strong += pieces(max).size();
                    fingerprints.add(fingerprint(max));
                    check(pieces(max).size() <= 1, "duplicate generator");
                    check(max.getPieces().subList(0, base.getPieces().size()).equals(base.getPieces()), "village layout changed");
                    if (!pieces(max).isEmpty()) {
                        var piece = pieces(max).getFirst();
                        check(select(level, max, id, generator, seed, chunk, 2, 1000) == max, "second selection");
                        check(piece.job().type().equals(type) && !piece.job().roads().isEmpty(), "missing job payload");
                        long exactStreetCount = base.getPieces().stream().filter(p -> VillageHutSelfTest.location(p).startsWith("minecraft:village/" + type + "/streets/")).count();
                        check(piece.job().roads().size() == exactStreetCount, "wrong road collection");
                        check(piece.marker().getX() == piece.getBoundingBox().minX()+1 && piece.marker().getY() == piece.getBoundingBox().minY()+1, "marker offset");
                        check(base.getPieces().stream().noneMatch(p -> VillageWallSelection.overlaps(p.getBoundingBox(), piece.getBoundingBox().minX(), piece.getBoundingBox().minZ())), "overlap with building");
                        var loaded = StructureStart.loadStaticStart(context, max.createTag(context, chunk), seed);
                        check(loaded != null && fingerprint(max).equals(fingerprint(loaded)), "structure NBT roundtrip");
                        fixture = piece.job();
                    }
                }
                for (int seed = 15; seed >= 0; seed--) check(fingerprint(select(level, baselines.get(seed), id, generator, seed, chunk, 2, 1000)).equals(fingerprints.get(seed)), "reverse generation order");
                for (int seed = 3; seed >= 0; seed--) check(layout(VillageHutSelfTest.generate(level, village, generator, seed, chunk)).equals(generatedFingerprints.get(seed)), "regenerated start changed");
                var abandoned = new StructureStart(village.value(), chunk, 0, new PiecesContainer(VillageHutSelfTest.abandonedPieces(level, type, generator)));
                check(select(level, abandoned, id, generator, 1729, chunk, 2, 1000) == abandoned, "abandoned village selected");
                check(strong > 0 && normal <= strong && weak <= 16, "selection distribution in " + type);
                final int a=weak,b=normal,c=strong;
                source.sendSuccess(() -> Component.literal("wall " + type + " mode1/100=" + a + " mode2/100=" + b + " mode2/1000=" + c), true);
            }
            check(fixture != null, "missing fixture job");
            // Execute the actual service piece in loaded empty air, then serialize and deserialize its block entity.
            BlockPos pos = BlockPos.containing(source.getPosition()).atY(level.getMaxY()-10);
            check(level.isLoaded(pos) && level.getBlockState(pos).isAir(), "fixture requires loaded empty sky at " + pos);
            var piece = new VillageWallSelection.Piece(pos.offset(-1,-1,-1), fixture);
            var clip = new BoundingBox(pos.getX()-1,pos.getY()-1,pos.getZ()-1,pos.getX()+1,pos.getY()+5,pos.getZ()+1);
            try {
                piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), RandomSource.create(1), clip, ChunkPos.containing(pos), pos);
                check(level.getBlockEntity(pos) instanceof WallGeneratorBlockEntity, "no service block entity placed");
                var entity = (WallGeneratorBlockEntity)level.getBlockEntity(pos);
                check(fixture.equals(entity.job()) && entity.status().equals("pending"), "not initialized");
                var block = level.getBlockState(pos);
                var tab = com.witcheryport.registry.WitcheryCreativeTabs.MAIN.get();
                tab.buildContents(new net.minecraft.world.item.CreativeModeTab.ItemDisplayParameters(level.enabledFeatures(), true, level.registryAccess()));
                check(net.minecraft.world.level.block.Block.getDrops(block, level, pos, entity).isEmpty() && block.getCloneItemStack(level, pos, true).isEmpty()
                        && tab.getSearchTabDisplayItems().stream().noneMatch(stack -> stack.is(block.getBlock().asItem())), "internal marker exposed");
                check(!entity.initialize(new VillageWallSelection.Job(BlockPos.ZERO, "other", "other", List.of())), "initialized twice");
                piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), RandomSource.create(2), clip, ChunkPos.containing(pos), pos);
                check(entity == level.getBlockEntity(pos) && fixture.equals(entity.job()), "repeated placement replaced job");
                var saved = entity.saveWithFullMetadata(level.registryAccess());
                var restored = new WallGeneratorBlockEntity(pos, WitcheryBlocks.ALL.get("wallgen").get().defaultBlockState());
                restored.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), saved));
                check(fixture.equals(restored.job()) && restored.status().equals("pending"), "block entity NBT roundtrip");
            } finally { level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState()); }
            source.sendSuccess(() -> Component.literal("Village wall select PASSED"), true);
            return 1;
        } catch (RuntimeException error) { source.sendFailure(Component.literal("Village wall select FAILED: " + error.getMessage())); return 0; }
    }

    public static int persistence(CommandSourceStack source, boolean resume) {
        var level = source.getLevel();
        BlockPos pos = BlockPos.containing(source.getPosition()).atY(level.getMaxY()-10);
        var job = new VillageWallSelection.Job(new BlockPos(-105,70,-201), "taiga", "minecraft:taiga",
                List.of(new VillageWallPlan.Road(-100,-200,-90,-198), new VillageWallPlan.Road(-92,-198,-90,-180)));
        try {
            check(level.isLoaded(pos), "fixture chunk not loaded");
            if (!resume) {
                check(level.getBlockState(pos).isAir(), "fixture position occupied");
                var piece = new VillageWallSelection.Piece(pos.offset(-1,-1,-1), job);
                piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), RandomSource.create(1),
                        piece.getBoundingBox(), ChunkPos.containing(pos), pos);
            }
            check(level.getBlockEntity(pos) instanceof WallGeneratorBlockEntity entity && job.equals(entity.job()), "saved job missing or changed");
            if (resume) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            source.sendSuccess(() -> Component.literal("Village wall " + (resume ? "resume" : "save") + " PASSED at " + pos.toShortString()), true);
            return 1;
        } catch (RuntimeException error) { source.sendFailure(Component.literal("Village wall persistence FAILED: " + error.getMessage())); return 0; }
    }

    private static String layout(StructureStart start) {
        return start.getPieces().stream().map(p -> VillageHutSelfTest.location(p) + ":" + p.getBoundingBox()).toList() + fingerprint(start);
    }

    private static StructureStart select(net.minecraft.server.level.ServerLevel level, StructureStart base, Identifier id,
                                         net.minecraft.world.level.chunk.ChunkGenerator generator, long seed, ChunkPos chunk, int mode, int weight) {
        return VillageWallSelection.select(base, id, level.registryAccess(), generator, generator.getBiomeSource(), level.getChunkSource().randomState(), level, seed, chunk, 0, mode, weight);
    }
    private static List<VillageWallSelection.Piece> pieces(StructureStart start) {
        return start.getPieces().stream().filter(VillageWallSelection.Piece.class::isInstance).map(VillageWallSelection.Piece.class::cast).toList();
    }
    private static String fingerprint(StructureStart start) {
        return pieces(start).stream().map(p -> p.marker().toShortString()+":"+p.job()).toList().toString();
    }
    private static void check(boolean value, String message) { if (!value) throw new IllegalStateException(message); }
}
