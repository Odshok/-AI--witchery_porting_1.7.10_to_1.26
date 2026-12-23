package com.witcheryport.dimension;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.block.MirrorBlock;
import com.witcheryport.block.entity.AltarBlockEntity;
import com.witcheryport.block.entity.MirrorBlockEntity;
import com.witcheryport.entity.Reflection;
import com.witcheryport.infusion.Infusions;
import com.witcheryport.infusion.OtherwherePowers;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryDimensions;
import com.witcheryport.registry.WitcheryItems;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;

public final class MirrorSelfTest {
    private static final Identifier SAVE = Identifier.fromNamespaceAndPath(Witchery.MODID, "mirror_test");
    private static final GameProfile FIRST = new GameProfile(UUID.fromString("6a72ed79-a3ad-4d55-8606-df94a726c734"), "MirrorTesterA");
    private static final GameProfile SECOND = new GameProfile(UUID.fromString("24841e07-9c79-456a-8ee8-44a5af35c842"), "MirrorTesterB");
    private static final BlockPos A = new BlockPos(104, 285, 8);
    private static final BlockPos B = A.east(8);
    private static final BlockPos MOVED = A.east(21);
    private static final BlockPos BLOCKED_ROOM = new BlockPos(6, 8, 8);
    private static final Direction FACE_A = Direction.EAST;
    private static final Direction FACE_B = Direction.NORTH;

    private MirrorSelfTest() {}

    public static int run(CommandSourceStack source, String mode) {
        var server = source.getServer();
        var maze = server.getLevel(WitcheryDimensions.MIRROR);
        var spirit = server.getLevel(WitcheryDimensions.SPIRIT_WORLD);
        var home = server.overworld();
        var storage = server.getCommandStorage();
        var saved = storage.get(SAVE);
        boolean resume = mode.equals("resume");
        if (maze == null || spirit == null || resume == saved.isEmpty()
                || !home.isPositionEntityTicking(A) || !spirit.isPositionEntityTicking(MOVED) || !maze.isPositionEntityTicking(BLOCKED_ROOM)
                || !home.hasChunksAt(A.west(33), A.east(15))) {
            source.sendFailure(Component.literal("Mirror self-test needs ticking fixture chunks in Overworld, Spirit World and Mirror World, and the matching save/resume mode"));
            return 0;
        }
        var test = new Suite(home, spirit, maze);
        boolean keep = resume;
        try {
            geometry(maze);
            if (resume) {
                test.restore(saved);
                keep = false;
            } else {
                test.setup();
            }
            if (mode.equals("save")) {
                storage.set(SAVE, test.save());
                keep = true;
            } else {
                test.finish();
                if (resume) storage.set(SAVE, new CompoundTag());
            }
            Witchery.LOGGER.info("Mirror self-test passed: {}", mode);
            source.sendSuccess(() -> Component.literal("Mirror self-test passed: " + mode), false);
            return 1;
        } catch (RuntimeException exception) {
            Witchery.LOGGER.error("Mirror self-test FAILED", exception);
            source.sendFailure(Component.literal(exception.toString()));
            return 0;
        } finally {
            test.cleanup(keep);
        }
    }

    private static void geometry(ServerLevel maze) {
        var wall = WitcheryBlocks.ALL.get("mirrorwall").get();
        for (int origin : new int[]{-16, 0, 16}) {
            for (var pos : BlockPos.betweenClosed(new BlockPos(origin, 0, -16), new BlockPos(origin + 15, 31, -1))) {
                boolean room = (pos.getX() & 15) >= 4 && (pos.getX() & 15) <= 12
                        && (pos.getY() & 15) >= 6 && (pos.getY() & 15) <= 14
                        && (pos.getZ() & 15) >= 4 && (pos.getZ() & 15) <= 12;
                check(room ? maze.isEmptyBlock(pos) : maze.getBlockState(pos).is(wall), "room geometry at " + pos);
            }
        }
        var shell = new BlockPos(-16, 0, -16);
        var state = maze.getBlockState(shell);
        check(state.is(wall) && state.getDestroySpeed(maze, shell) < 0 && Block.getDrops(state, maze, shell, null).isEmpty()
                && !state.getCollisionShape(maze, shell).isEmpty(), "impermeable wall without drops");
        var highest = new BlockPos(-12, MirrorGenerator.roomLevels() == 8 ? 127 : 254, -8);
        check(maze.getBlockState(highest.north(6)).is(wall) && maze.isEmptyBlock(highest.north(6).above()), "generation height ends at the configured ceiling");
    }

