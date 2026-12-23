package com.witcheryport.worldgen;

import com.mojang.authlib.GameProfile;
import com.witcheryport.item.VampireBookItem;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.pools.alias.PoolAliasLookup;
import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.structures.JigsawStructure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

/** Exercises real village starts and the bookshop chest loot table. */
public final class VillageBookshopSelfTest {
    private static final Identifier TEMPLATE = Identifier.parse("witchery:village/bookshop");
    private static final ResourceKey<LootTable> LOOT = ResourceKey.create(Registries.LOOT_TABLE, Identifier.parse("witchery:chests/bookshop"));
    private static final String VAMPIRE_BOOK = "witchery:vampirebook";
    private static final String PAGE = "witchery:ingredient_vbookpage";
    private static final Set<String> DEFAULT_BOOKS = Set.of("minecraft:book", PAGE, "witchery:ingredient_bookoven",
            "witchery:ingredient_bookdistilling", "witchery:ingredient_bookcirclemagic", "witchery:ingredient_bookinfusions",
            "witchery:ingredient_bookherbology", "witchery:ingredient_bookbiomes", "witchery:ingredient_bookwands",
            "witchery:ingredient_bookburning", "witchery:bookbiomes2", "witchery:cauldronbook");

    private VillageBookshopSelfTest() {}

    public static int plan(CommandSourceStack source, boolean enabled) {
        ServerLevel level = source.getLevel();
        try {
            var types = List.of("plains", "desert", "savanna", "snowy", "taiga");
            var biomes = List.of(Biomes.PLAINS, Biomes.DESERT, Biomes.SAVANNA, Biomes.SNOWY_PLAINS, Biomes.TAIGA);
            for (int i = 0; i < types.size(); i++) {
                String type = types.get(i);
                var generator = VillageHutSelfTest.flat(level, biomes.get(i));
                var selected = VillageHutSelfTest.village(level, type);
                int homes = 0;
                for (long seed = 0; seed < 24; seed++) {
                    StructureStart start = VillageHutSelfTest.generate(level, selected, generator, seed, new ChunkPos(20, -17));
                    check(start.isValid(), "no vanilla village for " + type);
                    var shops = shops(start);
                    check(shops.size() <= 1, "normal village exceeded one bookshop");
                    boolean abandoned = VillageHutSelfTest.location(start.getPieces().getFirst()).contains("/zombie/");
                    check((enabled && !abandoned) || shops.isEmpty(), "bookshop in disabled or abandoned village");
                    if (!shops.isEmpty()) {
                        homes++;
                        VillageHutSelfTest.verifyPlan(level, start, shops.getFirst(), 4);
                    }
                }
                check(!enabled || homes > 0, "no bookshop generated in " + type + " in 24 seeds");
                check(VillageHutSelfTest.abandonedPieces(level, type, generator).stream()
                        .noneMatch(piece -> VillageHutSelfTest.location(piece).equals(TEMPLATE.toString())), "bookshop in forced abandoned " + type);
                String result = "Bookshop " + type + ": shops=" + homes + "/24";
                source.sendSuccess(() -> Component.literal(result), true);
            }
            largeVillage(source, enabled);
            source.sendSuccess(() -> Component.literal("Village bookshop plan PASSED"), true);
            return 1;
        } catch (RuntimeException error) {
            source.sendFailure(Component.literal("Village bookshop plan FAILED: " + error.getMessage()));
            return 0;
        }
    }

    private static void largeVillage(CommandSourceStack source, boolean enabled) {
        ServerLevel level = source.getLevel();
        var generator = VillageHutSelfTest.flat(level, Biomes.PLAINS);
        var pool = level.registryAccess().lookupOrThrow(Registries.TEMPLATE_POOL)
                .getOrThrow(ResourceKey.create(Registries.TEMPLATE_POOL, Identifier.withDefaultNamespace("village/plains/town_centers")));
        var village = VillageHutSelfTest.village(level, "plains");
        ChunkPos chunk = new ChunkPos(20, -17);
        int one = 0;
        int two = 0;
        for (long seed = 0; seed < 32; seed++) {
            var context = new Structure.GenerationContext(level.registryAccess(), generator, generator.getBiomeSource(),
                    level.getChunkSource().randomState(), level.getStructureManager(), seed, chunk, level, b -> true);
            var stub = JigsawPlacement.addPieces(context, pool, Optional.empty(), 8, new BlockPos(320, 0, -272), true,
                    Optional.of(Heightmap.Types.WORLD_SURFACE_WG), new JigsawStructure.MaxDistance(112), PoolAliasLookup.EMPTY,
                    JigsawStructure.DEFAULT_DIMENSION_PADDING, JigsawStructure.DEFAULT_LIQUID_SETTINGS).orElseThrow();
            StructureStart start = new StructureStart(village.value(), chunk, 0, stub.getPiecesBuilder().build());
            var shops = shops(start);
            check(shops.size() <= 2 && (enabled || shops.isEmpty()), "large village exceeded bookshop allowance");
            if (shops.size() == 1) one++;
            if (shops.size() == 2) two++;
            for (var shop : shops) VillageHutSelfTest.verifyPlan(level, start, shop, 4);
        }
        check(!enabled || one > 0 && two > 0, "large village sample did not exercise both shop counts");
        String result = "Bookshop large: one=" + one + "/32 two=" + two + "/32";
        source.sendSuccess(() -> Component.literal(result), true);
    }

