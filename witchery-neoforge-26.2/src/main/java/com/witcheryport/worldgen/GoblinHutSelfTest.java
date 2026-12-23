package com.witcheryport.worldgen;

import com.mojang.authlib.GameProfile;
import com.witcheryport.entity.Goblin;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

/** A disposable placement fixture, with an optional save/restart/resume cycle. */
public final class GoblinHutSelfTest {
    private static final String TAG = "witchery_goblin_hut_test";
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private GoblinHutSelfTest() {}

    public static int run(CommandSourceStack source, String mode) {
        ServerLevel level = source.getLevel();
        BlockPos min = BlockPos.containing(source.getPosition());
        BlockPos from = min.offset(-1, -3, -1);
        BlockPos to = min.offset(7, 7, 7);
        AABB area = AABB.encapsulatingFullBlocks(from, to);
        try {
            check(level.hasChunksAt(from, to) && level.isInsideBuildHeight(from) && level.isInsideBuildHeight(to), "load fixture chunks");
            WitchBuilding building = WitchBuilding.GOBLIN_HUT;
            if (mode.equals("resume")) {
                verifyLayout(level, min, Rotation.NONE);
                Goblin goblin = resident(level, area);
                check(goblin.entityTags().contains(TAG), "original fixture resident missing");
                check(Math.abs(goblin.getY() - (min.getY() + 1.5)) < 0.01 && level.noCollision(goblin)
                        && goblin.getHealth() == goblin.getMaxHealth(), "resident failed to survive on the floor");
                source.sendSuccess(() -> Component.literal("Goblin hut resume PASSED: resident=" + goblin.getUUID()), true);
                clear(level, from, to, area);
                return 1;
            }
            for (BlockPos pos : BlockPos.betweenClosed(from, to)) check(level.getBlockState(pos).isAir(), "fixture needs empty space at " + pos);
            check(level.getEntities(null, area).isEmpty(), "fixture occupied");
            BoundingBox clip = new BoundingBox(min.getX(), level.getMinY(), min.getZ(), min.getX() + 6, level.getMaxY(), min.getZ() + 6);
            for (Rotation rotation : mode.equals("save") ? new Rotation[]{Rotation.NONE} : Rotation.values()) {
                for (boolean sand : mode.equals("save") ? new boolean[]{false} : new boolean[]{false, true}) {
                    boolean keep = false;
                    try {
                        for (BlockPos pos : BlockPos.betweenClosed(from.atY(from.getY()), to.atY(from.getY()))) level.setBlock(pos, Blocks.STONE.defaultBlockState(), FLAGS);
                        level.setBlock(min.offset(2, 2, 2), Blocks.STONE.defaultBlockState(), FLAGS);
                        level.setBlock(min.above(6), Blocks.STONE.defaultBlockState(), FLAGS);
                        check(building.place(level, min, rotation, sand, clip, RandomSource.create(43), true), "dry hut placement failed");
                        verifyLayout(level, min, rotation);
                        for (int x = 0; x < 7; x++) for (int z = 0; z < 7; z++) {
                            check(level.getBlockState(min.offset(x, -1, z)).is(sand ? Blocks.SAND : Blocks.DIRT), "missing full footing");
                        }
                        check(level.getBlockState(min.above(6)).is(Blocks.STONE), "cleared above the schematic");
                        Goblin goblin = resident(level, area);
                        BlockPos expected = at(min, rotation, 2, 1, 2);
                        check(goblin.blockPosition().equals(expected) && level.noCollision(goblin), "resident spawned inside a block or wrong cell");
                        checkLeash(level, goblin);
                        if (mode.equals("save")) {
                            goblin.setNoAi(true); // Keep the fixture in its hut while allowing gravity.
                            goblin.addTag(TAG);
                            source.sendSuccess(() -> Component.literal("Goblin hut save ready: resident=" + goblin.getUUID()), true);
                            keep = true;
                        }
                    } finally {
                        if (!keep) clear(level, from, to, area);
                    }
                }
            }
            if (mode.equals("save")) return 1;
            for (int x : new int[]{0, 6}) for (int z : new int[]{0, 6}) {
                try {
                    for (BlockPos pos : BlockPos.betweenClosed(from.atY(min.getY() - 2), to.atY(min.getY() - 2))) level.setBlock(pos, Blocks.STONE.defaultBlockState(), FLAGS);
                    level.setBlock(min.offset(x, -1, z), Blocks.WATER.defaultBlockState(), FLAGS);
                    List<BlockState> before = new ArrayList<>();
                    for (BlockPos pos : BlockPos.betweenClosed(from, to)) before.add(level.getBlockState(pos));
                    check(!building.place(level, min, Rotation.NONE, false, clip, RandomSource.create(43), true), "accepted wet corner");
                    int index = 0;
                    for (BlockPos pos : BlockPos.betweenClosed(from, to)) check(level.getBlockState(pos) == before.get(index++), "partial placement over water");
                    check(level.getEntities(null, area).isEmpty(), "resident on rejected site");
                } finally {
                    clear(level, from, to, area);
                }
            }
            source.sendSuccess(() -> Component.literal("Goblin hut selftest PASSED: four rotations, two soils, entrance, roof, resident, lead interaction and wet corners"), true);
            return 1;
        } catch (RuntimeException error) {
            source.sendFailure(Component.literal("Goblin hut selftest FAILED: " + error.getMessage()));
            return 0;
        }
    }

