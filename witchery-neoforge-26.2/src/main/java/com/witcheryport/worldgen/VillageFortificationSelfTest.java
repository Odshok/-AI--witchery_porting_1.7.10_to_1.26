package com.witcheryport.worldgen;

import com.witcheryport.Config;
import com.witcheryport.entity.VillageGuard;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Tests both real jigsaw plans and the generated garrison/chest. */
public final class VillageFortificationSelfTest {
    private VillageFortificationSelfTest() {}

    public static int plan(CommandSourceStack source, boolean keep) {
        var level = source.getLevel();
        String name = keep ? "keep" : "tower";
        try {
            var types = List.of("plains", "desert", "savanna", "snowy", "taiga");
            var biomes = List.of(Biomes.PLAINS, Biomes.DESERT, Biomes.SAVANNA, Biomes.SNOWY_PLAINS, Biomes.TAIGA);
            boolean enabled = !keep || Config.TOWN_KEEP_MODE.get() != 0 && Config.TOWN_KEEP_WEIGHT.get() != 0;
            int all = 0;
            for (int i = 0; i < types.size(); i++) {
                var generator = VillageHutSelfTest.flat(level, biomes.get(i));
                var village = VillageHutSelfTest.village(level, types.get(i));
                int total = 0;
                for (long seed = 0; seed < (keep ? 48 : 24); seed++) {
                    var start = VillageHutSelfTest.generate(level, village, generator, seed, new ChunkPos(20, -17));
                    check(start.isValid(), "missing village");
                    var buildings = buildings(start, name);
                    boolean abandoned = VillageHutSelfTest.location(start.getPieces().getFirst()).contains("/zombie/");
                    check(buildings.size() <= (keep ? 1 : 4), "too many " + name);
                    check((enabled && !abandoned) || buildings.isEmpty(), "disabled or abandoned " + name);
                    for (var building : buildings) VillageHutSelfTest.verifyPlan(level, start, building, keep ? 8 : 4);
                    total += buildings.size();
                }
                check(keep || total > 0, "no tower in " + types.get(i));
                all += total;
                check(VillageHutSelfTest.abandonedPieces(level, types.get(i), generator).stream().noneMatch(p -> matches(p, name)), "abandoned " + name);
                int count = total;
                String biome = types.get(i);
                source.sendSuccess(() -> Component.literal(name + " " + biome + " count=" + count), true);
            }
            check(!enabled || all > 0, "no " + name + " in any village");
            var loot = level.getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, Identifier.parse("witchery:chests/" + name)));
            var params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.ZERO).create(LootContextParamSets.CHEST);
            int min = keep ? 3 : 2, max = keep ? 8 : 5;
            var seen = new java.util.HashSet<Integer>();
            var random = RandomSource.create(1729);
            for (int seed = 0; seed < 128; seed++) {
                var stacks = loot.getRandomItems(params, RandomSource.create(random.nextLong()));
                check(stacks.size() >= min && stacks.size() <= max, "invalid loot roll count: " + stacks.size());
                seen.add(stacks.size());
            }
            check(seen.size() == max - min + 1, "missing loot roll outcomes");
            source.sendSuccess(() -> Component.literal("Village " + name + " plan and loot PASSED"), true);
            return 1;
        } catch (RuntimeException error) {
            source.sendFailure(Component.literal("Village " + name + " FAILED: " + error.getMessage()));
            return 0;
        }
    }

    public static int inspect(CommandSourceStack source, boolean keep, boolean verify) {
        var level = source.getLevel();
        String name = keep ? "keep" : "tower";
        try {
            var chunk = ChunkPos.containing(BlockPos.containing(source.getPosition()));
            var loaded = level.getChunkSource().getChunkNow(chunk.x(), chunk.z());
            check(loaded != null, "load the village start first");
            var registry = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
            var start = loaded.getAllStarts().entrySet().stream().filter(e -> registry.getKey(e.getKey()) != null && registry.getKey(e.getKey()).getPath().startsWith("village_"))
                    .map(java.util.Map.Entry::getValue).filter(StructureStart::isValid).findFirst().orElseThrow(() -> new IllegalStateException("no village start"));
            var buildings = buildings(start, name);
            check(!buildings.isEmpty(), "no " + name + " in village");
            for (var building : buildings) {
                BlockPos chest = VillageHutSelfTest.at(building, keep ? 13 : 5, keep ? 20 : 13, keep ? 12 : 5);
                if (verify) {
                    var box = building.getBoundingBox();
                    check(level.hasChunksAt(new BlockPos(box.minX(), box.minY(), box.minZ()), new BlockPos(box.maxX(), box.maxY(), box.maxZ())), "load all building chunks");
                    check(level.getBlockState(chest).is(Blocks.CHEST), "missing chest at " + chest);
                    for (int y = 1; y <= (keep ? 19 : 15); y++) {
                        BlockPos ladder = VillageHutSelfTest.at(building, keep ? 11 : 4, y, keep ? 10 : 4);
                        var state = level.getBlockState(ladder);
                        check(state.is(Blocks.LADDER) && state.canSurvive(level, ladder), "missing or unsupported ladder at " + ladder);
                    }
                    var guards = level.getEntitiesOfClass(VillageGuard.class, new AABB(box.minX() - 32, box.minY() - 16, box.minZ() - 32, box.maxX() + 33, box.maxY() + 17, box.maxZ() + 33), guard -> guard.hasHome() && box.isInside(guard.getHomePosition()));
                    check(guards.size() == (keep ? 6 : 4), "wrong garrison count: " + guards.size());
                    var homePositions = new java.util.HashSet<BlockPos>();
                    for (var guard : guards) {
                        check(homePositions.add(guard.getHomePosition()), "duplicate guard post");
                        check(guard.isPersistenceRequired() && guard.getMainHandItem().is(Items.BOW)
                                && List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET).stream().allMatch(slot -> !guard.getItemBySlot(slot).isEmpty()), "guard missing equipment/persistence");
                    }
                    int[][] posts = keep ? new int[][] {{7,1,7},{8,1,7},{7,1,8},{8,1,8},{5,10,4},{13,10,4}}
                            : new int[][] {{3,16,3},{5,16,3},{3,16,5},{5,16,5}};
                    for (int[] post : posts) check(homePositions.contains(VillageHutSelfTest.at(building, post[0], post[1], post[2])), "missing guard at original floor");
                    source.sendSuccess(() -> Component.literal("Garrison " + guards.stream().map(g -> g.getUUID().toString()).sorted().toList()), true);
                }
                source.sendSuccess(() -> Component.literal(name + " origin=" + building.getPosition() + " rotation=" + building.getRotation() + " chest=" + chest + " box=" + building.getBoundingBox()), true);
            }
            source.sendSuccess(() -> Component.literal("Village " + name + (verify ? " verify PASSED" : " inspect PASSED")), true);
            return 1;
        } catch (RuntimeException error) {
            source.sendFailure(Component.literal("Village " + name + " FAILED: " + error.getMessage()));
            return 0;
        }
    }

    private static boolean matches(net.minecraft.world.level.levelgen.structure.StructurePiece piece, String name) {
        return VillageHutSelfTest.location(piece).equals("witchery:village/" + name);
    }

    private static List<PoolElementStructurePiece> buildings(StructureStart start, String name) {
        return start.getPieces().stream().filter(p -> matches(p, name)).map(p -> (PoolElementStructurePiece)p).toList();
    }

    private static void check(boolean condition, String reason) {
        if (!condition) throw new IllegalStateException(reason);
    }
}