    private static final class Suite {
        private final ServerLevel home;
        private final ServerLevel spirit;
        private final ServerLevel maze;
        private final long time;
        private final List<FakePlayer> players = new ArrayList<>();
        private final List<Placed> fixtures = new ArrayList<>();
        private final List<ItemEntity> drops = new ArrayList<>();
        private final List<BlockPos> rooms = new ArrayList<>();
        private FakePlayer a;
        private FakePlayer b;
        private BlockPos roomA;
        private BlockPos roomB;

        private Suite(ServerLevel home, ServerLevel spirit, ServerLevel maze) {
            this.home = home;
            this.spirit = spirit;
            this.maze = maze;
            this.time = home.getGameTime();
        }

        void setup() {
            for (var pos : List.of(A, B, A.west(31), A.west(32), A.above(15))) {
                check(home.isEmptyBlock(pos) && home.isEmptyBlock(pos.below()), "clear Overworld fixture at " + pos);
            }
            check(maze.isEmptyBlock(BLOCKED_ROOM), "clear occupied-room fixture");
            placeFixture(maze, BLOCKED_ROOM);
            a = join(home, FIRST);
            b = join(home, SECOND);
            a.getInventory().setItem(7, new ItemStack(Items.AMETHYST_SHARD, 3));
            b.getInventory().setItem(7, new ItemStack(Items.EMERALD, 5));
            placeMirror(home, A, FACE_A, a, mirrorItem());
            placeMirror(home, B, FACE_B, b, mirrorItem());
            // An intact pair from before mirrors had block entities.
            home.removeBlockEntity(B);
            home.removeBlockEntity(B.below());

            var lone = A.south(4);
            check(home.isEmptyBlock(lone), "clear old single fixture");
            home.setBlockAndUpdate(lone, ordinary().defaultBlockState());
            fixtures.add(new Placed(home, lone));
            touch(home, lone, Direction.NORTH, a);
            check(a.level() == home, "old single block has no passage");
            touch(home, A, FACE_A, a, false);
            check(a.level() == home, "wrong facing leaves player in Overworld");
            walkInto(home, A, FACE_A, a);
            roomA = destination(home, A);
            rooms.add(roomA);
            check(a.level() == maze && roomA.equals(new BlockPos(4, 24, 8)), "first entrance skips obstructed room");
            check(maze.getBlockState(roomA).getDestroySpeed(maze, roomA) < 0
                    && Block.getDrops(maze.getBlockState(roomA), maze, roomA, maze.getBlockEntity(roomA)).isEmpty(),
                    "inside mirror is unbreakable with no loot");
            freeze(roomA);
            touch(home, A, FACE_A, b);
            check(b.level() == home, "receiving mirror rejects repeat within 60 ticks");
            elapse(60);
            touch(home, A, FACE_A, b);
            check(b.level() == maze && reflections(roomA).size() == 1, "two players share one reflection");
            touch(maze, roomA, Direction.EAST, b);
            check(b.level() == home, "can leave before victory");
            touch(home, B, FACE_B, b);
            roomB = destination(home, B);
            rooms.add(roomB);
            check(b.level() == maze && roomB.equals(new BlockPos(4, 40, 8)), "old complete pair gets another room");
            freeze(roomB);

            b.teleportTo(home, A.getX() + 2.5, A.getY(), A.getZ() + 0.5, Set.of(), 0, 0, true);
            var altar = altar(home, A.south(5), 5000);
            sphere(b, A, FACE_A);
            check(b.getMainHandItem().is(WitcheryItems.ALL.get("dupgrenade").get()) && altar.getPower() == 3000,
                    "ordinary mirror exchanges sphere for 2000 power");
            var opponent = reflections(roomA).getFirst();
            opponent.hurtServer(maze, maze.damageSources().genericKill(), 1000);
            check(reflections(roomA).isEmpty() && MirrorWorld.victorious(home, A) && !MirrorWorld.victorious(home, B),
                    "only defeated room records victory");
            opponent.discard();
            sphere(b, A.below(), FACE_A);
            check(b.getMainHandItem().is(WitcheryItems.ALL.get("ingredient_quartzsphere").get()) && altar.getPower() == 3000,
                    "victory disables sphere exchange on the lower half");
            removeFixture(home, altar.getBlockPos());
            elapse(60);
            touch(home, B, FACE_B, b);
            check(b.level() == maze && reflections(roomB).size() == 1, "second reflection remains alive after reentering");
            var pearl = NeoForge.EVENT_BUS.post(new EntityTeleportEvent.EnderEntity(a, 0, 70, 0));
            check(pearl.isCanceled() && WitcheryDimensions.blocksWaystone(home, maze)
                    && WitcheryDimensions.blocksWaystone(maze, spirit) && !WitcheryDimensions.blocksWaystone(maze, maze),
                    "mirror boundaries reject ender and cross-world waystone travel");
            checkRecall(a, home, A);
            a.snapTo(Vec3.atBottomCenterOf(roomA.east(6).below()));
            chant(a, false);
            check(a.blockPosition().equals(roomA.east().below()), "chant reaches own entrance");
        }

