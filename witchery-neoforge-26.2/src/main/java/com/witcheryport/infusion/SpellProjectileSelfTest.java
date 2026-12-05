package com.witcheryport.infusion;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.entity.SpellProjectile;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

public final class SpellProjectileSelfTest {
    private static final SpellProjectile.Flight STANDARD = new SpellProjectile.Flight(0x51E266, 1, false, false, 0);

    private SpellProjectileSelfTest() {
    }

    public static int preview(ServerPlayer player) {
        var effect = new BranchSymbols.ProjectileEffect() {
            @Override
            public int cost(ServerPlayer caster) {
                return 0;
            }

            @Override
            public SpellProjectile.Flight flight() {
                return STANDARD;
            }

            @Override
            public void apply(ServerLevel level, LivingEntity caster, HitResult hit, Vec3 velocity, int strength) {
                String target = switch (hit) {
                    case EntityHitResult entity -> entity.getEntity().getName().getString();
                    case BlockHitResult block -> block.getBlockPos().toShortString();
                    default -> hit.getType().name();
                };
                player.sendSystemMessage(Component.literal("Spell projectile hit " + target));
            }
        };
        return effect.cast(player, 0) ? 1 : 0;
    }

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos base = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 30);
        if (!level.hasChunksAt(base.offset(-2, 0, -2), base.offset(2, 0, 10))) {
            source.sendFailure(Component.literal("Spell projectile selftest needs a loaded test area"));
            return 0;
        }
        for (int z = 0; z <= 10; z++) {
            if (!level.isEmptyBlock(base.south(z)) || !level.isEmptyBlock(base.above().south(z))) {
                source.sendFailure(Component.literal("Spell projectile selftest needs empty sky"));
                return 0;
            }
        }
        FakePlayer caster = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "SpellFlightTest"));
        caster.snapTo(base.getX() + 0.5, base.getY(), base.getZ() + 0.5, 0, 0);
        var hits = new ArrayList<HitResult>();
        var failures = new ArrayList<String>();
        var shots = new ArrayList<SpellProjectile>();
        var target = EntityTypes.COW.create(level, EntitySpawnReason.COMMAND);
        if (target == null) {
            source.sendFailure(Component.literal("Spell projectile selftest could not create its target"));
            return 0;
        }
        target.setNoAi(true);
        target.setNoGravity(true);
        target.setPersistenceRequired();
        target.snapTo(base.getX() + 0.5, base.getY() + 0.4, base.getZ() + 6.5, 0, 0);
        SpellProjectile.Impact record = (world, owner, hit, velocity, strength) -> {
            check(failures, world == level && owner == caster, "impact uses the launching caster and level");
            check(failures, strength == 2, "impact receives the spell strength");
            hits.add(hit);
        };
        BlockPos wall = base.above().south(8);
        BlockPos nearWall = base.above().south();
        try {
            level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
            level.addFreshEntity(target);
            var entityShot = launch(level, caster, STANDARD, 2, record, shots);
            tick(level, entityShot, 2);
            check(failures, !entityShot.isRemoved() && hits.isEmpty() && entityShot.getDeltaMovement().z > 0.5
                    && Math.abs(entityShot.getY() - (caster.getEyeY() - 0.1)) < 0.001, "spell accelerates in the look direction before impact");
            tick(level, entityShot, 20);
            check(failures, entityShot.isRemoved() && hits.size() == 1 && hits.getFirst() instanceof EntityHitResult entity
                    && entity.getEntity() == target, "the first entity in front of a wall is hit exactly once");

            hits.clear();
            level.setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(nearWall, Blocks.STONE.defaultBlockState());
            var blockShot = launch(level, caster, STANDARD, 2, record, shots);
            tick(level, blockShot, 20);
            check(failures, blockShot.isRemoved() && hits.size() == 1 && hits.getFirst() instanceof BlockHitResult block
                    && block.getType() == HitResult.Type.BLOCK && block.getBlockPos().equals(nearWall)
                    && block.getDirection() == Direction.NORTH, "a point-blank wall shields the creature and receives one impact on its near face");
            target.discard();
            level.setBlockAndUpdate(nearWall, Blocks.AIR.defaultBlockState());

            hits.clear();
            var fallingFlight = new SpellProjectile.Flight(0x331166, 2, true, true, 0);
            var fallingShot = launch(level, caster, fallingFlight, 1,
                    (world, owner, hit, velocity, strength) -> hits.add(hit), shots);
            tick(level, fallingShot, 16);
            check(failures, hits.isEmpty() && !fallingShot.isRemoved()
                    && fallingShot.getY() < caster.getEyeY() - 4 && fallingShot.getZ() > caster.getZ() + 5,
                    "a level-one falling spell travels forward while dropping");
            fallingShot.discard();

            caster.setXRot(-90);
            var timedShot = launch(level, caster, new SpellProjectile.Flight(0x331166, 2, true, true, 8), 2, record, shots);
            tick(level, timedShot, 7);
            check(failures, hits.isEmpty() && !timedShot.isRemoved() && timedShot.getY() > caster.getEyeY(),
                    "an enhanced spell stays aloft and waits for its fuse");
            tick(level, timedShot, 5);
            check(failures, timedShot.isRemoved() && hits.size() == 1 && hits.getFirst().getType() == HitResult.Type.MISS,
                    "a fuse applies its effect once in midair");

            hits.clear();
            var missedShot = launch(level, caster, STANDARD, 2, record, shots);
            tick(level, missedShot, 199);
            check(failures, !missedShot.isRemoved(), "an unobstructed shot stays in flight for up to 200 ticks");
            tick(level, missedShot, 5);
            check(failures, missedShot.isRemoved() && hits.isEmpty(), "an ordinary miss expires without applying its effect");
        } catch (RuntimeException exception) {
            Witchery.LOGGER.error("Spell projectile self-test exception", exception);
            failures.add(exception.toString());
        } finally {
            shots.forEach(SpellProjectile::discard);
            target.discard();
            caster.discard();
            level.removeBlock(nearWall, false);
            level.removeBlock(wall, false);
        }
        if (!failures.isEmpty()) {
            String message = "Spell projectile self-test FAILED: " + String.join("; ", failures);
            Witchery.LOGGER.error(message);
            source.sendFailure(Component.literal(message));
            return 0;
        }
        String message = "Spell projectile self-test: all checks passed";
        Witchery.LOGGER.info(message);
        source.sendSuccess(() -> Component.literal(message), false);
        return 1;
    }

    private static SpellProjectile launch(ServerLevel level, LivingEntity caster, SpellProjectile.Flight flight, int strength,
            SpellProjectile.Impact impact, List<SpellProjectile> shots) {
        var shot = SpellProjectile.launch(level, caster, flight, strength, impact);
        if (shot == null) {
            throw new IllegalStateException("could not spawn test spell");
        }
        shots.add(shot);
        return shot;
    }

    private static void tick(ServerLevel level, SpellProjectile shot, int ticks) {
        for (int i = 0; i < ticks; i++) {
            if (shot.isRemoved()) {
                shot.tick();
            } else {
                level.tickNonPassenger(shot);
            }
        }
    }

    private static void check(List<String> failures, boolean condition, String message) {
        if (!condition) {
            failures.add(message);
        }
    }
}
