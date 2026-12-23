package com.witcheryport.worldgen;

import com.mojang.authlib.GameProfile;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryVillagers;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement;
import net.minecraft.world.level.levelgen.structure.pools.alias.PoolAliasLookup;
import net.minecraft.world.level.levelgen.structure.structures.JigsawStructure;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

/** Village layout and real vanilla merchant transaction regressions. */
public final class VillageApothecarySelfTest {
    private static final Identifier TEMPLATE = Identifier.parse("witchery:village/apothecary");
    private static final ResourceKey<VillagerProfession> PROFESSION = ResourceKey.create(Registries.VILLAGER_PROFESSION, Identifier.parse("witchery:apothecary"));
    private static final ResourceKey<LootTable> LOOT = ResourceKey.create(Registries.LOOT_TABLE, Identifier.parse("witchery:chests/apothecary"));
    private static final Map<String, List<Integer>> EXPECTED = Map.of(
            "witchery:ingredient_dogtongue", List.of(2, 2), "witchery:ingredient_batwool", List.of(1, 3),
            "witchery:ingredient_spectraldust", List.of(4, 1), "witchery:garlic", List.of(5, 1),
            "witchery:ingredient_artichoke", List.of(6, 1), "minecraft:poppy", List.of(7, 5),
            "minecraft:slime_ball", List.of(8, 1), "minecraft:clay_ball", List.of(3, 5));
    private static final Map<String, Integer> LOOT_MAX = Map.ofEntries(
            Map.entry("minecraft:diamond", 2), Map.entry("minecraft:glass_bottle", 10), Map.entry("minecraft:gold_ingot", 3),
            Map.entry("minecraft:bread", 3), Map.entry("minecraft:apple", 3), Map.entry("witchery:ingredient_batwool", 5),
            Map.entry("witchery:ingredient_dogtongue", 5), Map.entry("witchery:ingredient_berriesrowan", 5),
            Map.entry("witchery:ingredient_spectraldust", 1), Map.entry("witchery:ingredient_mutandis", 5),
            Map.entry("minecraft:clay_ball", 10), Map.entry("minecraft:skeleton_skull", 1), Map.entry("minecraft:oak_sapling", 7),
            Map.entry("witchery:divinerwater", 1), Map.entry("witchery:poppet_voodoo", 1), Map.entry("witchery:poppet_protectfire", 1));