        void restore(CompoundTag saved) {
            roomA = destination(home, A);
            roomB = destination(home, B);
            rooms.addAll(List.of(roomA, roomB));
            a = restorePlayer(saved.getCompoundOrEmpty("first"), FIRST);
            b = restorePlayer(saved.getCompoundOrEmpty("second"), SECOND);
            check(a.getInventory().getItem(7).is(Items.AMETHYST_SHARD) && a.getInventory().getItem(7).getCount() == 3
                    && b.getInventory().getItem(7).is(Items.EMERALD) && b.getInventory().getItem(7).getCount() == 5,
                    "inventories saved independently");
            check(MirrorWorld.victorious(home, A) && !MirrorWorld.victorious(home, B)
                    && reflections(roomA).isEmpty() && reflections(roomB).size() == 1, "saved victory and live opponent");
            check(destination(maze, roomA).equals(A) && destination(maze, roomB).equals(B), "both reverse links survived");
            fixtures.addAll(List.of(new Placed(maze, BLOCKED_ROOM), new Placed(home, A.relative(FACE_A.getOpposite())),
                    new Placed(home, B.relative(FACE_B.getOpposite())), new Placed(home, A), new Placed(home, B)));
        }

        CompoundTag save() {
            var saved = new CompoundTag();
            saved.put("first", savePlayer(a));
            saved.put("second", savePlayer(b));
            return saved;
        }

