package com.witcheryport.prediction;

import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.block.entity.AltarBlockEntity;
import com.witcheryport.block.entity.CrystalBallBlockEntity;
import com.witcheryport.entity.ScryingEye;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

public final class RemoteViewingSelfTest {
    private RemoteViewingSelfTest() {
    }

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos ball = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 115);
        BlockPos altarPos = ball.west(2);
        BlockPos destination = ball.east(8);
        AABB area = new AABB(ball).inflate(18, 110, 18);
        if (!level.hasChunksAt(altarPos, destination) || !level.isEmptyBlock(ball)
                || !level.isEmptyBlock(ball.below()) || !level.isEmptyBlock(altarPos)
                || !eyes(level, area).isEmpty()) {
            source.sendFailure(Component.literal("Remote viewing self-test needs its own loaded, open area"));
            return 0;
        }
        var viewer = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "CrystalViewer"));
        Vec3 body = Vec3.atBottomCenterOf(ball.south(2));
        viewer.snapTo(body.x, body.y, body.z, 42, 0);
        // The real client test covers entity tracking and the camera payload. Give this fixture a local chunk view.
        viewer.setChunkTrackingView(ChunkTrackingView.of(viewer.chunkPosition(), 4));
        try {
            level.setBlockAndUpdate(ball.below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(ball, WitcheryBlocks.ALL.get("crystalball").get().defaultBlockState());
            level.setBlockAndUpdate(altarPos, WitcheryBlocks.ALL.get("altar").get().defaultBlockState());
            var altar = (AltarBlockEntity) level.getBlockEntity(altarPos);
            var crystal = (CrystalBallBlockEntity) level.getBlockEntity(ball);
            check(altar != null && crystal != null, "the crystal ball and altar are present");

            var stone = boundStone(GlobalPos.of(level.dimension(), destination));
            altar.chargeForTest(400);
            useBall(viewer, ball, stone);
            check(!viewer.isUsingItem() && eyes(level, area).isEmpty() && altar.getPower() == 400,
                    "less than 500 power cannot open the view");
            altar.chargeForTest(2200);
            var emptyKit = new ItemStack(WitcheryItems.ALL.get("taglockkit").get());
            useBall(viewer, ball, emptyKit);
            check(!viewer.isUsingItem() && altar.getPower() == 2200 && crystal.canBeUsed(), "an empty kit neither costs power nor tells a fortune");

            var otherLevel = level.dimension().equals(Level.OVERWORLD) ? Level.NETHER : Level.OVERWORLD;
            useBall(viewer, ball, boundStone(GlobalPos.of(otherLevel, destination)));
            check(!viewer.isUsingItem() && eyes(level, area).isEmpty(), "a stone for another dimension produces no camera");
            useBall(viewer, ball, boundStone(GlobalPos.of(level.dimension(), ball.east(151))));
            check(!viewer.isUsingItem() && eyes(level, area).isEmpty(), "a distant stone produces no camera");

            useBall(viewer, ball, stone);
            check(viewer.isUsingItem() && stone.getCount() == 1 && viewer.position().equals(body)
                    && altar.getPower() == 700 && crystal.canBeUsed(), "viewing costs 500 once, keeps the stone and leaves the body by the ball");
            var eye = onlyEye(level, area);
            check(eye.position().equals(Vec3.atCenterOf(destination)) && eye.getXRot() == 90 && eye.getYRot() == 42,
                    "the stone starts one downward-facing eye at the binding");
            for (int tick = 0; tick < 10; tick++) level.tickNonPassenger(eye);
            check(eye.getY() == destination.getY() + 5.5 && eye.isAlive(), "the eye rises half a block per tick");
            viewer.releaseUsingItem();
            check(eyes(level, area).isEmpty(), "releasing use immediately removes the eye");

            var own = new ItemStack(WitcheryItems.ALL.get("taglockkit").get());
            own.set(WitcheryComponents.BOUND_ENTITY, new WitcheryComponents.BoundEntity(viewer.getUUID(), viewer.getScoreboardName()));
            useBall(viewer, ball, own);
            eye = onlyEye(level, area);
            check(viewer.isUsingItem() && eye.position().equals(body) && own.getCount() == 1 && altar.getPower() == 200,
                    "the viewer's own taglock opens an eye at the body without consuming the kit");
            for (int tick = 0; tick < 199; tick++) level.tickNonPassenger(eye);
            check(eye.isAlive(), "the eye lasts until the 200th tick");
            level.tickNonPassenger(eye);
            RemoteViewing.tick(new PlayerTickEvent.Post(viewer));
            check(eye.isRemoved() && viewer.isUsingItem() && eyes(level, area).isEmpty() && altar.getPower() == 200,
                    "an expired eye ends the view without starting another while use is still held");
            viewer.releaseUsingItem();

            String result = "Remote viewing self-test passed in " + level.dimension().identifier();
            Witchery.LOGGER.info(result);
            source.sendSuccess(() -> Component.literal(result), false);
            return 1;
        } catch (RuntimeException error) {
            Witchery.LOGGER.error("Remote viewing self-test FAILED", error);
            source.sendFailure(Component.literal("Remote viewing self-test FAILED: " + error.getMessage()));
            return 0;
        } finally {
            RemoteViewing.stop(viewer);
            viewer.discard();
            level.removeBlock(ball, false);
            level.removeBlock(ball.below(), false);
            level.removeBlock(altarPos, false);
        }
    }

    private static ItemStack boundStone(GlobalPos address) {
        ItemStack stone = new ItemStack(WitcheryItems.ALL.get("ingredient_waystonebound").get());
        stone.set(WitcheryComponents.BOUND_LOCATION, address);
        return stone;
    }

    private static void useBall(FakePlayer viewer, BlockPos pos, ItemStack stack) {
        viewer.setItemInHand(InteractionHand.MAIN_HAND, stack);
        viewer.level().getBlockState(pos).useItemOn(stack, viewer.level(), viewer, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos), Direction.SOUTH, pos, false));
    }

    private static List<ScryingEye> eyes(ServerLevel level, AABB area) {
        return level.getEntitiesOfClass(ScryingEye.class, area, ScryingEye::isAlive);
    }

    private static ScryingEye onlyEye(ServerLevel level, AABB area) {
        var eyes = eyes(level, area);
        check(eyes.size() == 1, "there is one view eye");
        return eyes.getFirst();
    }

    private static void check(boolean passed, String behavior) {
        if (!passed) throw new IllegalStateException(behavior);
    }
}