    static void verifyLayout(ServerLevel level, BlockPos min, Rotation rotation) {
        BlockState door = level.getBlockState(at(min, rotation, 1, 2, 3));
        check(door.is(Blocks.OAK_DOOR) && door.getValue(BlockStateProperties.HORIZONTAL_FACING) == rotation.rotate(Direction.EAST)
                && door.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER, "entrance lower door");
        BlockState upper = level.getBlockState(at(min, rotation, 1, 3, 3));
        check(upper.is(Blocks.OAK_DOOR) && upper.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER, "entrance upper door");
        check(level.getBlockState(at(min, rotation, 0, 0, 3)).is(Blocks.OAK_STAIRS), "entrance step");
        BlockState roof = level.getBlockState(at(min, rotation, 3, 5, 2));
        check(roof.is(Blocks.SPRUCE_STAIRS) && roof.getValue(BlockStateProperties.HORIZONTAL_FACING) == rotation.rotate(Direction.NORTH), "roof peak facing");
        BlockState eave = level.getBlockState(at(min, rotation, 2, 4, 1));
        check(eave.is(Blocks.SPRUCE_STAIRS) && eave.getValue(BlockStateProperties.HALF) == Half.TOP
                && eave.getValue(BlockStateProperties.HORIZONTAL_FACING) == rotation.rotate(Direction.WEST), "upside-down roof stair");
        check(level.getBlockState(at(min, rotation, 3, 1, 3)).is(Blocks.CAULDRON), "interior cauldron");
        check(level.getBlockState(at(min, rotation, 2, 1, 2)).is(Blocks.COBBLESTONE_SLAB)
                && level.getBlockState(at(min, rotation, 2, 2, 2)).isAir(), "interior floor or clearance");
    }

    private static void checkLeash(ServerLevel level, Goblin goblin) {
        var player = FakePlayerFactory.get(level, new GameProfile(UUID.fromString("fbdccb0c-fa9b-4372-9ec2-a34f795f64c2"), "GoblinHutTest"));
        player.snapTo(goblin.getX(), goblin.getY(), goblin.getZ() + 1, 0, 0);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.LEAD));
        boolean creative = player.getAbilities().instabuild;
        try {
            check(goblin.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO).consumesAction()
                    && goblin.getLeashHolder() == player && player.getMainHandItem().isEmpty(), "resident cannot be led by a player");
            player.getAbilities().instabuild = true; // Release without leaving a test lead item.
            check(goblin.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO).consumesAction()
                    && !goblin.isLeashed(), "resident cannot be released");
        } finally {
            goblin.removeLeash();
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            player.getAbilities().instabuild = creative;
        }
    }

    private static Goblin resident(ServerLevel level, AABB area) {
        List<Goblin> goblins = level.getEntitiesOfClass(Goblin.class, area);
        check(goblins.size() == 1, "expected one resident, got " + goblins.size());
        Goblin goblin = goblins.getFirst();
        check(goblin.isAlive() && goblin.isPersistenceRequired(), "resident not alive and persistent");
        return goblin;
    }

    private static BlockPos at(BlockPos min, Rotation rotation, int x, int y, int z) {
        return switch (rotation) {
            case NONE -> min.offset(x, y, z);
            case CLOCKWISE_90 -> min.offset(6 - z, y, x);
            case CLOCKWISE_180 -> min.offset(6 - x, y, 6 - z);
            case COUNTERCLOCKWISE_90 -> min.offset(z, y, 6 - x);
        };
    }

    private static void clear(ServerLevel level, BlockPos from, BlockPos to, AABB area) {
        for (var entity : level.getEntities(null, area)) entity.discard();
        for (BlockPos pos : BlockPos.betweenClosed(from, to)) level.setBlock(pos, Blocks.AIR.defaultBlockState(), FLAGS);
    }

    private static void check(boolean condition, String detail) {
        if (!condition) throw new IllegalStateException(detail);
    }
}