        void finish() {
            elapse(240);
            var away = Vec3.atBottomCenterOf(roomA.east(6).below());
            a.snapTo(away);
            chant(a, false);
            check(a.position().equals(away), "send me home cooldown survives reconnect or restart");
            var bed = bed(maze, roomA.offset(2, -2, 2));
            a.setRespawnPosition(new FakePlayer.RespawnConfig(LevelData.RespawnData.of(maze.dimension(), bed, 0, 0), true), false);
            chant(a, true);
            check(a.level() == maze && a.blockPosition().distSqr(bed) <= 6, "give up first uses the bed in the current world");
            removeFixture(maze, bed);
            removeFixture(maze, bed.west());
            a.setRespawnPosition(null, false);
            touch(maze, roomA, Direction.EAST, b);
            check(b.level() == maze, "player cannot exit through the other player's entry");
            chant(b, true);
            check(b.level() == home, "give up without bed reaches Overworld spawn");
            touch(home, B, FACE_B, b);
            check(b.level() == maze, "reenter second room");
            chant(b, true);
            check(b.level() == maze, "give up has its own cooldown");

            var carrier = join(home, new GameProfile(UUID.randomUUID(), "MirrorCarrier"));
            var carryAt = B.south(6);
            check(home.isEmptyBlock(carryAt.below()), "carrier floor fixture clear");
            placeFixture(home, carryAt.below());
            carrier.snapTo(Vec3.atBottomCenterOf(carryAt));
            var portable = breakMirror(home, A, carrier);
            check(portable.get(WitcheryComponents.MIRROR_LINK.get()) != null
                    && portable.get(WitcheryComponents.MIRROR_LINK.get()).demonKilled(), "upper-half break preserves link and victory");
            placeMirror(home, A, FACE_A, carrier, mirrorItem());
            carrier.getInventory().setItem(4, portable);
            touch(maze, roomA, Direction.EAST, a);
            check(a.level() == home && a.blockPosition().equals(carryAt), "lost mirror finds its carrier rather than an unrelated mirror");

            check(spirit.isEmptyBlock(MOVED) && spirit.isEmptyBlock(MOVED.below()), "clear moved mirror fixture");
            placeMirror(spirit, MOVED, Direction.SOUTH, carrier, portable);
            carrier.getInventory().setItem(4, ItemStack.EMPTY);
            check(MirrorWorld.victorious(spirit, MOVED) && destination(spirit, MOVED).equals(roomA), "moved mirror preserves victory and room");
            a.teleportTo(spirit, MOVED.getX() + 2.5, MOVED.getY(), MOVED.getZ() + 1.5, Set.of(), 0, 0, true);
            touch(spirit, MOVED, Direction.SOUTH, a);
            check(a.level() == maze && reflections(roomA).isEmpty(), "reentry through moved mirror does not respawn reflection");
            var front = MOVED.south().below();
            placeFixture(spirit, front);
            touch(maze, roomA, Direction.EAST, a);
            check(a.level() == maze, "blocked receiving side refuses travel safely");
            spirit.removeBlock(front, false);
            touch(maze, roomA, Direction.EAST, a);
            check(a.level() == spirit && a.blockPosition().equals(front), "exit tracks placement in another dimension");

            var last = B.relative(FACE_B).below();
            placeFixture(home, last.below());
            var secondMirror = breakMirror(home, B.below(), carrier);
            check(secondMirror.get(WitcheryComponents.MIRROR_LINK.get()) != null
                    && !secondMirror.get(WitcheryComponents.MIRROR_LINK.get()).demonKilled(), "lower-half break also preserves link");
            elapse(60);
            touch(maze, roomB, Direction.EAST, b);
            var feet = b.blockPosition();
            check(b.level() == home && feet.distSqr(B) <= 25
                    && home.getBlockState(feet.below()).isFaceSturdy(home, feet.below(), Direction.UP),
                    "lost item falls back to safe ground at last address: " + b.level().dimension() + " " + feet);
            localPaths(carrier, a);
            checkRecall(b, maze, roomB);
            fallbackBed(carrier);
            poweredPath(carrier);
        }

        private void localPaths(FakePlayer carrier, FakePlayer player) {
            var far = MOVED.north(31);
            var above = MOVED.above(15);
            var tooFar = MOVED.north(32);
            check(spirit.hasChunkAt(far), "load the far side of the Spirit World fixture");
            placeMirror(spirit, far, Direction.NORTH, carrier, mirrorItem());
            placeMirror(spirit, above, Direction.SOUTH, carrier, mirrorItem());
            touch(spirit, MOVED, Direction.SOUTH, player);
            check(player.level() == spirit && player.blockPosition().equals(far.north().below()), "facing mirror at 31 blocks takes priority");
            removeFixture(spirit, far);
            placeMirror(spirit, tooFar, Direction.NORTH, carrier, mirrorItem());
            touch(spirit, MOVED, Direction.SOUTH, player);
            check(player.level() == spirit && player.blockPosition().equals(above.south().below()), "vertical mirror at 15 blocks");
            removeFixture(spirit, above);
            var bounds = new AABB(tooFar).inflate(2);
            var before = spirit.getEntitiesOfClass(ItemEntity.class, bounds);
            carrier.setGameMode(GameType.CREATIVE);
            try {
                check(carrier.gameMode.destroyBlock(tooFar) && spirit.isEmptyBlock(tooFar.below())
                        && before.containsAll(spirit.getEntitiesOfClass(ItemEntity.class, bounds)),
                        "creative removes both halves without a drop");
            } finally {
                carrier.setGameMode(GameType.SURVIVAL);
            }
        }

        private void checkRecall(FakePlayer user, ServerLevel target, BlockPos pos) {
            Infusions.infuse(user, Infusions.OTHERWHERE, 10);
            user.setData(OtherwherePowers.RECALL, Optional.of(GlobalPos.of(target.dimension(), pos)));
            user.setShiftKeyDown(true);
            var before = user.position();
            check(!OtherwherePowers.onRelease(user, 1) && Infusions.charges(user) == 10 && user.position().equals(before),
                    "Otherwhere recall blocked without consuming charges");
            user.setShiftKeyDown(false);
        }

