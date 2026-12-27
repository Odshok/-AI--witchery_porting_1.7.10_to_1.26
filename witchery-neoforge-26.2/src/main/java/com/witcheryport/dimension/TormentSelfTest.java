package com.witcheryport.dimension;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.infusion.Infusions;
import com.witcheryport.infusion.OtherwherePowers;
import com.witcheryport.registry.WitcheryBlockEntities;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryCreativeTabs;
import com.witcheryport.registry.WitcheryDimensions;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;

public final class TormentSelfTest {
    private static final GameProfile PROFILE = new GameProfile(UUID.fromString("379b45f3-52a5-43ac-b619-27d69f942ce8"), "TormentTester");
    private static final Identifier SAVE = Identifier.fromNamespaceAndPath("witchery", "torment_test");
    private static final BlockPos ENTRY = new BlockPos(104, 285, 8);
    private static final BlockPos HOME = ENTRY.east(4);

    public static int run(CommandSourceStack source, String mode) {
        var server = source.getServer();
        var home = server.overworld();
        var maze = server.getLevel(WitcheryDimensions.TORMENT);
        var storage = server.getCommandStorage();
        boolean resume = mode.equals("resume");
        if (maze == null || !maze.hasChunksAt(new BlockPos(-24, 10, 5), new BlockPos(40, 90, 70))
                || !home.isPositionEntityTicking(HOME) || !home.isEmptyBlock(ENTRY)
                || !home.isEmptyBlock(HOME.below()) || !home.isEmptyBlock(HOME) || !home.isEmptyBlock(HOME.above())
                || resume == storage.get(SAVE).isEmpty() || home.getEntity(PROFILE.id()) != null || maze.getEntity(PROFILE.id()) != null) {
            source.sendFailure(Component.literal("Load Torment -32 0 through 47 79 and clear Overworld 104 285 8 through 108 285 8. Check save/resume mode."));
            return 0;
        }
        FakePlayer user = null;
        try {
            check(!maze.isBrightOutside(), "fixed time");
            testChest(maze);
            mazeMaterials(maze);
            int hash = 1;
            for (int y = 10; y <= 85; y += 15) hash = hash * 31 + floor(maze, y);
            home.setBlockAndUpdate(HOME.below(), Blocks.STONE.defaultBlockState());
            CompoundTag fixture;
            if (resume) {
                fixture = storage.get(SAVE);
            } else {
                user = player(home);
                user.snapTo(Vec3.atBottomCenterOf(ENTRY));
                user.connection.markClientLoaded();
                home.addNewPlayer(user);
                user.setRespawnPosition(new FakePlayer.RespawnConfig(LevelData.RespawnData.of(home.dimension(), HOME, 0, 0), true), false);
                home.setBlockAndUpdate(ENTRY, block("tormentportal").defaultBlockState());
                check(!NeoForge.EVENT_BUS.post(new EntityTeleportEvent.EnderEntity(user, 8, 12, 8)).isCanceled(),
                        "Overworld teleport");
                user.setShiftKeyDown(true);
                OtherwherePowers.onRelease(user, 60);
                user.setShiftKeyDown(false);
                touch(user, ENTRY);
                user.tickCount = 19;
                DreamSelfTest.tick(user);
                check(user.level() == home, "early transfer");
                pulse(user);
                check(user.level() == maze && user.getX() == 8 && user.getZ() == 8
                        && user.getY() >= 12 && user.getY() <= 87 && (user.getY() - 12) % 15 == 0,
                        "entrance " + user.level().dimension() + " " + user.position());
                check(NeoForge.EVENT_BUS.post(new EntityTeleportEvent.EnderEntity(user, 8, 12, 8)).isCanceled(), "ender teleport");
                var pearl = new ThrownEnderpearl(maze, user, new ItemStack(Items.ENDER_PEARL));
                check(NeoForge.EVENT_BUS.post(new EntityTeleportEvent.EnderPearl(user, 8, 12, 8, pearl, 5,
                        new net.minecraft.world.phys.EntityHitResult(user))).isCanceled(), "pearl");
                Infusions.infuse(user, Infusions.OTHERWHERE, 10);
                user.setShiftKeyDown(true);
                check(!OtherwherePowers.onRelease(user, 1) && Infusions.charges(user) == 10, "Otherwhere recall");
                user.setShiftKeyDown(false);
                // Changing the respawn record should not change an already stored return point.
                user.setRespawnPosition(null, false);
                var output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, maze.registryAccess());
                user.saveWithoutId(output);
                fixture = output.buildResult();
                fixture.putInt("MazeHash", hash);
                disconnect(user);
                user = null;
                if (mode.equals("save")) {
                    storage.set(SAVE, fixture);
                    return success(source, "saved for restart");
                }
            }
            check(fixture.getIntOr("MazeHash", 0) == hash, "layout changed");
            user = player(maze);
            user.load(TagValueInput.create(ProblemReporter.DISCARDING, maze.registryAccess(), fixture));
            user.connection.markClientLoaded();
            maze.addNewPlayer(user);
            check(user.getBlockX() == 8 && user.getBlockZ() == 8, "reconnected in maze");
            // Choose a seed for each outcome without changing the level's random source.
            long seed = 0;
            while (true) {
                user.getRandom().setSeed(seed);
                if (user.getRandom().nextDouble() < 0.05) break;
                check(++seed < 100000, "repeat seed");
            }
            BlockPos repeat = new BlockPos(8, user.getBlockY() - 1, 68);
            user.snapTo(Vec3.atBottomCenterOf(repeat));
            user.getRandom().setSeed(seed);
            touch(user, repeat);
            touch(user, repeat.above());
            pulse(user);
            check(user.level() == maze && user.getBlockZ() == 8, "5% repeat");
            for (int tries = 0; tries < 12 && user.level() == maze; tries++) {
                BlockPos portal = new BlockPos(8, user.getBlockY() - 1, 68);
                user.snapTo(Vec3.atBottomCenterOf(portal));
                touch(user, portal);
                pulse(user);
                if (user.level() == maze) check(user.getBlockZ() == 8, "repeat torment");
            }
            check(user.level() == home && user.blockPosition().equals(HOME), "safe saved return");
            if (resume) storage.set(SAVE, new CompoundTag());
            return success(source, mode);
        } finally {
            if (user != null) disconnect(user);
            home.removeBlock(ENTRY, false);
            home.removeBlock(HOME.below(), false);
        }
    }

    private static void testChest(ServerLevel maze) {
        var pos = new BlockPos(8, 108, 8);
        check(maze.isEmptyBlock(pos), "test chest space");
        var state = block("refillingchest").defaultBlockState();
        maze.setBlockAndUpdate(pos, state);
        try {
            var type = WitcheryBlockEntities.REFILLING_CHEST.get();
            var chest = maze.getBlockEntity(pos, type).orElseThrow();
            var ticker = state.getTicker(maze, type);
            ticker.tick(maze, pos, state, chest);
            long count = java.util.stream.IntStream.range(0, 27).filter(i -> !chest.getItem(i).isEmpty()).count();
            check(count >= 2 && count <= 5, "starting loot");
            chest.clearContent();
            for (int i = 1; i < 72000; i++) ticker.tick(maze, pos, state, chest);
            check(chest.isEmpty(), "early refill");
            ticker.tick(maze, pos, state, chest);
            check(!chest.isEmpty(), "hourly refill");
            chest.clearContent();
            chest.setItem(0, new ItemStack(Items.STICK));
            for (int i = 0; i < 72000; i++) ticker.tick(maze, pos, state, chest);
            check(chest.getItem(0).is(Items.STICK)
                    && java.util.stream.IntStream.range(1, 27).allMatch(i -> chest.getItem(i).isEmpty()), "occupied chest");
        } finally {
            if (maze.getBlockEntity(pos) instanceof ChestBlockEntity chest) chest.clearContent();
            maze.removeBlock(pos, false);
        }
    }

    private static void mazeMaterials(ServerLevel level) {
        var tab = WitcheryCreativeTabs.MAIN.get();
        tab.buildContents(new CreativeModeTab.ItemDisplayParameters(level.enabledFeatures(), true, level.registryAccess()));
        for (BlockPos pos : new BlockPos[]{new BlockPos(-23, 10, 6), new BlockPos(8, 9, 8)}) {
            var state = level.getBlockState(pos);
            var block = state.getBlock();
            check(!state.getCollisionShape(level, pos).isEmpty(), "maze block collision " + block);
            check(state.getDestroySpeed(level, pos) < 0 && Block.getDrops(state, level, pos, null).isEmpty(), "unbreakable without loot " + block);
            check(state.getCloneItemStack(level, pos, true).isEmpty()
                    && tab.getSearchTabDisplayItems().stream().noneMatch(stack -> stack.is(block.asItem())), "pick and creative exclusion " + block);
        }
    }

    private static int floor(ServerLevel level, int y) {
        BlockPos start = new BlockPos(8, y + 1, 8);
        var seen = new HashSet<BlockPos>();
        var queue = new ArrayDeque<BlockPos>();
        queue.add(start);
        seen.add(start);
        int chests = 0;
        Block force = block("force");
        Block stone = block("tormentstone");
        Block portal = block("tormentportal");
        for (Block block : new Block[]{force, stone, portal}) {
            check(block.defaultBlockState().getCloneItemStack(level, start, false).isEmpty(), "pick block " + block);
        }
        check(level.isEmptyBlock(new BlockPos(-24, y, 6)) && level.isEmptyBlock(start.below(3)), "outside void");
        check(level.getBlockState(new BlockPos(-23, y, 6)).is(force)
                && !force.defaultBlockState().getCollisionShape(level, start).isEmpty(), "solid wall");
        check(stone.defaultBlockState().getDestroySpeed(level, start) < 0 && Block.getDrops(stone.defaultBlockState(), level, start, null).isEmpty(), "unbreakable floor");
        for (var pos : BlockPos.betweenClosed(start.offset(-1, 0, -1), start.offset(1, 2, 1))) {
            check(level.isEmptyBlock(pos), "arrival chamber");
        }
        while (!queue.isEmpty()) {
            var pos = queue.removeFirst();
            check(level.getBlockState(pos.above(4)).is(force) && level.getBlockState(pos.below(2)).is(stone), "roof and base at " + pos);
            var floor = level.getBlockState(pos.below());
            if (floor.is(block("refillingchest"))) {
                check(level.getBlockEntity(pos.below()) instanceof ChestBlockEntity, "chest missing");
                chests++;
            } else check(floor.is(stone) || floor.is(Blocks.MYCELIUM) || floor.is(Blocks.DIRT), "passage floor");
            for (var side : Direction.Plane.HORIZONTAL) {
                var next = pos.relative(side);
                if (next.getX() < -23 || next.getX() > 39 || next.getZ() < 6 || next.getZ() > 69) continue;
                if (next.getZ() == 69 && Math.abs(next.getX() - 8) > 3) continue;
                if (level.getBlockState(next).getCollisionShape(level, next).isEmpty()
                        && level.getBlockState(next.above()).getCollisionShape(level, next.above()).isEmpty()
                        && seen.add(next)) queue.add(next);
            }
        }
        BlockPos exit = new BlockPos(8, y + 1, 68);
        check(seen.contains(exit) && level.getBlockState(exit).is(portal) && level.getBlockState(exit.above()).is(portal)
                && level.getBlockState(exit.above(2)).is(stone) && chests == 3 && seen.size() > 1900, "connected floor " + y);
        return seen.hashCode();
    }

    public static FakePlayer player(ServerLevel level, GameProfile profile) {
        return new FakePlayer(level, profile) {
            // FakePlayer's connection discards the position packet even after a successful transfer.
            @Override
            public net.minecraft.server.level.ServerPlayer teleport(net.minecraft.world.level.portal.TeleportTransition transition) {
                var result = super.teleport(transition);
                if (result == this && transition.newLevel() == level()) snapTo(transition.position());
                return result;
            }
        };
    }

    private static FakePlayer player(ServerLevel level) {
        return player(level, PROFILE);
    }

    static void touch(FakePlayer user, BlockPos pos) {
        var level = user.level();
        level.getBlockState(pos).entityInside(level, pos, user, InsideBlockEffectApplier.NOOP, true);
    }

    public static void pulse(FakePlayer user) {
        user.tickCount = 20;
        DreamSelfTest.tick(user);
    }

    static void disconnect(FakePlayer user) {
        user.level().removePlayerImmediately(user, Entity.RemovalReason.UNLOADED_WITH_PLAYER);
    }

    private static Block block(String id) {
        return WitcheryBlocks.ALL.get(id).get();
    }

    private static int success(CommandSourceStack source, String mode) {
        String message = "Torment self-test passed: " + mode;
        Witchery.LOGGER.info(message);
        source.sendSuccess(() -> Component.literal(message), false);
        return 1;
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new IllegalStateException("Torment: " + message);
    }
}
