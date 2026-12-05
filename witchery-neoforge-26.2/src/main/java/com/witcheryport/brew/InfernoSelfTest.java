package com.witcheryport.brew;

import java.util.ArrayList;
import java.util.List;

import com.witcheryport.Witchery;
import com.witcheryport.entity.InfernoSplatter;
import com.witcheryport.entity.ThrownBrew;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class InfernoSelfTest {
    private static final BrewData INFERNO = new BrewData(List.of("minecraft:gunpowder", "witchery:ingredient_mandrakeroot",
            "minecraft:nether_wart", "witchery:ingredient_tearofthegoddess", "minecraft:glowstone_dust",
            "minecraft:blaze_rod", "witchery:ingredient_attunedstonecharged", "witchery:glintweed"), 0);

    private InfernoSelfTest() {
    }

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos at = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 28);
        BlockPos min = at.offset(-6, -2, -6);
        BlockPos max = at.offset(16, 8, 6);
        if (!level.hasChunksAt(min, max) || BlockPos.betweenClosedStream(min, max).anyMatch(pos -> !level.isEmptyBlock(pos))) {
            source.sendFailure(Component.literal("Inferno self-test needs loaded, empty sky near " + at.toShortString()));
            return 0;
        }
        Suite suite = new Suite(level, AABB.encapsulatingFullBlocks(min, max));
        try {
            suite.directBlock(at);
            suite.creatures(at.east(8));
            suite.fireRules(at.east(13));
            String summary = "Inferno self-test passed in " + level.dimension().identifier();
            Witchery.LOGGER.info(summary);
            source.sendSuccess(() -> Component.literal(summary), false);
            return 1;
        } catch (RuntimeException error) {
            Witchery.LOGGER.error("Inferno self-test FAILED", error);
            source.sendFailure(Component.literal("Inferno self-test FAILED: " + error.getMessage()));
            return 0;
        } finally {
            suite.clearSplatters();
            suite.fixtures.forEach(Entity::discard);
            suite.blocks.forEach(pos -> level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState()));
        }
    }

    private static final class Suite {
        private final ServerLevel level;
        private final AABB area;
        private final List<Entity> fixtures = new ArrayList<>();
        private final List<BlockPos> blocks = new ArrayList<>();

        Suite(ServerLevel level, AABB area) {
            this.level = level;
            this.area = area;
        }

        void directBlock(BlockPos at) {
            place(at, Blocks.STONE.defaultBlockState());
            place(at.east(2), Blocks.STONE.defaultBlockState());
            place(at.east(4), Blocks.STONE.defaultBlockState());
            blocks.addAll(List.of(at.above(), at.east(2).above(), at.east(4).above()));
            Brewing.applyToBlock(level, at, Direction.UP, 1, INFERNO.items(), new EffectModifiers(0.5, 0.5, true, null, null));
            check(splatters().isEmpty() && level.isEmptyBlock(at.above()), "a glancing block hit does not start Inferno");

            ThrownBrew bottle = new ThrownBrew(WitcheryEntities.BREW.get(), level);
            bottle.setItem(Brewing.bottle(INFERNO, new ItemStack(WitcheryItems.ALL.get("brewbottle").get())));
            bottle.setPos(Vec3.atCenterOf(at.above(3)));
            bottle.setDeltaMovement(0, -0.5, 0);
            check(level.addFreshEntity(bottle), "add thrown brew");
            fixtures.add(bottle);
            step(bottle);
            check(splatters().isEmpty(), "Inferno waits for the bottle to hit");
            while (bottle.isAlive() && bottle.tickCount < 15) step(bottle);
            check(!bottle.isAlive() && splatters().size() == 6 && level.isEmptyBlock(at.above()),
                    "a strength-three block hit throws six splashes before laying any fire");

            for (int generation = 0; generation < 3; generation++) {
                List<InfernoSplatter> wave = splatters();
                InfernoSplatter drop = wave.getFirst();
                wave.subList(1, wave.size()).forEach(Entity::discard);
                BlockPos stone = at.east(2 * generation);
                land(drop, stone);
                check(level.getBlockState(stone.above()).is(BlockTags.FIRE), "a splash lights the face it reaches");
                int expected = generation == 2 ? 0 : 5 - generation;
                check(splatters().size() == expected, "each surface hit loses a level and strength one ends the chain");
            }
        }

        void creatures(BlockPos at) {
            Pig direct = pig(at);
            Pig bystander = pig(at.south(2));
            Brewing.impact(level, INFERNO, direct.position(), direct, null, null, null);
            check(direct.getRemainingFireTicks() == 160 && bystander.getRemainingFireTicks() <= 0 && splatters().size() == 6,
                    "a direct creature hit burns for eight seconds and starts a spray, leaving a glancing bystander untouched");
            clearSplatters();
            Brewing.applyToEntity(level, bystander, INFERNO.items(), new EffectModifiers(0.25, 0.5, false, null, null));
            check(bystander.isOnFire() && splatters().isEmpty(), "weakened non-glancing contact ignites without starting a spray");

            direct.clearFire();
            InfernoSplatter sprite = new InfernoSplatter(WitcheryEntities.SPLATTER.get(), level);
            sprite.setPos(Vec3.atCenterOf(at.west(2)).add(0, 0.75, 0));
            sprite.setDeltaMovement(0.30, 0, 0);
            check(level.addFreshEntity(sprite), "add flying splash");
            fixtures.add(sprite);
            for (int i = 0; i < 10; i++) step(sprite);
            check(direct.getRemainingFireTicks() == 100 && sprite.isAlive() && sprite.getX() > direct.getX()
                    && splatters().size() == 1, "a splash lights a creature for five seconds and keeps flying without multiplying");
            sprite.discard();
        }

        void fireRules(BlockPos at) {
            BlockPos torch = at.above();
            place(at, Blocks.STONE.defaultBlockState());
            place(torch, Blocks.TORCH.defaultBlockState());
            land(unpoweredSplash(at), at);
            check(level.getBlockState(torch).is(Blocks.TORCH), "a splash cannot replace a non-replaceable block");

            BlockPos wet = at.south(2);
            place(wet, Blocks.STONE.defaultBlockState());
            place(wet.above(), Blocks.WATER.defaultBlockState());
            land(unpoweredSplash(wet), wet);
            check(level.getBlockState(wet.above()).is(Blocks.WATER), "a splash cannot replace water");

            BlockPos wall = at.north(2);
            place(wall, Blocks.STONE.defaultBlockState());
            InfernoSplatter sideways = unpoweredSplash(wall);
            sideways.setPos(Vec3.atCenterOf(wall.west(2)));
            sideways.setDeltaMovement(0.65, 0, 0);
            flyUntilHit(sideways);
            check(level.isEmptyBlock(wall.west()), "unsupported air on the side of stone does not catch fire");
        }

        private InfernoSplatter unpoweredSplash(BlockPos stone) {
            InfernoSplatter splash = new InfernoSplatter(WitcheryEntities.SPLATTER.get(), level);
            splash.setPos(Vec3.atCenterOf(stone.above(2)));
            check(level.addFreshEntity(splash), "add splash fixture");
            fixtures.add(splash);
            return splash;
        }

        private void land(InfernoSplatter splash, BlockPos stone) {
            splash.setPos(Vec3.atCenterOf(stone.above(2)));
            splash.setDeltaMovement(0, -0.65, 0);
            flyUntilHit(splash);
        }

        private void flyUntilHit(InfernoSplatter splash) {
            for (int i = 0; i < 12 && splash.isAlive(); i++) step(splash);
            check(!splash.isAlive(), "a surface consumes the incoming splash");
        }

        private void place(BlockPos at, BlockState state) {
            level.setBlockAndUpdate(at, state);
            blocks.add(at);
        }

        private Pig pig(BlockPos at) {
            Pig pig = EntityTypes.PIG.create(level, EntitySpawnReason.COMMAND);
            check(pig != null, "create pig fixture");
            pig.setNoAi(true);
            pig.setNoGravity(true);
            pig.setPersistenceRequired();
            pig.setPos(Vec3.atBottomCenterOf(at));
            check(level.addFreshEntity(pig), "add pig fixture");
            fixtures.add(pig);
            return pig;
        }

        private List<InfernoSplatter> splatters() {
            return level.getEntitiesOfClass(InfernoSplatter.class, area);
        }

        private void clearSplatters() {
            splatters().forEach(Entity::discard);
        }
    }

    private static void step(Entity entity) {
        entity.tickCount++;
        entity.tick();
    }

    private static void check(boolean condition, String details) {
        if (!condition) throw new IllegalStateException(details);
    }
}
