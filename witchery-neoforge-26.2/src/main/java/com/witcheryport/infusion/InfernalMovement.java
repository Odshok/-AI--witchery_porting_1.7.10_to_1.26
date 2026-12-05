package com.witcheryport.infusion;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Passive movement granted by the bat, spider and cave spider powers. */
public final class InfernalMovement {
    private static final double BAT_LIFT = 0.42F;
    private static final double SPIDER_LIFT = 0.3;
    private static final double WALL_REACH = 0.05;

    private InfernalMovement() {
    }

    /** Runs immediately before ordinary air movement and its collision checks. */
    public static void apply(Player player, boolean jumping) {
        int power = movementPower(player);
        Vec3 motion = player.getDeltaMovement();
        switch (power) {
            case InfernalPowers.BAT -> {
                if (jumping) {
                    if (!player.onGround()) {
                        player.setDeltaMovement(motion.x, BAT_LIFT, motion.z);
                    } else if (motion.y > 0) {
                        player.setDeltaMovement(motion.x, motion.y + 0.067F, motion.z);
                    }
                }
            }
            case InfernalPowers.CAVE_SPIDER, InfernalPowers.SPIDER -> {
                boolean sneaking = player.isShiftKeyDown();
                boolean hanging = sneaking && !player.onGround();
                if ((player.horizontalCollision || hanging) && touchesWall(player)) {
                    player.setDeltaMovement(motion.x, sneaking ? 0.0 : SPIDER_LIFT, motion.z);
                } else if (player.level().getBlockState(BlockPos.containing(player.getX(), player.getY() + 1, player.getZ())).isSolidRender()) {
                    player.setDeltaMovement(motion.x, motion.y * 0.6, motion.z);
                }
            }
            default -> {
            }
        }
    }

    /** The normal movement packet may contain the small ascent produced by a held jump. */
    public static boolean permitsBatAscent(ServerPlayer player, double rise) {
        return rise > 0 && rise <= BAT_LIFT + 1.0E-6 && player.getLastClientInput().jump()
                && movementPower(player) == InfernalPowers.BAT;
    }

    private static int movementPower(Player player) {
        if (!player.isAlive() || player.isSpectator() || player.getAbilities().flying || player.isFallFlying()
                || player.isPassenger() || player.isInWater() || player.isInLava()
                || !player.hasData(Infusions.STATE) || !player.hasData(InfernalPowers.BEAST)) {
            return 0;
        }
        var infusion = Infusions.get(player);
        var beast = player.getData(InfernalPowers.BEAST);
        return infusion.id() == Infusions.INFERNAL && infusion.charges() > 0 && beast.charges() > 0 ? beast.id() : 0;
    }

    private static boolean touchesWall(Player player) {
        // Deflate first to avoid treating the floor as a wall.
        AABB box = player.getBoundingBox().deflate(1.0E-5);
        for (Direction side : Direction.Plane.HORIZONTAL) {
            AABB probe = box.move(side.getStepX() * WALL_REACH, 0, side.getStepZ() * WALL_REACH);
            if (player.level().getBlockCollisions(player, probe).iterator().hasNext()) {
                return true;
            }
        }
        return false;
    }
}
