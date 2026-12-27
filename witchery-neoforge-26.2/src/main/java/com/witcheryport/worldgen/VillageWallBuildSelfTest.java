package com.witcheryport.worldgen;

import com.mojang.logging.LogUtils;
import com.witcheryport.block.entity.WallGeneratorBlockEntity;
import com.witcheryport.entity.VillageGuard;
import com.witcheryport.registry.WitcheryBlocks;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

@EventBusSubscriber(modid = "witchery")
public final class VillageWallBuildSelfTest {
    private static Run active;

    private VillageWallBuildSelfTest() {}

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos at = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 24);
        Run test = new Run(level, at);
        if (active != null || !level.hasChunksAt(test.min(), test.max())
                || BlockPos.betweenClosedStream(test.min(), test.max()).anyMatch(p -> !level.isEmptyBlock(p))) {
            source.sendFailure(Component.literal("Village wall build needs empty loaded sky from " + test.min() + " to " + test.max()));
            return 0;
        }
        try {
            test.setup();
            active = test;
            source.sendSuccess(() -> Component.literal("Village wall build scheduled at " + at.toShortString()), false);
            return 1;
        } catch (RuntimeException error) {
            test.finish(error);
            return 0;
        }
    }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        Run test = active;
        if (test == null || test.level.getServer() != event.getServer()) return;
        try {
            if (!test.checkTick()) return;
            test.finish(null);
        } catch (RuntimeException error) {
            test.finish(error);
        }
        active = null;
    }

    @SubscribeEvent
    static void stopping(ServerStoppingEvent event) {
        if (active != null && active.level.getServer() == event.getServer()) {
            active.finish(new IllegalStateException("Server stopped before wall test completed"));
            active = null;
        }
    }

    private static final class Run {
        private final ServerLevel level;
        private final BlockPos at;
        private final Block marker = WitcheryBlocks.ALL.get("wallgen").get();
        private int ticks;
        private boolean built;

        Run(ServerLevel level, BlockPos at) {
            this.level = level;
            this.at = at;
        }

        BlockPos min() { return at.offset(-10, -7, -24); }
        BlockPos max() { return at.offset(111, 18, 77); }
        BlockPos obstacle() { return at.offset(12, 0, -20); }
        BlockPos emptyMarker() { return at.offset(5, 0, 5); }
        BlockPos waitingMarker() { return at.offset(5, 0, 10); }
        BlockPos unloadedRoad() { return at.east(1024); }

        void setup() {
            for (int x = -10; x <= 111; x++) for (int z = -24; z <= 26; z++) {
                for (int y = -5; y <= Math.max(-5, Math.min(-1, x - 46)); y++) place(at.offset(x, y, z), Blocks.STONE);
            }
            for (int x = -10; x <= 26; x++) {
                for (int z = 29; z <= 77; z++) place(at.offset(x, -5, z), Blocks.STONE);
            }
            for (int x = 105; x <= 109; x++) for (int z = -3; z <= 3; z++) {
                for (int y = 0; y <= 5; y++) place(at.offset(x, y, z), Blocks.STONE);
            }
            place(obstacle(), Blocks.CHEST);
            ((ChestBlockEntity) level.getBlockEntity(obstacle())).setItem(0, new ItemStack(Items.DIAMOND));
            place(obstacle().above(), Blocks.OAK_PLANKS);
            place(at.offset(17, 0, -20), Blocks.WATER);
            place(emptyMarker(), marker);
            start(at, at, 100, "plains");
            start(at.south(52), at.south(52), 16, "desert");
            check(!level.hasChunkAt(unloadedRoad()), "fixture's remote road must be unloaded");
            start(waitingMarker(), unloadedRoad(), 16, "plains");
        }

        private void start(BlockPos pos, BlockPos roadStart, int length, String type) {
            place(pos, marker);
            var road = new VillageWallPlan.Road(roadStart.getX(), roadStart.getZ(), roadStart.getX() + length, roadStart.getZ() + 2);
            var generator = (WallGeneratorBlockEntity) level.getBlockEntity(pos);
            check(generator.initialize(new VillageWallSelection.Job(pos, type, "minecraft:" + type, List.of(road))), "job initialization");
        }

        boolean checkTick() {
            ticks++;
            if (ticks == 40) {
                check(level.getBlockEntity(at) instanceof WallGeneratorBlockEntity generator
                        && generator.status().equals("pending"), "wall job started before tick 41");
                check(level.isEmptyBlock(at.offset(0, 3, -20)), "wall appeared within 40 ticks");
            }
            if (ticks == 41) {
                check(level.getBlockEntity(at) instanceof WallGeneratorBlockEntity generator
                        && generator.status().equals("building"), "wall job did not start on tick 41");
            }
            if (!built && !level.getBlockState(at).is(marker) && !level.getBlockState(at.south(52)).is(marker)) {
                verifyWalls();
                built = true;
            }
            if (ticks == 1000) {
                check(built, "wall still incomplete with all chunks loaded");
                check(level.getBlockState(emptyMarker()).is(marker), "empty marker expired before tick 1001");
            }
            if (ticks >= 1001) {
                check(level.isEmptyBlock(emptyMarker()), "empty marker survived tick 1001");
                check(level.getBlockEntity(waitingMarker()) instanceof WallGeneratorBlockEntity generator
                        && generator.job() != null && !level.hasChunkAt(unloadedRoad()), "waiting job expired or loaded a remote chunk");
                check(guards().size() == 1, "wall guard duplicated or disappeared");
                return true;
            }
            return false;
        }

        private void verifyWalls() {
            expect(at.offset(0, 3, -20), Blocks.STONE_BRICKS);
            expect(at.offset(0, 4, -22), Blocks.STONE_BRICK_STAIRS);
            check(level.getBlockState(at.offset(0, 4, -22)).getValue(StairBlock.FACING) == Direction.EAST, "outer stair faces incorrectly");
            expect(at.offset(43, 4, -20), Blocks.STONE_BRICKS);
            expect(at.offset(60, 7, -20), Blocks.STONE_BRICKS);
            expect(at.offset(16, 3, -20), Blocks.STONE_BRICKS);
            expect(at.offset(17, 0, -20), Blocks.STONE_BRICKS);
            expect(at.offset(0, 3, 32), Blocks.CUT_SANDSTONE);
            expect(at.offset(-7, 0, 0), Blocks.OAK_FENCE);
            expect(at.offset(-7, 0, 52), Blocks.OAK_FENCE);
            expect(at.offset(107, 8, 0), Blocks.OAK_FENCE);
            for (int x = 105; x <= 109; x++) for (int z = -1; z <= 1; z++) {
                check(level.isEmptyBlock(at.offset(x, 6, z)) && level.isEmptyBlock(at.offset(x, 7, z)),
                        "raised gate blocked by slope or wall");
            }
            for (int dx = -8; dx <= -6; dx++) for (int z = -1; z <= 1; z++) {
                check(level.isEmptyBlock(at.offset(dx, -1, z)), "gate blocked beneath lintel");
                check(level.isEmptyBlock(at.offset(dx, -2, z)), "gate blocked at foot height");
            }
            var stair = level.getBlockState(at.offset(-8, 0, -2));
            check(stair.is(Blocks.STONE_BRICK_STAIRS) && stair.getValue(StairBlock.HALF) == Half.TOP
                            && stair.getValue(StairBlock.FACING) == Direction.NORTH,
                    "gate side stair missing");
            check(level.getBlockEntity(obstacle()) instanceof ChestBlockEntity chest && chest.getItem(0).is(Items.DIAMOND), "container overwritten");
            expect(obstacle().above(), Blocks.OAK_PLANKS);
            var guards = guards();
            for (var guard : guards) { guard.setNoAi(true); guard.setNoGravity(true); }
            check(guards.size() == 1 && guards.getFirst().isPersistenceRequired(), "expected one persistent post after 201 columns");
            check(guards.getFirst().position().distanceToSqr(Vec3.atBottomCenterOf(at.offset(72, 8, 22))) < 1,
                    "guard was placed at the wrong column or height");
        }

        private List<VillageGuard> guards() {
            return level.getEntitiesOfClass(VillageGuard.class, AABB.encapsulatingFullBlocks(min().below(4), max().above(4)));
        }

        private void place(BlockPos pos, Block block) {
            level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }

        private void expect(BlockPos pos, Block block) {
            check(level.getBlockState(pos).is(block), "expected " + block + " at " + pos.toShortString() + ", got " + level.getBlockState(pos));
        }

        void finish(RuntimeException error) {
            for (var guard : guards()) guard.discard();
            for (BlockPos pos : BlockPos.betweenClosed(min(), max())) {
                if (!level.isEmptyBlock(pos)) place(pos, Blocks.AIR);
            }
            if (error == null) LogUtils.getLogger().info("Village wall build PASSED at {}", at.toShortString());
            else LogUtils.getLogger().error("Village wall build FAILED at {}", at.toShortString(), error);
        }
    }

    private static void check(boolean result, String message) {
        if (!result) throw new IllegalStateException(message);
    }
}