    public static int loot(CommandSourceStack source, boolean empty) {
        return loot(source, empty ? Set.of("minecraft:book", PAGE) : DEFAULT_BOOKS, empty ? 6.0 / 7 : 6.0 / 18);
    }

    public static int customLoot(CommandSourceStack source) {
        return loot(source, Set.of("minecraft:book", PAGE, "witchery:ingredient_bookoven",
                "witchery:ingredient_bookburning", "minecraft:enchanted_book"), 6.0 / 11);
    }

    private static int loot(CommandSourceStack source, Set<String> allowed, double expected) {
        ServerLevel level = source.getLevel();
        try {
            var table = level.getServer().reloadableRegistries().getLootTable(LOOT);
            var params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.ZERO).create(LootContextParamSets.CHEST);
            var seen = new HashSet<String>();
            var rolls = new HashSet<Integer>();
            var random = RandomSource.create(1729);
            int pageCount = 0;
            int total = 0;
            for (int sample = 0; sample < 512; sample++) {
                var stacks = table.getRandomItems(params, RandomSource.create(random.nextLong()));
                int guaranteed = 0;
                for (var stack : stacks) {
                    String id = id(stack);
                    check(stack.getCount() == 1, "wrong count for " + id);
                    if (id.equals(VAMPIRE_BOOK)) guaranteed++;
                    else {
                        check(allowed.contains(id), "unexpected book " + id);
                        seen.add(id);
                        total++;
                        if (id.equals(PAGE)) pageCount++;
                    }
                }
                check(guaranteed == 1 && stacks.size() >= 6 && stacks.size() <= 11, "missing additional vampire book or wrong number of chest rolls");
                rolls.add(stacks.size() - 1);
            }
            check(seen.equals(allowed) && rolls.size() == 6, "wrong loot outcomes " + seen + ", rolls=" + rolls);
            double ratio = (double)pageCount / total;
            check(Math.abs(ratio - expected) < 0.04, "wrong page weight: " + ratio);
            String result = "Bookshop loot PASSED: 5–10 rolls plus vampire book, pages=" + pageCount + "/" + total + ", items=" + seen;
            source.sendSuccess(() -> Component.literal(result), true);
            return 1;
        } catch (RuntimeException error) {
            source.sendFailure(Component.literal("Bookshop loot FAILED: " + error.getMessage()));
            return 0;
        }
    }

    public static int fixture(CommandSourceStack source, String mode) {
        ServerLevel level = source.getLevel();
        try {
            var generator = level.getChunkSource().getGenerator();
            check(generator instanceof FlatLevelSource, "use a disposable plains flat world with structures off");
            ChunkPos chunk = ChunkPos.containing(BlockPos.containing(source.getPosition()));
            FixturePlan plan = fixturePlan(level, generator, chunk);
            var shop = plan.shop();
            if (mode.equals("place")) {
                BoundingBox box = plan.start().getBoundingBox();
                check(level.hasChunksAt(new BlockPos(box.minX(), box.minY(), box.minZ()), new BlockPos(box.maxX(), box.maxY(), box.maxZ())), "load all fixture chunks " + box);
                check(level.getBlockState(at(shop, 2, 1, 4)).isAir(), "fixture is occupied");
                for (int x = box.minX() >> 4; x <= box.maxX() >> 4; x++) for (int z = box.minZ() >> 4; z <= box.maxZ() >> 4; z++) {
                    ChunkPos part = new ChunkPos(x, z);
                    BoundingBox clip = new BoundingBox(part.getMinBlockX(), level.getMinY(), part.getMinBlockZ(),
                            part.getMaxBlockX(), level.getMaxY(), part.getMaxBlockZ());
                    plan.start().placeInChunk(level, level.structureManager(), generator, RandomSource.create(plan.seed()), clip, part);
                }
            } else verifyLayout(level, shop, mode);
            String result = "Bookshop fixture " + mode + " PASSED: plan seed=" + plan.seed() + " chunk=" + chunk + " " + describe(shop);
            source.sendSuccess(() -> Component.literal(result), true);
            return 1;
        } catch (RuntimeException error) {
            source.sendFailure(Component.literal("Bookshop fixture " + mode + " FAILED: " + error.getMessage()));
            return 0;
        }
    }

    private static FixturePlan fixturePlan(ServerLevel level, ChunkGenerator generator, ChunkPos chunk) {
        var selected = VillageHutSelfTest.village(level, "plains");
        for (long seed = 0; seed < 100; seed++) {
            var candidate = VillageHutSelfTest.generate(level, selected, generator, seed, chunk);
            if (!candidate.isValid() || shops(candidate).size() != 1) continue;
            var shop = shops(candidate).getFirst();
            if (!ChunkPos.containing(at(shop, 3, 3, 5)).equals(ChunkPos.containing(at(shop, 6, 3, 5)))) {
                VillageHutSelfTest.verifyPlan(level, candidate, shop, 4);
                return new FixturePlan(seed, candidate, shop);
            }
        }
        throw new IllegalStateException("could not find a village with frame row across chunks");
    }

    private record FixturePlan(long seed, StructureStart start, PoolElementStructurePiece shop) {}

    public static int inspect(CommandSourceStack source, String mode) {
        ServerLevel level = source.getLevel();
        ChunkPos chunk = ChunkPos.containing(BlockPos.containing(source.getPosition()));
        try {
            var loaded = level.getChunkSource().getChunkNow(chunk.x(), chunk.z());
            check(loaded != null, "load village start chunk first");
            var registry = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
            var start = loaded.getAllStarts().entrySet().stream()
                    .filter(entry -> registry.getKey(entry.getKey()) != null && registry.getKey(entry.getKey()).getPath().startsWith("village_"))
                    .map(Map.Entry::getValue).filter(StructureStart::isValid).findFirst().orElseThrow(() -> new IllegalStateException("no village start in " + chunk));
            var shops = shops(start);
            if (mode.equals("absent")) {
                check(shops.isEmpty(), "village unexpectedly contains bookshop");
                source.sendSuccess(() -> Component.literal("Bookshop absent PASSED: chunk=" + chunk), true);
                return 1;
            }
            check(shops.size() == 1, "village has " + shops.size() + " bookshops");
            var shop = shops.getFirst();
            VillageHutSelfTest.verifyPlan(level, start, shop, 4);
            if (!mode.equals("inspect")) verifyLayout(level, shop, mode);
            String result = "Bookshop " + mode + " PASSED: " + describe(shop);
            source.sendSuccess(() -> Component.literal(result), true);
            return 1;
        } catch (RuntimeException error) {
            source.sendFailure(Component.literal("Bookshop " + mode + " FAILED: " + error.getMessage()));
            return 0;
        }
    }

    private static void verifyLayout(ServerLevel level, PoolElementStructurePiece shop, String mode) {
        BoundingBox box = shop.getBoundingBox();
        BlockPos min = new BlockPos(box.minX(), box.minY(), box.minZ());
        BlockPos max = new BlockPos(box.maxX(), box.maxY(), box.maxZ());
        check(level.hasChunksAt(min, max), "load all shop chunks " + box);
        var step = level.getBlockState(at(shop, 4, 0, 0));
        check(step.is(Blocks.COBBLESTONE_STAIRS) && step.getValue(BlockStateProperties.HORIZONTAL_FACING) == shop.getRotation().rotate(Direction.SOUTH), "missing or reversed stairs");
        check(level.getBlockState(at(shop, 6, 1, 3)).isAir() && level.getBlockState(at(shop, 6, 2, 3)).isAir(), "blocked porch entrance");
        for (int x = 1; x <= 8; x++) for (int z = 1; z <= 6; z++) {
            BlockPos floor = at(shop, x, 0, z);
            check(level.getBlockState(floor).is(x >= 2 && x <= 7 && z >= 2 && z <= 5 ? Blocks.OAK_PLANKS : Blocks.COBBLESTONE)
                    && level.getBlockState(floor.below()).isFaceSturdy(level, floor.below(), Direction.UP), "unsupported or missing floor at " + floor);
        }
        boolean resumed = mode.equals("resume");
        var frames = level.getEntitiesOfClass(ItemFrame.class, AABB.encapsulatingFullBlocks(min, max));
        check(frames.size() == (resumed ? 3 : 4), "wrong frame count " + frames.size());
        var direction = shop.getRotation().rotate(Direction.NORTH);
        boolean empty = mode.equals("empty_verify") || mode.equals("empty_save");
        var allowed = empty ? Set.of("minecraft:book", PAGE) : DEFAULT_BOOKS;
        for (int x = 3; x <= 6; x++) {
            BlockPos anchor = at(shop, x, 3, 5);
            var matches = frames.stream().filter(frame -> frame.getPos().equals(anchor)).toList();
            if (resumed && x == 3) check(matches.isEmpty(), "removed frame returned");
            else {
                check(matches.size() == 1, "missing or duplicate frame at " + anchor);
                var frame = matches.getFirst();
                check(frame.getDirection() == direction && frame.survives() && frame.getItem().getCount() == 1
                        && allowed.contains(id(frame.getItem())), "invalid hanging frame at " + anchor);
            }
        }
        check(level.getBlockEntity(at(shop, 2, 1, 4)) instanceof ChestBlockEntity, "missing chest");
        var chest = (ChestBlockEntity)level.getBlockEntity(at(shop, 2, 1, 4));
        if (resumed) {
            check(chest.getLootTable() == null && id(chest.getItem(0)).equals(VAMPIRE_BOOK) && VampireBookItem.pages(chest.getItem(0)) == 1, "modified book or chest lost");
            for (int i = 1; i < chest.getContainerSize(); i++) check(chest.getItem(i).isEmpty(), "chest refilled");
        } else {
            check(LOOT.equals(chest.getLootTable()), "wrong or opened chest loot");
            if (mode.endsWith("save")) {
                var player = FakePlayerFactory.get(level, new GameProfile(UUID.fromString("8e0029ae-527c-48af-a25d-1c98ef7d0cf5"), "BookshopTest"));
                player.snapTo(chest.getBlockPos().getX() + 0.5, chest.getBlockPos().getY(), chest.getBlockPos().getZ() + 0.5, 0, 0);
                ItemStack book = ItemStack.EMPTY;
                ItemStack page = ItemStack.EMPTY;
                int regular = 0;
                int guaranteed = 0;
                for (int slot = 0; slot < chest.getContainerSize(); slot++) {
                    ItemStack stack = chest.removeItem(slot, 64);
                    if (stack.isEmpty()) continue;
                    if (id(stack).equals(VAMPIRE_BOOK)) { book = stack; guaranteed += stack.getCount(); }
                    else {
                        check(allowed.contains(id(stack)), "unexpected chest item " + id(stack));
                        regular += stack.getCount();
                        if (id(stack).equals(PAGE)) page = stack;
                    }
                }
                check(regular >= 5 && regular <= 10 && guaranteed == 1 && VampireBookItem.pages(book) == 0, "wrong real chest rolls");
                check(!page.isEmpty(), "fixture needs a page from the chest");
                int oldCount = page.getCount();
                player.setItemInHand(InteractionHand.MAIN_HAND, book);
                player.setItemInHand(InteractionHand.OFF_HAND, page);
                book.getItem().use(level, player, InteractionHand.MAIN_HAND);
                check(VampireBookItem.pages(book) == 1 && page.getCount() == oldCount - 1, "page insertion failed");
                player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                book.getItem().use(level, player, InteractionHand.MAIN_HAND);
                check(VampireBookItem.pages(book) == 1, "reading without page changed count");
                chest.setItem(0, book.copy());
                chest.setChanged();
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                var frame = frames.stream().filter(f -> f.getPos().equals(at(shop, 3, 3, 5))).findFirst().orElseThrow();
                boolean creative = player.getAbilities().instabuild;
                player.getAbilities().instabuild = true;
                try {
                    frame.hurtServer(level, level.damageSources().playerAttack(player), 1.0F);
                    if (!frame.isRemoved()) frame.hurtServer(level, level.damageSources().playerAttack(player), 1.0F);
                    check(frame.isRemoved(), "frame break failed");
                } finally {
                    player.getAbilities().instabuild = creative;
                }
            }
        }
        org.slf4j.LoggerFactory.getLogger(VillageBookshopSelfTest.class).info("Bookshop {} frames={}", mode,
                frames.stream().filter(frame -> !frame.isRemoved()).map(frame -> frame.getPos().toShortString() + "=" + frame.getUUID()).toList());
    }

    private static String id(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    private static BlockPos at(PoolElementStructurePiece shop, int x, int y, int z) {
        return VillageHutSelfTest.at(shop, x, y, z);
    }

    private static String describe(PoolElementStructurePiece shop) {
        return "origin=" + shop.getPosition().toShortString() + " rotation=" + shop.getRotation()
                + " chest=" + at(shop, 2, 1, 4).toShortString() + " frames=" + at(shop, 3, 3, 5).toShortString() + " through " + at(shop, 6, 3, 5).toShortString();
    }

    private static List<PoolElementStructurePiece> shops(StructureStart start) {
        return start.getPieces().stream().filter(piece -> VillageHutSelfTest.location(piece).equals(TEMPLATE.toString()))
                .map(PoolElementStructurePiece.class::cast).toList();
    }

    private static void check(boolean condition, String detail) {
        if (!condition) throw new IllegalStateException(detail);
    }
}