    private VillageApothecarySelfTest() {}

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
                    check(shops.size() <= 1, "normal village exceeded one apothecary");
                    boolean abandoned = VillageHutSelfTest.location(start.getPieces().getFirst()).contains("/zombie/");
                    check((enabled && !abandoned) || shops.isEmpty(), "shop generated in disabled or abandoned village");
                    if (!shops.isEmpty()) {
                        homes++;
                        VillageHutSelfTest.verifyPlan(level, start, shops.getFirst());
                    }
                }
                check(!enabled || homes > 0, "no apothecary generated in " + type + " in 24 seeds");
                check(VillageHutSelfTest.abandonedPieces(level, type, generator).stream()
                        .noneMatch(piece -> VillageHutSelfTest.location(piece).equals(TEMPLATE.toString())), "shop in forced abandoned " + type);
                String result = "Apothecary " + type + ": shops=" + homes + "/24";
                source.sendSuccess(() -> Component.literal(result), true);
            }
            largeVillage(source, enabled);
            source.sendSuccess(() -> Component.literal("Village apothecary plan PASSED: five biomes, abandoned starts and large village cap"), true);
            return 1;
        } catch (RuntimeException error) {
            source.sendFailure(Component.literal("Village apothecary plan FAILED: " + error.getMessage()));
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
            check(shops.size() <= 2 && (enabled || shops.isEmpty()), "large village exceeded apothecary allowance");
            if (shops.size() == 1) one++;
            if (shops.size() == 2) two++;
            for (var shop : shops) VillageHutSelfTest.verifyPlan(level, start, shop);
        }
        check(!enabled || one > 0 && two > 0, "large village sample did not exercise both shop counts");
        String result = "Apothecary large: one=" + one + "/32 two=" + two + "/32";
        source.sendSuccess(() -> Component.literal(result), true);
    }

    public static int trades(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        Villager merchant = null;
        Villager cleric = null;
        try {
            var professions = level.registryAccess().lookupOrThrow(Registries.VILLAGER_PROFESSION);
            check(professions.get(PROFESSION).isPresent(), "apothecary profession missing");
            merchant = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
            cleric = EntityTypes.VILLAGER.create(level, EntitySpawnReason.COMMAND);
            check(merchant != null && cleric != null, "could not construct villagers");
            merchant.setVillagerData(merchant.getVillagerData().withProfession(level.registryAccess(), PROFESSION));
            cleric.setVillagerData(cleric.getVillagerData().withProfession(level.registryAccess(), VillagerProfession.CLERIC));
            verifyOffers(merchant);
            check(cleric.getOffers().size() == 2 && cleric.getOffers().stream().anyMatch(offer -> offer.getResult().is(Items.REDSTONE))
                    && cleric.getOffers().stream().anyMatch(offer -> offer.getResult().is(Items.EMERALD)), "vanilla cleric lost its offers");
            merchant.snapTo(source.getPosition().x, source.getPosition().y, source.getPosition().z, 0, 0);
            purchase(level, merchant);
            verifyLoot(level);
            source.sendSuccess(() -> Component.literal("Apothecary trades PASSED: eight prices, two tongues for two emeralds, one emerald refused, vanilla cleric, all sixteen loot entries and 2–5 rolls"), true);
            return 1;
        } catch (RuntimeException error) {
            source.sendFailure(Component.literal("Apothecary trades FAILED: " + error.getMessage()));
            return 0;
        } finally {
            if (merchant != null) merchant.discard();
            if (cleric != null) cleric.discard();
        }
    }

    private static void verifyOffers(Villager merchant) {
        var offers = merchant.getOffers();
        check(offers.size() == EXPECTED.size(), "expected eight offers, got " + offers.size());
        var registry = net.minecraft.core.registries.BuiltInRegistries.ITEM;
        var seen = new java.util.HashSet<String>();
        for (var offer : offers) {
            String result = registry.getKey(offer.getResult().getItem()).toString();
            var expected = EXPECTED.get(result);
            check(expected != null && seen.add(result) && offer.getCostA().is(Items.EMERALD)
                    && offer.getCostA().getCount() == expected.getFirst() && offer.getResult().getCount() == expected.getLast()
                    && offer.getCostB().isEmpty(), "wrong or duplicate trade for " + result);
        }
    }

    private static void purchase(ServerLevel level, Villager merchant) {
        var player = FakePlayerFactory.get(level, new GameProfile(UUID.fromString("98ac425e-6905-4043-853f-97cf3d9fa03b"), "ApothecaryTest"));
        var inventory = player.getInventory();
        inventory.clearContent();
        player.snapTo(merchant.getX(), merchant.getY(), merchant.getZ(), 0, 0);
        AABB area = merchant.getBoundingBox().inflate(3);
        var before = new HashSet<>(level.getEntitiesOfClass(ExperienceOrb.class, area));
        merchant.setTradingPlayer(player);
        var menu = new MerchantMenu(1, inventory, merchant);
        try {
            var dog = merchant.getOffers().stream().filter(offer -> net.minecraft.core.registries.BuiltInRegistries.ITEM
                    .getKey(offer.getResult().getItem()).toString().equals("witchery:ingredient_dogtongue")).findFirst().orElseThrow();
            int previousUses = dog.getUses();
            menu.setSelectionHint(merchant.getOffers().indexOf(dog));
            menu.getSlot(0).set(new ItemStack(Items.EMERALD, 2));
            ItemStack result = menu.quickMoveStack(player, 2);
            check(ItemStack.isSameItem(result, dog.getResult()) && result.getCount() == 2 && menu.getSlot(0).getItem().isEmpty()
                    && inventory.countItem(dog.getResult().getItem()) == 2 && dog.getUses() == previousUses + 1, "wrong purchase result or payment");
            int used = dog.getUses();
            menu.getSlot(0).set(new ItemStack(Items.EMERALD));
            // Vanilla's first offer can fall back to another affordable offer. It must never give the two tongues.
            check(!dog.satisfiedBy(new ItemStack(Items.EMERALD), ItemStack.EMPTY)
                    && !ItemStack.isSameItem(menu.getSlot(2).getItem(), dog.getResult())
                    && menu.getSlot(0).getItem().getCount() == 1 && dog.getUses() == used, "one emerald accepted for two tongues");
        } finally {
            menu.getSlot(0).set(ItemStack.EMPTY);
            merchant.setTradingPlayer(null);
            inventory.clearContent();
            for (var orb : level.getEntitiesOfClass(ExperienceOrb.class, area)) if (!before.contains(orb)) orb.discard();
        }
    }

    private static void verifyLoot(ServerLevel level) {
        LootTable table = level.getServer().reloadableRegistries().getLootTable(LOOT);
        var params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.ZERO).create(LootContextParamSets.CHEST);
        var seen = new HashSet<String>();
        var rollCounts = new HashSet<Integer>();
        RandomSource samples = RandomSource.create(1729);
        for (int sample = 0; sample < 512; sample++) {
            var rolled = table.getRandomItems(params, RandomSource.create(samples.nextLong()));
            check(rolled.size() >= 2 && rolled.size() <= 5, "wrong number of chest rolls");
            rollCounts.add(rolled.size());
            for (ItemStack stack : rolled) {
                String item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
                Integer max = LOOT_MAX.get(item);
                int min = item.equals("minecraft:clay_ball") ? 4 : item.equals("minecraft:oak_sapling") ? 3 : 1;
                check(max != null && stack.getCount() >= min && stack.getCount() <= max, "wrong chest loot " + item + " x" + stack.getCount());
                seen.add(item);
            }
        }
        var missing = new HashSet<>(LOOT_MAX.keySet());
        missing.removeAll(seen);
        check(missing.isEmpty() && rollCounts.size() == 4, "missing loot " + missing + ", observed roll counts " + rollCounts);
    }

    /** Assemble a real village on a disposable flat world, selecting a chunk-crossing shop. */
    public static int place(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        try {
            var generator = level.getChunkSource().getGenerator();
            check(generator instanceof FlatLevelSource, "use a disposable plains flat world with structures off");
            ChunkPos chunk = ChunkPos.containing(BlockPos.containing(source.getPosition()));
            FixturePlan plan = fixturePlan(level, generator, chunk);
            StructureStart start = plan.start();
            PoolElementStructurePiece shop = plan.shop();
            VillageHutSelfTest.verifyPlan(level, start, shop);
            BoundingBox box = start.getBoundingBox();
            BlockPos min = new BlockPos(box.minX(), box.minY(), box.minZ());
            BlockPos max = new BlockPos(box.maxX(), box.maxY(), box.maxZ());
            check(level.hasChunksAt(min, max), "load all fixture chunks " + min.toShortString() + " through " + max.toShortString());
            check(level.getBlockState(at(shop, 6, 1, 5)).isAir(), "fixture is occupied");
            for (int x = box.minX() >> 4; x <= box.maxX() >> 4; x++) for (int z = box.minZ() >> 4; z <= box.maxZ() >> 4; z++) {
                ChunkPos part = new ChunkPos(x, z);
                BoundingBox clip = new BoundingBox(part.getMinBlockX(), level.getMinY(), part.getMinBlockZ(),
                        part.getMaxBlockX(), level.getMaxY(), part.getMaxBlockZ());
                start.placeInChunk(level, level.structureManager(), generator, RandomSource.create(plan.seed()), clip, part);
            }
            // ServerLevel queues point-of-interest updates after setBlock, so verify the POI on a later tick.
            Fixture fixture = verifyLayout(level, start, shop, false);
            String result = "Apothecary fixture placed: plan seed=" + plan.seed() + " chunk=" + chunk + " " + describe(shop) + " resident=" + fixture.merchant().getUUID();
            source.sendSuccess(() -> Component.literal(result), true);
            return 1;
        } catch (RuntimeException error) {
            source.sendFailure(Component.literal("Apothecary fixture FAILED: " + error.getMessage()));
            return 0;
        }
    }

    public static int verifyFixture(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        try {
            var generator = level.getChunkSource().getGenerator();
            check(generator instanceof FlatLevelSource, "use the placed flat fixture");
            ChunkPos chunk = ChunkPos.containing(BlockPos.containing(source.getPosition()));
            FixturePlan plan = fixturePlan(level, generator, chunk);
            Fixture fixture = verifyLayout(level, plan.start(), plan.shop(), true);
            String result = "Apothecary fixture PASSED: plan seed=" + plan.seed() + " chunk=" + chunk + " " + describe(plan.shop()) + " resident=" + fixture.merchant().getUUID();
            source.sendSuccess(() -> Component.literal(result), true);
            return 1;
        } catch (RuntimeException error) {
            source.sendFailure(Component.literal("Apothecary fixture FAILED: " + error.getMessage()));
            return 0;
        }
    }

    private static FixturePlan fixturePlan(ServerLevel level, ChunkGenerator generator, ChunkPos chunk) {
        var selected = VillageHutSelfTest.village(level, "plains");
        for (long seed = 0; seed < 100; seed++) {
            var candidate = VillageHutSelfTest.generate(level, selected, generator, seed, chunk);
            if (!candidate.isValid() || shops(candidate).size() != 1) continue;
            var shop = shops(candidate).getFirst();
            BoundingBox box = shop.getBoundingBox();
            if ((box.minX() >> 4) != (box.maxX() >> 4) || (box.minZ() >> 4) != (box.maxZ() >> 4)) return new FixturePlan(seed, candidate, shop);
        }
        throw new IllegalStateException("could not choose a fixture village with a cross-chunk shop");
    }

    private record FixturePlan(long seed, StructureStart start, PoolElementStructurePiece shop) {}

    public static int inspect(CommandSourceStack source, String mode) {
        ServerLevel level = source.getLevel();
        ChunkPos chunk = ChunkPos.containing(BlockPos.containing(source.getPosition()));
        try {
            var loaded = level.getChunkSource().getChunkNow(chunk.x(), chunk.z());
            check(loaded != null, "load village start chunk first");
            var registry = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
            StructureStart start = loaded.getAllStarts().entrySet().stream()
                    .filter(entry -> registry.getKey(entry.getKey()) != null && registry.getKey(entry.getKey()).getPath().startsWith("village_"))
                    .map(Map.Entry::getValue).filter(StructureStart::isValid).findFirst().orElseThrow(() -> new IllegalStateException("no village start in " + chunk));
            var shops = shops(start);
            if (mode.equals("absent")) {
                check(shops.isEmpty(), "village unexpectedly contains apothecary");
                check(start.getPieces().stream().anyMatch(piece -> VillageHutSelfTest.location(piece).startsWith("minecraft:village/")
                        && VillageHutSelfTest.location(piece).contains("/houses/")), "lost vanilla houses");
                source.sendSuccess(() -> Component.literal("Apothecary absent PASSED: chunk=" + chunk), true);
                return 1;
            }
            check(shops.size() == 1, "village has " + shops.size() + " apothecaries");
            PoolElementStructurePiece shop = shops.getFirst();
            VillageHutSelfTest.verifyPlan(level, start, shop);
            String description = describe(shop) + " neighborDoor=" + VillageHutSelfTest.neighborDoor(level, start, shop).toShortString();
            if (mode.equals("inspect")) {
                source.sendSuccess(() -> Component.literal("Apothecary plan: " + description), true);
                return 1;
            }
            Fixture fixture = verifyLayout(level, start, shop, true);
            Villager merchant = fixture.merchant();
            ChestBlockEntity chest = fixture.chest();
            if (mode.equals("save")) {
                check(LOOT.equals(chest.getLootTable()), "generated chest loot missing or already opened");
                int count = 0;
                for (int slot = 0; slot < chest.getContainerSize(); slot++) {
                    ItemStack stack = chest.getItem(slot);
                    if (!stack.isEmpty()) check(LOOT_MAX.containsKey(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()), "unexpected loot");
                    count += stack.getCount();
                    chest.removeItem(slot, 64);
                }
                chest.setChanged();
                check(count > 0 && chest.getLootTable() == null && chest.isEmpty(), "chest did not unpack and drain");
                purchase(level, merchant);
            } else if (mode.equals("resume")) {
                check(chest.getLootTable() == null && chest.isEmpty(), "chest refilled after restart");
            } else if (mode.equals("work") || mode.equals("restocked")) {
                check(merchant.getBrain().getMemory(MemoryModuleType.JOB_SITE)
                        .filter(pos -> pos.dimension().equals(level.dimension()) && pos.pos().equals(fixture.workstation())).isPresent(), "worker has not claimed its distillery");
                if (mode.equals("restocked")) check(dogOffer(merchant).getUses() == 0, "dog tongue stock has not been restored");
            } else if (mode.equals("exhaust")) {
                var dog = dogOffer(merchant);
                while (!dog.isOutOfStock()) purchase(level, merchant);
                check(dog.isOutOfStock(), "trade did not exhaust");
            }
            String result = "Apothecary " + mode + " PASSED: " + description + " resident=" + merchant.getUUID() + " dogUses=" + dogOffer(merchant).getUses();
            source.sendSuccess(() -> Component.literal(result), true);
            return 1;
        } catch (RuntimeException error) {
            source.sendFailure(Component.literal("Apothecary " + mode + " FAILED: " + error.getMessage()));
            return 0;
        }
    }

    private static net.minecraft.world.item.trading.MerchantOffer dogOffer(Villager merchant) {
        return merchant.getOffers().stream().filter(offer -> net.minecraft.core.registries.BuiltInRegistries.ITEM
                .getKey(offer.getResult().getItem()).toString().equals("witchery:ingredient_dogtongue")).findFirst().orElseThrow();
    }

    private static Fixture verifyLayout(ServerLevel level, StructureStart start, PoolElementStructurePiece shop, boolean checkPoi) {
        BoundingBox box = shop.getBoundingBox();
        BlockPos min = new BlockPos(box.minX(), box.minY(), box.minZ());
        BlockPos max = new BlockPos(box.maxX(), box.maxY(), box.maxZ());
        check(level.hasChunksAt(min.offset(-1, 0, -1), max.offset(1, 0, 1)), "load shop and road");
        BlockPos step = at(shop, 1, 0, 0);
        var stairs = level.getBlockState(step);
        check(stairs.is(Blocks.COBBLESTONE_STAIRS) && stairs.getValue(BlockStateProperties.HORIZONTAL_FACING) == shop.getRotation().rotate(Direction.SOUTH), "missing or reversed entrance stair");
        var door = level.getBlockState(at(shop, 1, 1, 1));
        var upper = level.getBlockState(at(shop, 1, 2, 1));
        check(door.is(Blocks.OAK_DOOR) && upper.is(Blocks.OAK_DOOR)
                && door.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER
                && upper.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER
                && door.getValue(BlockStateProperties.HORIZONTAL_FACING) == shop.getRotation().rotate(Direction.SOUTH), "wrong entrance door");
        check(level.getBlockState(at(shop, 1, 1, 2)).isAir() && level.getBlockState(at(shop, 1, 2, 2)).isAir(), "entrance blocked");
        for (int x = 0; x < 9; x++) for (int z = 1; z <= 6; z++) {
            BlockPos floor = at(shop, x, 0, z);
            check((x == 7 && z == 2 ? level.getBlockState(floor).is(Blocks.CHEST) : level.getBlockState(floor).is(Blocks.COBBLESTONE))
                    && level.getBlockState(floor.below()).isFaceSturdy(level, floor.below(), Direction.UP), "unsupported or missing floor at " + floor);
        }
        check(level.getBlockState(at(shop, 7, 1, 2)).is(Blocks.WATER_CAULDRON)
                && level.getBlockState(at(shop, 7, 1, 2)).getValue(BlockStateProperties.LEVEL_CAULDRON) == 3
                && level.getBlockState(at(shop, 5, 1, 3)).is(Blocks.BIRCH_SLAB)
                && level.getBlockState(at(shop, 5, 2, 2)).is(Blocks.POTTED_CACTUS), "missing apothecary furniture");
        check(level.getBlockEntity(at(shop, 1, 3, 0)) instanceof SignBlockEntity sign
                && sign.getFrontText().getMessage(1, false).getString().equals(Component.translatable("witchery.structure.apothecary.name").getString()), "missing sign");
        check(level.getBlockState(at(shop, 5, 2, 1)).is(Blocks.GLASS_PANE)
                && level.getBlockState(at(shop, 4, 8, 3)).is(Blocks.OAK_STAIRS), "missing window or pitched roof");
        BlockPos work = at(shop, 6, 1, 5);
        check(level.getBlockState(work).is(WitcheryBlocks.ALL.get("distilleryidle").get()), "distillery missing at " + work);
        if (checkPoi) check(level.getPoiManager().getType(work).filter(poi -> poi.is(WitcheryVillagers.APOTHECARY_POI)).isPresent(), "apothecary POI missing at " + work);
        check(level.getBlockEntity(at(shop, 7, 0, 2)) instanceof ChestBlockEntity, "missing loot chest");
        var chest = (ChestBlockEntity)level.getBlockEntity(at(shop, 7, 0, 2));
        check(chest.getLootTable() == null || LOOT.equals(chest.getLootTable()), "wrong chest table");
        BlockPos road = step.relative(shop.getRotation().rotate(Direction.NORTH));
        int roadY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, road.getX(), road.getZ()) - 1;
        check(Math.abs(step.getY() - roadY) <= 1, "unreachable road at " + road.atY(roadY));
        BlockPos neighbor = VillageHutSelfTest.neighborDoor(level, start, shop);
        check(level.hasChunkAt(neighbor) && level.getBlockState(neighbor).is(BlockTags.WOODEN_DOORS), "load and verify vanilla neighbor door at " + neighbor.toShortString());
        var residents = level.getEntitiesOfClass(Villager.class, AABB.encapsulatingFullBlocks(min, max).inflate(16),
                villager -> villager.getVillagerData().profession().is(PROFESSION));
        check(residents.size() == 1 && residents.getFirst().isAlive() && residents.getFirst().isPersistenceRequired(), "missing or duplicate persistent apothecary");
        verifyOffers(residents.getFirst());
        return new Fixture(chest, residents.getFirst(), work);
    }

    private record Fixture(ChestBlockEntity chest, Villager merchant, BlockPos workstation) {}

    private static BlockPos at(PoolElementStructurePiece shop, int x, int y, int z) {
        return VillageHutSelfTest.at(shop, x, y, z);
    }

    private static String describe(PoolElementStructurePiece shop) {
        return VillageHutSelfTest.describe(shop) + " chest=" + at(shop, 7, 0, 2).toShortString() + " workstation=" + at(shop, 6, 1, 5).toShortString();
    }

    private static List<PoolElementStructurePiece> shops(StructureStart start) {
        return start.getPieces().stream().filter(piece -> VillageHutSelfTest.location(piece).equals(TEMPLATE.toString()))
                .map(PoolElementStructurePiece.class::cast).toList();
    }

    private static void check(boolean condition, String detail) {
        if (!condition) throw new IllegalStateException(detail);
    }
}