        private void fallbackBed(FakePlayer carrier) {
            var foot = A.south(9);
            for (var support : BlockPos.betweenClosed(foot.offset(-1, -1, -1), foot.offset(2, -1, 1))) {
                placeFixture(home, support.immutable());
            }
            var bed = bed(home, foot);
            carrier.setRespawnPosition(new FakePlayer.RespawnConfig(LevelData.RespawnData.of(home.dimension(), bed, 0, 0), true), false);
            touch(spirit, MOVED, Direction.SOUTH, carrier);
            check(carrier.level() == maze, "carrier enters the moved mirror");
            carrier.setRespawnPosition(new FakePlayer.RespawnConfig(LevelData.RespawnData.of(maze.dimension(), roomA, 0, 0), true), false);
            chant(carrier, true);
            check(carrier.level() == home && carrier.blockPosition().distSqr(bed) <= 6, "give up falls back to the saved Overworld bed");
        }

        private void poweredPath(FakePlayer carrier) {
            var from = new BlockPos(12, 56, 8);
            var to = new BlockPos(20, 56, 8);
            placeMirror(maze, from, Direction.WEST, carrier, mirrorItem());
            var start = Vec3.atBottomCenterOf(from.below()).add(0.44, 0.3, 0);
            var drop = new ItemEntity(maze, start.x, start.y, start.z, new ItemStack(Items.STICK, 2));
            drop.setNoGravity(true);
            maze.addFreshEntity(drop);
            drops.add(drop);
            touchItem(maze, from.below(), drop);
            check(drop.position().equals(start), "ordinary mirror needs power to cross a wall");
            var altar = altar(maze, from.west(2).north(2), 2999);
            touchItem(maze, from.below(), drop);
            check(drop.position().equals(start) && altar.getPower() == 2999, "insufficient altar charge is retained");
            fuel(altar, 5000);
            touchItem(maze, from.below(), drop);
            check(drop.blockPosition().equals(to.below()) && drop.getItem().getCount() == 2 && altar.getPower() == 2000,
                    "powered mirror moves a dropped item across the wall and consumes 3000");

            var top = WitcheryBlocks.ALL.get("mirrorblock2").get().defaultBlockState()
                    .setValue(MirrorBlock.PART, MirrorBlock.Part.UPPER).setValue(MirrorBlock.FACING, Direction.EAST);
            maze.setBlock(to.below(), top.setValue(MirrorBlock.PART, MirrorBlock.Part.LOWER), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            maze.setBlockAndUpdate(to, top);
            fixtures.add(new Placed(maze, to));
            altar = fuel(altar, 5000);
            drop.snapTo(start);
            touchItem(maze, from.below(), drop);
            check(drop.position().equals(start) && altar.getPower() == 5000, "cannot cross into a room with somebody else's entrance");
        }

        private void sphere(FakePlayer player, BlockPos pos, Direction face) {
            var sphere = new ItemStack(WitcheryItems.ALL.get("ingredient_quartzsphere").get());
            player.setItemInHand(InteractionHand.MAIN_HAND, sphere);
            var hit = new BlockHitResult(Vec3.atCenterOf(pos), face, pos, false);
            player.gameMode.useItemOn(player, home, sphere, InteractionHand.MAIN_HAND, hit);
        }

        private AltarBlockEntity altar(ServerLevel level, BlockPos pos, float power) {
            check(level.isEmptyBlock(pos), "altar fixture lies in air");
            level.setBlockAndUpdate(pos, WitcheryBlocks.ALL.get("altar").get().defaultBlockState());
            fixtures.add(new Placed(level, pos));
            if (level.getBlockEntity(pos) instanceof AltarBlockEntity altar) {
                altar.setCore(pos);
                return fuel(altar, power);
            }
            throw new IllegalStateException("altar fixture unavailable");
        }

        private AltarBlockEntity fuel(AltarBlockEntity altar, float power) {
            var level = altar.getLevel();
            var out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
            altar.saveWithoutMetadata(out);
            var data = out.buildResult();
            data.putFloat("Power", power);
            data.putFloat("MaxPower", power);
            altar.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), data));
            return altar;
        }

        private BlockPos bed(ServerLevel level, BlockPos foot) {
            var bottom = BuiltInRegistries.BLOCK.getValue(Identifier.withDefaultNamespace("red_bed"))
                    .defaultBlockState().setValue(BedBlock.FACING, Direction.EAST);
            var head = foot.east();
            level.setBlock(foot, bottom.setValue(BedBlock.PART, BedPart.FOOT), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            level.setBlockAndUpdate(head, bottom.setValue(BedBlock.PART, BedPart.HEAD));
            fixtures.add(new Placed(level, foot));
            fixtures.add(new Placed(level, head));
            return head;
        }

        private void placeMirror(ServerLevel level, BlockPos upper, Direction face, FakePlayer placer, ItemStack stack) {
            var wall = upper.relative(face.getOpposite());
            if (level.isEmptyBlock(wall)) placeFixture(level, wall);
            check(level.isEmptyBlock(upper) && level.isEmptyBlock(upper.below()), "mirror placement space at " + upper);
            if (placer.level() != level) {
                var at = Vec3.atBottomCenterOf(upper.relative(face, 2));
                check(placer.teleportTo(level, at.x, at.y, at.z, Set.of(), 0, 0, true), "placer reaches test dimension");
            }
            placer.setItemInHand(InteractionHand.MAIN_HAND, stack);
            var hit = new BlockHitResult(Vec3.atCenterOf(wall).relative(face, 0.5), face, wall, false);
            placer.gameMode.useItemOn(placer, level, stack, InteractionHand.MAIN_HAND, hit);
            check(level.getBlockEntity(upper) instanceof MirrorBlockEntity && level.getBlockEntity(upper.below()) instanceof MirrorBlockEntity
                    && level.getBlockState(upper).getValue(MirrorBlock.FACING) == face, "item places complete mirror at " + upper);
            fixtures.add(new Placed(level, upper));
        }

        private ItemStack breakMirror(ServerLevel level, BlockPos part, FakePlayer player) {
            if (player.level() != level) {
                var at = Vec3.atBottomCenterOf(part.south(2));
                check(player.teleportTo(level, at.x, at.y, at.z, Set.of(), 0, 0, true), "breaker reaches test dimension");
            }
            var bounds = new AABB(part).inflate(2);
            var before = level.getEntitiesOfClass(ItemEntity.class, bounds);
            check(player.gameMode.destroyBlock(part), "survival removes mirror at " + part);
            var found = level.getEntitiesOfClass(ItemEntity.class, bounds, item -> !before.contains(item) && item.getItem().is(mirrorItem().getItem()));
            drops.addAll(found);
            check(found.size() == 1 && found.getFirst().getItem().getCount() == 1, "exactly one dropped mirror");
            var stack = found.getFirst().getItem().copy();
            found.getFirst().discard();
            return stack;
        }

        private void placeFixture(ServerLevel level, BlockPos pos) {
            check(level.isEmptyBlock(pos), "empty fixture cell at " + pos);
            level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
            fixtures.add(new Placed(level, pos));
        }

        private FakePlayer join(ServerLevel level, GameProfile profile) {
            var player = TormentSelfTest.player(level, profile);
            player.snapTo(Vec3.atBottomCenterOf(A.south(3)));
            return register(level, player);
        }

        private FakePlayer register(ServerLevel level, FakePlayer player) {
            player.connection.markClientLoaded();
            player.setGameMode(GameType.SURVIVAL);
            player.setNoGravity(true);
            level.addNewPlayer(player);
            players.add(player);
            return player;
        }

        private FakePlayer restorePlayer(CompoundTag tag, GameProfile profile) {
            var player = TormentSelfTest.player(maze, profile);
            player.load(TagValueInput.create(ProblemReporter.DISCARDING, maze.registryAccess(), tag));
            return register(maze, player);
        }

        private CompoundTag savePlayer(FakePlayer player) {
            var out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, player.level().registryAccess());
            player.saveWithoutId(out);
            return out.buildResult();
        }

        private List<Reflection> reflections(BlockPos entry) {
            var mid = Vec3.atLowerCornerOf(entry.east(4));
            return maze.getEntitiesOfClass(Reflection.class, new AABB(mid, mid).inflate(7, 6, 7), Entity::isAlive);
        }

        private void freeze(BlockPos room) {
            var reflections = reflections(room);
            check(reflections.size() == 1, "one reflection near the centre of " + room);
            reflections.getFirst().setNoAi(true);
            reflections.getFirst().setNoGravity(true);
            reflections.getFirst().setPersistenceRequired();
        }

        private void elapse(int ticks) {
            home.getServer().getWorldData().overworldData().setGameTime(home.getGameTime() + ticks);
        }

        private void cleanup(boolean keep) {
            if (!keep) {
                for (var fixture : fixtures.reversed()) removeFixture(fixture.level(), fixture.pos());
                for (var room : rooms) {
                    reflections(room).forEach(Entity::discard);
                    removeFixture(maze, room);
                }
            } else if (fixtures.stream().anyMatch(fixture -> fixture.pos().equals(BLOCKED_ROOM))) {
                maze.removeBlock(BLOCKED_ROOM, false);
                home.removeBlock(A.south(4), false);
            }
            drops.forEach(Entity::discard);
            players.forEach(TormentSelfTest::disconnect);
            home.getServer().getWorldData().overworldData().setGameTime(time);
        }
    }

    private record Placed(ServerLevel level, BlockPos pos) {}

    private static void removeFixture(ServerLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        int flags = Block.UPDATE_ALL | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
        if (state.getBlock() instanceof MirrorBlock && state.getValue(MirrorBlock.PART) != MirrorBlock.Part.SINGLE) {
            boolean upper = state.getValue(MirrorBlock.PART) == MirrorBlock.Part.UPPER;
            var other = upper ? pos.below() : pos.above();
            if (level.getBlockState(other) == state.setValue(MirrorBlock.PART, upper ? MirrorBlock.Part.LOWER : MirrorBlock.Part.UPPER)) {
                level.setBlock(other, Blocks.AIR.defaultBlockState(), flags);
            }
        }
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), flags);
    }

    private static BlockPos destination(ServerLevel level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof MirrorBlockEntity mirror && mirror.link() != null) return mirror.link().destination().pos();
        throw new IllegalStateException("mirror has no link at " + pos);
    }

    private static Block ordinary() {
        return WitcheryBlocks.ALL.get("mirrorblock").get();
    }

    private static ItemStack mirrorItem() {
        return new ItemStack(WitcheryItems.ALL.get("mirror").get());
    }

    private static void touch(ServerLevel level, BlockPos upper, Direction face, FakePlayer player) {
        touch(level, upper, face, player, true);
    }

    private static void touch(ServerLevel level, BlockPos upper, Direction face, FakePlayer player, boolean lookInto) {
        check(player.level() == level, "test player is in the mirror's dimension");
        var lower = upper.below();
        var feet = Vec3.atBottomCenterOf(lower).relative(face.getOpposite(), 0.44);
        player.snapTo(feet.x, feet.y, feet.z, (lookInto ? face.getOpposite() : face).toYRot(), 0);
        player.tickCount = player.tickCount / 5 * 5 + 6;
        var bottom = level.getBlockState(lower);
        var top = level.getBlockState(upper);
        bottom.entityInside(level, lower, player, InsideBlockEffectApplier.NOOP, true);
        top.entityInside(level, upper, player, InsideBlockEffectApplier.NOOP, true);
    }

    private static void touchItem(ServerLevel level, BlockPos pos, ItemEntity item) {
        item.tickCount += item.tickCount == 0 ? 1 : 5;
        level.getBlockState(pos).entityInside(level, pos, item, InsideBlockEffectApplier.NOOP, true);
    }

    private static void walkInto(ServerLevel level, BlockPos upper, Direction face, FakePlayer player) {
        check(player.level() == level, "test player is in the mirror's dimension");
        var from = Vec3.atBottomCenterOf(upper.below().relative(face));
        player.snapTo(from.x, from.y, from.z, face.getOpposite().toYRot(), 0);
        player.tickCount = player.tickCount / 5 * 5 + 6;
        player.move(MoverType.SELF, Vec3.ZERO.relative(face.getOpposite(), 1.5));
        player.applyEffectsFromBlocks(from, player.position());
    }

    private static void chant(FakePlayer player, boolean giveUp) {
        try {
            player.level().getServer().getCommands().getDispatcher().execute(
                    giveUp ? "chant mirror mirror i give up" : "chant mirror mirror send me home", player.createCommandSourceStack());
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException exception) {
            throw new IllegalStateException("mirror chant command failed", exception);
        }
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new IllegalStateException("Mirror: " + message);
    }
}
