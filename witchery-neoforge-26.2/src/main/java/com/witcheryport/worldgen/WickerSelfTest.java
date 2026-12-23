package com.witcheryport.worldgen;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** Places the actual template on a temporary, empty platform straddling four chunks. */
public final class WickerSelfTest {
    private WickerSelfTest() {}

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos at = BlockPos.containing(source.getPosition());
        BlockPos min = new BlockPos((at.getX() & ~15) + 14, at.getY(), (at.getZ() & ~15) + 14);
        BlockPos from = min.offset(-1, -3, -1);
        BlockPos to = min.offset(6, 8, 6);
        if (from.getY() < level.getMinY() || to.getY() >= level.getMaxY()
                || !level.hasChunksAt(from, to)) {
            source.sendFailure(Component.literal("Wicker selftest needs four loaded chunks and room at " + min.toShortString()));
            return 0;
        }
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            if (!level.getBlockState(pos).isAir()) {
                source.sendFailure(Component.literal("Wicker selftest needs empty space at " + pos.toShortString()));
                return 0;
            }
        }
        try {
            List<String> defaults = List.of("minecraft:zombie", "minecraft:zombie", "minecraft:skeleton");
            for (Rotation rotation : Rotation.values()) {
                for (boolean sand : new boolean[]{false, true}) {
                    for (int roll = 0; roll < 3; roll++) {
                        long seed = 0;
                        while (RandomSource.create(seed).nextInt(3) != roll) seed++;
                        List<? extends String> rules = sand && roll == 0 ? List.of() : defaults;
                        EntityType<?> expected = roll == 2 ? EntityTypes.SKELETON : EntityTypes.ZOMBIE;
                        try {
                            prepare(level, min, from, to);
                            // Place independently clipped pieces, just as a chunk generator will do.
                            for (int dx : new int[]{0, 16}) {
                                for (int dz : new int[]{0, 16}) {
                                    int x = (min.getX() & ~15) + dx;
                                    int z = (min.getZ() & ~15) + dz;
                                    BoundingBox clip = new BoundingBox(x, level.getMinY(), z, x + 15, level.getMaxY() - 1, z + 15);
                                    Map<BlockPos, BlockState> outside = new HashMap<>();
                                    for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
                                        if (!clip.isInside(pos)) outside.put(pos.immutable(), level.getBlockState(pos));
                                    }
                                    check(WickerMan.place(level, min, rotation, sand, clip, RandomSource.create(seed), rules),
                                            "template placement " + rotation);
                                    outside.forEach((pos, state) -> check(level.getBlockState(pos) == state,
                                            "placement wrote outside chunk at " + pos));
                                }
                            }
                            verify(level, min, rotation, sand, expected, from, to);
                        } finally {
                            clear(level, from, to);
                        }
                    }
                }
            }
            // Exercise the configured entry point as well (including user-supplied values).
            try {
                prepare(level, min, from, to);
                check(WickerMan.place(level, min, Rotation.NONE, false,
                        new BoundingBox(from.getX(), level.getMinY(), from.getZ(), to.getX(), level.getMaxY() - 1, to.getZ()),
                        RandomSource.create(42)), "configured template placement");
                check(level.getBlockEntity(min.offset(2, 0, 2)) instanceof SpawnerBlockEntity, "configured spawner");
            } finally {
                clear(level, from, to);
            }
            source.sendSuccess(() -> Component.literal("Wicker selftest PASSED: four rotations, two soils, weighted and empty spawner rules, chunk clipping and boundary preservation"), true);
            return 1;
        } catch (RuntimeException error) {
            source.sendFailure(Component.literal("Wicker selftest FAILED: " + error.getMessage()));
            return 0;
        }
    }

    /** Leaves a specimen for the player to inspect on a prepared site. */
    public static int preview(CommandSourceStack source, boolean sand) {
        ServerLevel level = source.getLevel();
        BlockPos min = BlockPos.containing(source.getPosition());
        BlockPos max = min.offset(5, 7, 4);
        if (!level.hasChunksAt(min, max) || min.getY() < level.getMinY() || max.getY() >= level.getMaxY()) {
            source.sendFailure(Component.literal("Wicker preview needs a loaded site at " + min.toShortString()));
            return 0;
        }
        BoundingBox clip = new BoundingBox(min.getX(), level.getMinY(), min.getZ(),
                max.getX(), level.getMaxY() - 1, max.getZ());
        if (!WickerMan.place(level, min, Rotation.NONE, sand, clip, level.getRandom())) {
            source.sendFailure(Component.literal("Wicker preview could not place the template"));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Wicker man placed at " + min.toShortString()), true);
        return 1;
    }

    private static void prepare(ServerLevel level, BlockPos min, BlockPos from, BlockPos to) {
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            if (pos.getY() == min.getY() - 3 || pos.getY() == min.getY() + 8
                    || pos.getX() == from.getX() || pos.getX() == to.getX()
                    || pos.getZ() == from.getZ() || pos.getZ() == to.getZ()) {
                level.setBlock(pos, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    }

    private static void clear(ServerLevel level, BlockPos from, BlockPos to) {
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    private static void verify(ServerLevel level, BlockPos min, Rotation rotation, boolean sand,
                               EntityType<?> expected, BlockPos from, BlockPos to) {
        int[][] plants = {{1, 0}, {4, 0}, {0, 2}, {5, 2}, {4, 4}, {1, 4}};
        Direction.Axis across = rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90
                ? Direction.Axis.Z : Direction.Axis.X;
        Direction.Axis depth = across == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X;
        for (int x = 0; x < 6; x++) {
            for (int z = 0; z < 5; z++) {
                boolean cross = (x >= 1 && x <= 4) || z == 2;
                BlockPos base = rotated(min, rotation, x, 0, z);
                Block expectedBase = !cross ? Blocks.AIR : sand ? Blocks.SAND : Blocks.GRASS_BLOCK;
                if (x == 2 && z == 2) {
                    check(level.getBlockEntity(base) instanceof SpawnerBlockEntity spawner
                            && spawner.getSpawner().getOrCreateDisplayEntity(level, base) != null
                            && spawner.getSpawner().getOrCreateDisplayEntity(level, base).getType() == expected, "spawner mob at " + base);
                    SpawnerBlockEntity spawner = (SpawnerBlockEntity) level.getBlockEntity(base);
                    var saved = spawner.getUpdateTag(level.registryAccess());
                    String id = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(expected).toString();
                    check(saved.getCompoundOrEmpty("SpawnData").getCompoundOrEmpty("entity").getStringOr("id", "").equals(id),
                            "saved spawner mob at " + base);
                    expectedBase = Blocks.SPAWNER;
                }
                check(level.getBlockState(base).is(expectedBase), "base at " + base);
                Block support = !cross ? Blocks.AIR : sand ? Blocks.SAND : Blocks.DIRT;
                check(level.getBlockState(base.below()).is(support) && level.getBlockState(base.below(2)).is(support), "support at " + base);
                for (int y = 1; y <= 7; y++) {
                    Direction.Axis axis = null;
                    if (z == 2) {
                        if (y <= 2 && (x == 2 || x == 3)) axis = across;
                        if (y == 3 && x >= 1 && x <= 4) axis = x == 1 || x == 4 ? depth : across;
                        if (y == 4 && x >= 1 && x <= 4) axis = x == 1 || x == 4 ? across : Direction.Axis.Y;
                        if (y == 5 && x >= 1 && x <= 4) axis = Direction.Axis.Y;
                        if (y >= 6 && (x == 2 || x == 3)) axis = depth;
                    }
                    BlockPos pos = base.above(y);
                    BlockState state = level.getBlockState(pos);
                    if (axis != null) {
                        check(state.is(Blocks.HAY_BLOCK) && state.getValue(BlockStateProperties.AXIS) == axis, "hay/axis at " + pos);
                    } else {
                        boolean plant = false;
                        for (int[] coordinate : plants) {
                            if (coordinate[0] == x && coordinate[1] == z && y == 1) plant = true;
                        }
                        check(state.is(plant ? sand ? Blocks.DEAD_BUSH : Blocks.POPPY : Blocks.AIR), "plant/air at " + pos);
                    }
                }
            }
        }
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) {
            if (pos.getY() == min.getY() - 3 || pos.getY() == min.getY() + 8
                    || pos.getX() == from.getX() || pos.getX() == to.getX()
                    || pos.getZ() == from.getZ() || pos.getZ() == to.getZ()) {
                check(level.getBlockState(pos).is(Blocks.STONE), "outside marker changed at " + pos);
            }
        }
    }

    private static BlockPos rotated(BlockPos min, Rotation rotation, int x, int y, int z) {
        return switch (rotation) {
            case NONE -> min.offset(x, y, z);
            case CLOCKWISE_90 -> min.offset(4 - z, y, x);
            case CLOCKWISE_180 -> min.offset(5 - x, y, 4 - z);
            case COUNTERCLOCKWISE_90 -> min.offset(z, y, 5 - x);
        };
    }

    private static void check(boolean condition, String detail) {
        if (!condition) throw new IllegalStateException(detail);
    }
}
