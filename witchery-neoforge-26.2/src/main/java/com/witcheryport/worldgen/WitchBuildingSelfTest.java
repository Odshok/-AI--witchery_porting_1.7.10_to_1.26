package com.witcheryport.worldgen;

import com.witcheryport.entity.CovenWitch;
import com.witcheryport.registry.WitcheryItems;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.AABB;

/** Tests placement on a disposable site, then optionally leaves an emptied fixture across a server restart. */
public final class WitchBuildingSelfTest {
    private static final String FIXTURE_TAG = "witchery_building_test";
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private WitchBuildingSelfTest() {}

    public static int run(CommandSourceStack source, WitchBuilding building, String mode) {
        ServerLevel level = source.getLevel();
        BlockPos min = BlockPos.containing(source.getPosition());
        BlockPos from = min.offset(-1, -3, -1);
        BlockPos to = min.offset(building.size, building.height, building.size);
        AABB area = AABB.encapsulatingFullBlocks(from, to).inflate(1);
        try {
            check(from.getY() >= level.getMinY() && to.getY() <= level.getMaxY() && level.hasChunksAt(from, to),
                    "fixture needs loaded chunks at " + min.toShortString());
            if (mode.equals("resume")) {
                resume(level, min, from, to, area, building, source);
                return 1;
            }
            for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
                check(level.getBlockState(pos).isAir(), "fixture needs empty space at " + pos.toShortString());
            }
            check(level.getEntities(null, area).isEmpty(), "fixture area occupied by entities");
            BoundingBox clip = new BoundingBox(min.getX(), level.getMinY(), min.getZ(),
                    min.getX() + building.size - 1, level.getMaxY(), min.getZ() + building.size - 1);
            if (mode.equals("save")) {
                prepare(level, from, to);
                try {
                    check(building.place(level, min, Rotation.NONE, false, clip, RandomSource.create(43), true), "placement failed");
                    var container = verifyLayout(level, min, building, Rotation.NONE, false);
                    drain(container);
                    CovenWitch witch = resident(level, area, true);
                    witch.setNoAi(true);
                    witch.setNoGravity(true);
                    witch.addTag(FIXTURE_TAG);
                    source.sendSuccess(() -> Component.literal(building + " persistence fixture ready, emptied container and witch=" + witch.getUUID()), true);
                    return 1;
                } catch (RuntimeException error) {
                    clear(level, from, to, area);
                    throw error;
                }
            }

            // Reject water at any of the four footprint corners before writing blocks or spawning.
            for (int x : new int[]{0, building.size - 1}) {
                for (int z : new int[]{0, building.size - 1}) {
                    prepare(level, from, to);
                    try {
                        level.setBlock(min.offset(x, -1, z), Blocks.WATER.defaultBlockState(), FLAGS);
                        var before = new ArrayList<BlockState>();
                        for (BlockPos pos : BlockPos.betweenClosed(from, to)) before.add(level.getBlockState(pos));
                        check(!building.place(level, min, Rotation.NONE, false, clip, RandomSource.create(0), true), "allowed wet corner");
                        int index = 0;
                        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
                            check(level.getBlockState(pos) == before.get(index++), "partial placement over water at " + pos);
                        }
                        check(level.getEntities(null, area).isEmpty(), "spawned an entity on a rejected site");
                    } finally {
                        clear(level, from, to, area);
                    }
                }
            }
            Set<Item> allowedLoot = Set.of(Items.GLASS_BOTTLE, Items.BREAD, Items.APPLE, Items.COOKED_COD,
                    Items.SPRUCE_SAPLING, WitcheryItems.ALL.get("ingredient_berriesrowan").get(), Items.IRON_SHOVEL, Items.IRON_PICKAXE);
            Set<Item> observedLoot = new HashSet<>();
            for (Rotation rotation : Rotation.values()) {
                for (boolean sand : new boolean[]{false, true}) {
                    for (int roll = 0; roll < building.residentChance; roll++) {
                        long seed = 0;
                        while (RandomSource.create(seed).nextInt(building.residentChance) != roll) seed++;
                        prepare(level, from, to);
                        try {
                            boolean spawn = building.residentRoll(RandomSource.create(seed));
                            long lootSeed = seed + rotation.ordinal() * 1000L + (sand ? 10000L : 0);
                            check(building.place(level, min, rotation, sand, clip, RandomSource.create(lootSeed), spawn),
                                    "dry structure failed to place");
                            var container = verifyLayout(level, min, building, rotation, sand);
                            CovenWitch witch = resident(level, area, roll != 0);
                            if (witch != null) {
                                BlockPos expected = building == WitchBuilding.SHACK ? at(min, rotation, building.size, 4, 1, 3)
                                        : at(min, rotation, building.size, 7, 1, 4);
                                check(witch.blockPosition().equals(expected), "resident spawned in wrong cell");
                            }
                            BlockPos support = building == WitchBuilding.SHACK ? at(min, rotation, building.size, 0, -1, 1)
                                    : at(min, rotation, building.size, 5, -1, 5);
                            check(level.getBlockState(support).is(sand ? Blocks.SAND : Blocks.DIRT)
                                    && level.getBlockState(support.below()).is(sand ? Blocks.SAND : Blocks.DIRT), "foundation fill");
                            check(container.getLootTable() != null && container.getLootTable().equals(loot(building)), "missing loot table");
                            int count = count(container);
                            check(count > 0, "loot did not unpack");
                            if (building == WitchBuilding.SHACK) {
                                check(count <= 9, "too much shack loot");
                                for (int slot = 0; slot < container.getContainerSize(); slot++) {
                                    ItemStack stack = container.getItem(slot);
                                    check(stack.isEmpty() || allowedLoot.contains(stack.getItem()), "unexpected shack loot");
                                    if (!stack.isEmpty()) observedLoot.add(stack.getItem());
                                }
                            } else if (roll == 0) {
                                testDispenser(level, min, rotation, container, count);
                            }
                            drain(container);
                            check(container.isEmpty() && container.getLootTable() == null, "container did not stay empty");
                            check(level.getBlockState(min.offset(-1, 1, 0)).is(Blocks.STONE)
                                    && level.getBlockState(min.above(building.height)).is(Blocks.STONE), "outside marker changed");
                        } finally {
                            clear(level, from, to, area);
                        }
                    }
                }
            }
            if (building == WitchBuilding.SHACK) check(observedLoot.equals(allowedLoot), "not all legacy loot items observed");
            source.sendSuccess(() -> Component.literal(building + " selftest PASSED: all chance rolls, rotations, soils, loot, devices, wet corners"), true);
            return 1;
        } catch (RuntimeException error) {
            source.sendFailure(Component.literal(building + " selftest FAILED: " + error.getMessage()));
            return 0;
        }
    }

    private static void resume(ServerLevel level, BlockPos min, BlockPos from, BlockPos to, AABB area,
                               WitchBuilding building, CommandSourceStack source) {
        check(level.getBlockState(from).is(Blocks.STONE), "persistence fixture missing");
        CovenWitch witch = resident(level, area, true);
        check(witch.entityTags().contains(FIXTURE_TAG), "wrong saved resident");
        var container = verifyLayout(level, min, building, Rotation.NONE, false);
        check(container.isEmpty() && container.getLootTable() == null, "loot regenerated after reload");
        source.sendSuccess(() -> Component.literal(building + " persistence PASSED: emptied container and same witch=" + witch.getUUID()), true);
        clear(level, from, to, area);
    }

    static RandomizableContainerBlockEntity verifyLayout(ServerLevel level, BlockPos min, WitchBuilding building, Rotation rotation, boolean sand) {
        int n = building.size;
        if (building == WitchBuilding.SHACK) {
            BlockPos chest = at(min, rotation, n, 1, 1, 2);
            check(level.getBlockEntity(chest) instanceof ChestBlockEntity, "chest missing");
            var lower = level.getBlockState(at(min, rotation, n, 4, 1, 1));
            var upper = level.getBlockState(at(min, rotation, n, 4, 2, 1));
            check(lower.is(Blocks.OAK_DOOR) && upper.is(Blocks.OAK_DOOR)
                    && lower.getValue(BlockStateProperties.HORIZONTAL_FACING) == rotation.rotate(Direction.SOUTH)
                    && lower.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER
                    && upper.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER, "entrance door missing or incorrect");
            for (int[] window : new int[][]{{2,1},{2,5},{4,5},{0,3},{6,3}}) {
                check(level.getBlockState(at(min, rotation, n, window[0], 2, window[1])).is(Blocks.GLASS_PANE), "window missing");
            }
            check(level.getBlockState(at(min, rotation, n, 3, 5, 3)).is(Blocks.SPRUCE_PLANKS)
                    && level.getBlockState(at(min, rotation, n, 3, 3, 0)).is(Blocks.SPRUCE_STAIRS), "roof missing");
            check(level.getBlockState(at(min, rotation, n, 0, 4, 2)).is(Blocks.SPRUCE_LOG)
                    && level.getBlockState(at(min, rotation, n, 0, 4, 2)).getValue(BlockStateProperties.AXIS)
                    == rotation.rotate(Direction.SOUTH).getAxis(), "log axis incorrect");
            check(level.getBlockState(at(min, rotation, n, 1, 2, 4)).is(Blocks.TORCH)
                    && level.getBlockState(at(min, rotation, n, 2, 1, 3)).is(Blocks.OAK_FENCE)
                    && level.getBlockState(at(min, rotation, n, 2, 2, 3)).is(Blocks.OAK_PRESSURE_PLATE), "interior furniture missing");
            return (ChestBlockEntity) level.getBlockEntity(chest);
        }
        check(level.getBlockState(at(min, rotation, n, 5, 1, 5)).is(Blocks.WATER)
                && level.getBlockState(at(min, rotation, n, 4, 1, 5)).is(Blocks.CHISELED_STONE_BRICKS), "altar/basin missing");
        check(level.getBlockState(at(min, rotation, n, 1, 2, 2)).is(sand ? Blocks.CUT_SANDSTONE : Blocks.CRACKED_STONE_BRICKS)
                && level.getBlockState(at(min, rotation, n, 1, 1, 2)).is(sand ? Blocks.SANDSTONE : Blocks.COBBLESTONE), "ring stones/soil wrong");
        for (int i : new int[]{4, 6}) {
            BlockPos pos = at(min, rotation, n, i, 0, i);
            check(level.getBlockEntity(pos) instanceof SpawnerBlockEntity spawner
                    && spawner.getUpdateTag(level.registryAccess()).getCompoundOrEmpty("SpawnData")
                    .getCompoundOrEmpty("entity").getStringOr("id", "").equals("minecraft:witch")
                    && spawner.getSpawner().getOrCreateDisplayEntity(level, pos) != null
                    && spawner.getSpawner().getOrCreateDisplayEntity(level, pos).getType() == EntityTypes.WITCH, "witch spawner missing");
        }
        BlockPos pos = at(min, rotation, n, 5, 0, 5);
        check(level.getBlockEntity(pos) instanceof DispenserBlockEntity
                && level.getBlockState(pos).getValue(DispenserBlock.FACING) == rotation.rotate(Direction.EAST), "dispenser missing or misrotated");
        return (DispenserBlockEntity) level.getBlockEntity(pos);
    }

    private static void testDispenser(ServerLevel level, BlockPos min, Rotation rotation, RandomizableContainerBlockEntity container, int count) {
        BlockPos pos = at(min, rotation, 11, 5, 0, 5);
        BlockPos output = pos.relative(level.getBlockState(pos).getValue(DispenserBlock.FACING));
        BlockState oldOutput = level.getBlockState(output);
        BlockState oldPower = level.getBlockState(pos.below());
        level.setBlockAndUpdate(output, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos.below(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        BlockState powered = level.getBlockState(pos);
        check(powered.getValue(DispenserBlock.TRIGGERED), "dispenser ignored redstone");
        powered.tick(level, pos, RandomSource.create(123));
        check(count(container) == count - 1, "dispenser did not eject an item");
        check(!level.getEntitiesOfClass(ItemEntity.class, new AABB(output).inflate(2)).isEmpty(), "dispenser output missing");
        level.setBlockAndUpdate(pos.below(), oldPower);
        level.setBlockAndUpdate(output, oldOutput);
    }

    private static ResourceKey<LootTable> loot(WitchBuilding building) {
        return ResourceKey.create(Registries.LOOT_TABLE, building == WitchBuilding.SHACK
                ? Identifier.fromNamespaceAndPath("witchery", "chests/shack")
                : Identifier.withDefaultNamespace("chests/abandoned_mineshaft"));
    }

    private static int count(RandomizableContainerBlockEntity container) {
        int count = 0;
        for (int slot = 0; slot < container.getContainerSize(); slot++) count += container.getItem(slot).getCount();
        return count;
    }

    private static void drain(RandomizableContainerBlockEntity container) {
        for (int slot = 0; slot < container.getContainerSize(); slot++) container.removeItem(slot, 64);
        container.setChanged();
    }

    private static CovenWitch resident(ServerLevel level, AABB area, boolean expected) {
        List<CovenWitch> witches = level.getEntitiesOfClass(CovenWitch.class, area);
        check(witches.size() == (expected ? 1 : 0), "wrong number of residents: " + witches.size());
        if (!expected) return null;
        CovenWitch witch = witches.getFirst();
        check(witch.isPersistenceRequired(), "resident is not persistent");
        return witch;
    }

    static BlockPos at(BlockPos min, Rotation rotation, int size, int x, int y, int z) {
        return switch (rotation) {
            case NONE -> min.offset(x, y, z);
            case CLOCKWISE_90 -> min.offset(size - 1 - z, y, x);
            case CLOCKWISE_180 -> min.offset(size - 1 - x, y, size - 1 - z);
            case COUNTERCLOCKWISE_90 -> min.offset(z, y, size - 1 - x);
        };
    }

    private static void prepare(ServerLevel level, BlockPos from, BlockPos to) {
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            if (pos.getY() == from.getY() || pos.getY() == to.getY()
                    || pos.getX() == from.getX() || pos.getX() == to.getX()
                    || pos.getZ() == from.getZ() || pos.getZ() == to.getZ()) {
                level.setBlock(pos, Blocks.STONE.defaultBlockState(), FLAGS);
            }
        }
    }

    private static void clear(ServerLevel level, BlockPos from, BlockPos to, AABB area) {
        for (Entity entity : level.getEntities(null, area)) {
            if (entity instanceof CovenWitch || entity instanceof ItemEntity) entity.discard();
        }
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) level.setBlock(pos, Blocks.AIR.defaultBlockState(), FLAGS);
    }

    private static void check(boolean condition, String detail) {
        if (!condition) throw new IllegalStateException(detail);
    }
}
