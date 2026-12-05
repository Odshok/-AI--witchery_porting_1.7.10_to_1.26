package com.witcheryport.infusion;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

public final class InfernalMovementSelfTest {
    private InfernalMovementSelfTest() {
    }

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos base = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 24);
        BlockPos wall = base.south();
        if (!level.hasChunksAt(base.north(3).west(2), wall.south(2).east(2))
                || BlockPos.betweenClosedStream(base.north(3).west(2), wall.south(2).east(2).above(3))
                        .anyMatch(pos -> !level.isEmptyBlock(pos))) {
            source.sendFailure(Component.literal("Infernal movement self-test needs loaded, empty test space"));
            return 0;
        }
        List<String> failures = new ArrayList<>();
        FakePlayer caster = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "WitcheryMovement"));
        caster.connection.markClientLoaded();
        caster.setGameMode(GameType.SURVIVAL);
        try {
            Infusions.infuse(caster, Infusions.INFERNAL, 4);
            caster.setData(InfernalPowers.BEAST.get(), new InfernalPowers.Beast(4, 3));
            Vec3 air = Vec3.atBottomCenterOf(base.north(2));
            reset(caster, air, new Vec3(0.1, -0.15, 0), true, false);
            caster.travel(Vec3.ZERO);
            check(failures, near(caster.getY() - air.y, 0.42) && near(caster.getX() - air.x, 0.1)
                    && !caster.getAbilities().mayfly && !caster.getAbilities().flying, "bat jump lifts in the air with normal horizontal motion");
            check(failures, Infusions.charges(caster) == 4 && caster.getData(InfernalPowers.BEAST.get()).charges() == 3,
                    "bat lift spends neither charge pool");
            reset(caster, air, new Vec3(0, -0.15, 0), false, false);
            caster.travel(Vec3.ZERO);
            check(failures, caster.getY() < air.y, "releasing jump permits descent");
            caster.setData(InfernalPowers.BEAST.get(), new InfernalPowers.Beast(4, 0));
            reset(caster, air, new Vec3(0, -0.15, 0), true, false);
            caster.travel(Vec3.ZERO);
            check(failures, caster.getY() < air.y, "the spent bat power cannot lift the player");
            caster.setData(InfernalPowers.BEAST.get(), new InfernalPowers.Beast(4, 3));
            Infusions.infuse(caster, Infusions.INFERNAL, 0);
            reset(caster, air, new Vec3(0, -0.15, 0), true, false);
            caster.travel(Vec3.ZERO);
            check(failures, caster.getY() < air.y, "an empty infusion cannot lift the player");

            for (int i = 0; i < 3; i++) level.setBlockAndUpdate(wall.above(i), Blocks.STONE.defaultBlockState());
            Vec3 againstWall = new Vec3(base.getX() + 0.5, base.getY(), wall.getZ() - 0.3);
            Infusions.infuse(caster, Infusions.INFERNAL, 4);
            for (int spider : new int[] {1, 2}) {
                caster.setData(InfernalPowers.BEAST.get(), new InfernalPowers.Beast(spider, 3));
                reset(caster, againstWall, new Vec3(0, -0.12, 0.1), false, true);
                caster.travel(Vec3.ZERO);
                check(failures, near(caster.getY() - againstWall.y, 0.3) && near(caster.getZ(), againstWall.z),
                        "spider " + spider + " climbs the wall without moving through it");
                caster.setShiftKeyDown(true);
                caster.horizontalCollision = false;
                caster.travel(Vec3.ZERO);
                check(failures, near(caster.getY() - againstWall.y, 0.3), "sneaking holds position despite a missing collision flag");
            }
            check(failures, Infusions.charges(caster) == 4 && caster.getData(InfernalPowers.BEAST.get()).charges() == 3,
                    "climbing spends neither charge pool");
            reset(caster, air, new Vec3(0, -0.15, 0), false, true);
            caster.travel(Vec3.ZERO);
            check(failures, caster.getY() < air.y, "a collision flag alone cannot climb without a wall");
            caster.setData(InfernalPowers.BEAST.get(), new InfernalPowers.Beast(2, 0));
            reset(caster, againstWall, new Vec3(0, -0.15, 0.1), false, true);
            caster.travel(Vec3.ZERO);
            check(failures, caster.getY() < againstWall.y, "an exhausted spider power cannot climb");
            caster.setData(InfernalPowers.BEAST.get(), new InfernalPowers.Beast(2, 3));
            Infusions.clear(caster);
            reset(caster, againstWall, new Vec3(0, -0.15, 0.1), false, true);
            caster.travel(Vec3.ZERO);
            check(failures, caster.getY() < againstWall.y, "losing the infernal infusion cancels climbing");
        } catch (RuntimeException exception) {
            Witchery.LOGGER.error("Infernal movement self-test crashed", exception);
            failures.add(exception.toString());
        } finally {
            caster.discard();
            for (int i = 0; i < 3; i++) level.setBlock(wall.above(i), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
        }
        if (!failures.isEmpty()) {
            String message = "Infernal movement self-test FAILED: " + String.join("; ", failures);
            Witchery.LOGGER.error(message);
            source.sendFailure(Component.literal(message));
            return 0;
        }
        Witchery.LOGGER.info("Infernal movement self-test: all checks passed");
        source.sendSuccess(() -> Component.literal("Infernal movement self-test: all checks passed"), false);
        return 1;
    }

    private static void reset(FakePlayer caster, Vec3 position, Vec3 motion, boolean jumping, boolean collision) {
        caster.snapTo(position);
        caster.setOnGround(false);
        caster.setShiftKeyDown(false);
        caster.setJumping(jumping);
        caster.horizontalCollision = collision;
        caster.setDeltaMovement(motion);
    }

    private static boolean near(double value, double expected) {
        return Math.abs(value - expected) < 0.001;
    }

    private static void check(List<String> failures, boolean passed, String message) {
        if (!passed) failures.add(message);
    }
}
