package com.witcheryport.block;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryBlocks;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

import java.util.List;
import java.util.UUID;

public final class StatueSelfTest {
    private static final List<String> IDS = List.of("decursedirected", "decurseteleport", "statuegoddess");

    private StatueSelfTest() {}

    public static int run(CommandSourceStack source, String mode) {
        ServerLevel level = source.getLevel();
        BlockPos at = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 25);
        boolean resume = mode.equals("resume");
        if (!level.hasChunksAt(at.offset(-4, 0, -4), at.offset(6, 0, 4))
                || !level.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(5)).isEmpty()) {
            source.sendFailure(Component.literal("Statue test needs loaded, item-free sky at " + at));
            return 0;
        }
        for (int i = 0; i < IDS.size(); i++) {
            BlockPos pos = at.east(i * 2);
            if (resume ? !level.getBlockState(pos).is(block(i)) || !level.getBlockState(pos.below()).is(Blocks.STONE)
                    || !savedOwner(level, pos)
                    : !level.isEmptyBlock(pos) || !level.isEmptyBlock(pos.below())) {
                source.sendFailure(Component.literal("Unexpected statue fixture at " + pos));
                return 0;
            }
        }
        for (var pos : BlockPos.betweenClosed(at, at.east(4).atY(level.getMaxY()))) {
            if ((!resume || pos.getY() != at.getY()) && !level.isEmptyBlock(pos)) {
                source.sendFailure(Component.literal("Expected clear sky at " + pos));
                return 0;
            }
        }
        var owner = player(level, 1, "StatueMaker");
        var other = player(level, 2, "StatueVisitor");
        boolean keep = false;
        try {
            for (int i = 0; i < IDS.size(); i++) {
                BlockPos pos = at.east(i * 2);
                Block statue = block(i);
                if (!resume) {
                    level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
                    check(place(level, pos, owner, statue, 90), statue + " placement");
                }
                check(level.getBlockState(pos).getValue(HorizontalDirectionalBlock.FACING) == Direction.EAST, statue + " facing");
                check(savedOwner(level, pos), statue + " saved owner");
                if (!mode.equals("save")) {
                    ownership(level, pos, statue, owner, other);
                    if (!resume) {
                        geometry(level, pos, statue, owner, i == 2);
                        mining(level, pos, statue, owner, other);
                        legacy(level, pos, statue, owner, other);
                    }
                }
            }
            keep = mode.equals("save");
            Witchery.LOGGER.info("Statues {} selftest passed at {}", mode, at);
            source.sendSuccess(() -> Component.literal("Statues " + mode + " selftest passed"), false);
            return 1;
        } catch (RuntimeException error) {
            Witchery.LOGGER.error("Statues {} selftest failed", mode, error);
            source.sendFailure(Component.literal("Statues " + mode + " failed: " + error.getMessage()));
            return 0;
        } finally {
            if (!keep) {
                for (int i = 0; i < IDS.size(); i++) {
                    var pos = at.east(i * 2);
                    for (int y : new int[] {-1, 0, 1, 2, 24, 25}) level.removeBlock(pos.above(y), false);
                }
                level.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(5)).forEach(ItemEntity::discard);
            }
        }
    }

    private static Block block(int i) {
        return WitcheryBlocks.ALL.get(IDS.get(i)).get();
    }

    private static boolean savedOwner(ServerLevel level, BlockPos pos) {
        var entity = level.getBlockEntity(pos);
        if (entity == null) return false;
        var data = entity.saveWithoutMetadata(level.registryAccess());
        return "StatueMaker".equals(data.getStringOr("WITCPlacer", ""))
                && new UUID(0x1205, 1).equals(data.read("OwnerUUID", UUIDUtil.CODEC).orElse(null));
    }

    private static FakePlayer player(ServerLevel level, int id, String name) {
        var player = new FakePlayer(level, new GameProfile(new UUID(0x1205, id), name));
        player.connection.markClientLoaded();
        player.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        return player;
    }

    private static boolean place(ServerLevel level, BlockPos pos, FakePlayer player, Block block, int yaw) {
        player.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 2.5, yaw, 0);
        var stack = new ItemStack(block);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(pos), Direction.UP, pos.below(), false);
        boolean placed = stack.getItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction();
        check(placed == stack.isEmpty(), "placement consumes exactly one on success");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        return placed && level.getBlockState(pos).is(block);
    }

    private static void hit(BlockPos pos, FakePlayer player, boolean sneak) {
        player.snapTo(Vec3.atBottomCenterOf(pos.south(2)));
        player.setShiftKeyDown(sneak);
        player.gameMode.handleBlockBreakAction(pos, Action.START_DESTROY_BLOCK, Direction.SOUTH, player.level().getMaxY(), 0);
        player.gameMode.handleBlockBreakAction(pos, Action.ABORT_DESTROY_BLOCK, Direction.SOUTH, player.level().getMaxY(), 0);
        player.setShiftKeyDown(false);
    }

    private static void drops(ServerLevel level, BlockPos pos, Block statue, int count) {
        var items = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1.5));
        check(items.stream().allMatch(item -> item.getItem().is(statue.asItem()))
                && items.stream().mapToInt(item -> item.getItem().getCount()).sum() == count, statue + " drops " + count);
        items.forEach(ItemEntity::discard);
    }

    private static void ownership(ServerLevel level, BlockPos pos, Block statue, FakePlayer owner, FakePlayer other) {
        hit(pos, owner, false);
        hit(pos, other, true);
        hit(pos, player(level, 2, "StatueMaker"), true);
        check(level.getBlockState(pos).is(statue), statue + " standing owner / stranger / same name");
        drops(level, pos, statue, 0);
        hit(pos, player(level, 1, "RenamedMaker"), true);
        check(level.isEmptyBlock(pos), statue + " sneaking owner after rename");
        drops(level, pos, statue, 1);
        check(place(level, pos, other, statue, 180), "reinstall");
        hit(pos, owner, true);
        check(level.getBlockState(pos).is(statue), "previous owner");
        hit(pos, other, true);
        check(level.isEmptyBlock(pos), "new owner");
        drops(level, pos, statue, 1);
    }

    private static void geometry(ServerLevel level, BlockPos pos, Block statue, FakePlayer owner, boolean tall) {
        for (int yaw : new int[] {0, 90, 180, 270}) {
            check(place(level, pos, owner, statue, yaw), "rotation placement");
            var state = level.getBlockState(pos);
            check(state.getValue(HorizontalDirectionalBlock.FACING) == owner.getDirection().getOpposite(), "rotation " + yaw);
            var shape = state.getShape(level, pos).bounds();
            check(shape.maxY == (tall ? 2 : 0.5) && level.isEmptyBlock(pos.above()), "single statue height");
            check(state.getDestroySpeed(level, pos) == 2.5F, "hardness");
            Vec3 center = Vec3.atCenterOf(pos.above()).add(0, 0.45, 0);
            var ray = level.clip(new ClipContext(center.add(0, 0, 2), center.add(0, 0, -2),
                    ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, owner));
            check(tall ? ray.getType() == HitResult.Type.BLOCK && ray.getBlockPos().equals(pos)
                    : ray.getType() == HitResult.Type.MISS, "upper targeting");
            check(level.noCollision(new AABB(pos.above()).deflate(0.2)) != tall, "upper collision");
            check(level.noCollision(new AABB(pos.south()).deflate(0.01)), "adjacent block");
            if (tall) {
                var axis = owner.getDirection().getAxis();
                check(Math.abs(shape.max(axis) - shape.min(axis) - 0.8) < 0.001, "depth follows facing");
                BlockPos wall = pos.above().west();
                level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
                try {
                    var blocked = level.clip(new ClipContext(center.add(-2, 0, 0), center,
                            ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, owner));
                    check(blocked.getType() == HitResult.Type.BLOCK && blocked.getBlockPos().equals(wall), "wall hides head");
                } finally {
                    level.removeBlock(wall, false);
                }
            }
            level.removeBlock(pos, false);
        }
        level.setBlockAndUpdate(pos.above(), Blocks.STONE.defaultBlockState());
        check(place(level, pos, owner, statue, 0) != tall && level.getBlockState(pos.above()).is(Blocks.STONE), "ceiling");
        level.removeBlock(pos.above(), false);
        level.removeBlock(pos, false);
        BlockPos top = pos.atY(level.getMaxY());
        level.setBlockAndUpdate(top.below(), Blocks.STONE.defaultBlockState());
        check(place(level, top, owner, statue, 0) != tall, "height limit");
        level.removeBlock(top, false);
        level.removeBlock(top.below(), false);
    }

    private static void mining(ServerLevel level, BlockPos pos, Block statue, FakePlayer owner, FakePlayer other) {
        check(place(level, pos, owner, statue, 0), "mine placement");
        other.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
        check(other.gameMode.destroyBlock(pos) && level.isEmptyBlock(pos), "ordinary mining");
        drops(level, pos, statue, 1);
        other.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        check(place(level, pos, owner, statue, 0), "bare hand fixture");
        check(other.gameMode.destroyBlock(pos) && level.isEmptyBlock(pos), "bare hand mining");
        drops(level, pos, statue, 0);
        check(place(level, pos, owner, statue, 0), "column placement");
        // A pre-existing column can also contain overlapping tall statues.
        level.setBlockAndUpdate(pos.above(), statue.defaultBlockState());
        statue.setPlacedBy(level, pos.above(), statue.defaultBlockState(), other, new ItemStack(statue));
        Block stop = statue == block(0) ? block(1) : block(0);
        level.setBlockAndUpdate(pos.above(2), stop.defaultBlockState());
        hit(pos, owner, true);
        check(level.isEmptyBlock(pos) && level.isEmptyBlock(pos.above()) && level.getBlockState(pos.above(2)).is(stop),
                "column uses clicked owner, stops at other type");
        drops(level, pos, statue, 2);
        level.removeBlock(pos.above(2), false);
        check(place(level, pos, owner, statue, 0), "creative placement fixture");
        level.setBlockAndUpdate(pos.above(), statue.defaultBlockState());
        other.gameMode.changeGameModeForPlayer(GameType.CREATIVE);
        hit(pos, other, false);
        other.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        check(level.isEmptyBlock(pos) && level.isEmptyBlock(pos.above()), "creative stranger");
        drops(level, pos, statue, 2);
    }

    private static void legacy(ServerLevel level, BlockPos pos, Block statue, FakePlayer owner, FakePlayer other) {
        level.setBlockAndUpdate(pos, statue.defaultBlockState());
        level.removeBlockEntity(pos);
        level.getBlockState(pos).useWithoutItem(level, other, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
        hit(pos, other, true);
        hit(pos, other, true);
        check(level.getBlockState(pos).is(statue), "unowned statue cannot be claimed");
        var tag = new CompoundTag();
        tag.putString("WITCPlacer", "StatueMaker");
        level.getBlockEntity(pos).loadCustomOnly(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), tag));
        hit(pos, other, true);
        check(level.getBlockState(pos).is(statue), "legacy stranger");
        hit(pos, owner, true);
        check(level.isEmptyBlock(pos), "legacy name");
        drops(level, pos, statue, 1);
    }

    private static void check(boolean passed, String label) {
        if (!passed) throw new IllegalStateException(label);
    }
}
