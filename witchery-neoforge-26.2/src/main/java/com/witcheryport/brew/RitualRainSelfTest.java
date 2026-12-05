package com.witcheryport.brew;

import java.util.ArrayList;
import java.util.List;

import com.witcheryport.Witchery;
import com.witcheryport.entity.BrewDroplet;
import com.witcheryport.registry.WitcheryEntities;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class RitualRainSelfTest {
    private static final String LIQUID = "witchery:ingredient_wormwood";
    private static final String GAS = "witchery:ingredient_batwool";
    private static final String TRIGGERED = "minecraft:zombie_head";

    private RitualRainSelfTest() {
    }

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos cauldron = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 48);
        BlockPos destination = cauldron.east(48);
        BlockPos min = cauldron.offset(-16, -1, -16);
        BlockPos max = destination.offset(16, 36, 16);
        if (!level.hasChunksAt(min, max) || BlockPos.betweenClosedStream(min, max).anyMatch(pos -> !level.isEmptyBlock(pos))) {
            source.sendFailure(Component.literal("Ritual rain self-test needs loaded, empty sky from " + min.toShortString() + " to " + max.toShortString()));
            return 0;
        }

        AABB area = AABB.encapsulatingFullBlocks(min, max);
        List<Entity> fixtures = new ArrayList<>();
        List<BlockPos> blocks = new ArrayList<>();
        try {
            BrewData rain = brew(LIQUID);
            GlobalPos address = GlobalPos.of(level.dimension(), destination);
            check(BrewRitual.update(level, cauldron, rain, 0, 1, address, null) == BrewRitual.Status.FAILED_DISTANCE,
                    "an out-of-range waystone cannot start a rain ritual");
            for (int pulse = 1; pulse <= 10; pulse++) {
                BrewRitual.Status expected = pulse < 10 ? BrewRitual.Status.ONGOING : BrewRitual.Status.COMPLETE;
                check(BrewRitual.update(level, cauldron, rain, 6, pulse, address, null) == expected, "liquid ritual pulse duration");
            }
            List<BrewDroplet> rainAtDestination = level.getEntitiesOfClass(BrewDroplet.class, area);
            fixtures.addAll(rainAtDestination);
            check(rainAtDestination.size() >= 3 && rainAtDestination.stream().allMatch(drop ->
                    drop.blockPosition().atY(destination.getY()).distSqr(destination) <= 16 * 16),
                    "rain falls around the waystone's position instead of the cauldron");

            // Give different drops their own collision fixtures under the randomized flight columns.
            BrewDroplet groundDrop = rainAtDestination.getFirst();
            BlockPos ground = groundDrop.blockPosition().atY(destination.getY());
            BrewDroplet roofDrop = separateDrop(rainAtDestination, ground);
            BlockPos underRoof = roofDrop.blockPosition().atY(destination.getY());
            BrewDroplet entityDrop = separateDrop(rainAtDestination, ground, underRoof);
            BlockPos target = entityDrop.blockPosition().atY(destination.getY());
            BlockPos roof = underRoof.above(4);
            for (BlockPos pos : List.of(ground, underRoof, roof, target.below())) {
                placeStone(level, blocks, pos);
            }
            Pig sheltered = pig(level, fixtures, underRoof.above());
            Pig struck = pig(level, fixtures, target);
            Pig beside = pig(level, fixtures, target.south());
            groundDrop.tick();
            entityDrop.tick();
            check(level.getBlockState(ground).is(Blocks.STONE) && !struck.hasEffect(MobEffects.SPEED),
                    "the payload waits while the drops are airborne");

            // Reload an airborne drop and exercise its saved payload through the real collision path.
            TagValueOutput saved = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
            groundDrop.saveWithoutId(saved);
            groundDrop.discard();
            BrewDroplet restored = new BrewDroplet(WitcheryEntities.DROPLET.get(), level);
            restored.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), saved.buildResult()));
            check(level.addFreshEntity(restored), "restore airborne drop");
            fixtures.add(restored);
            fall(restored);
            check(level.getBlockState(ground).is(Blocks.COBBLESTONE), "restored rain works on the struck block");
            fall(roofDrop);
            check(level.getBlockState(roof).is(Blocks.COBBLESTONE) && level.getBlockState(underRoof).is(Blocks.STONE)
                    && !sheltered.hasEffect(MobEffects.SPEED), "the roof intercepts the rain above the ground and sheltered creature");
            fall(entityDrop);
            check(struck.hasEffect(MobEffects.SPEED) && !beside.hasEffect(MobEffects.SPEED)
                    && level.getBlockState(target.below()).is(Blocks.STONE), "a creature takes the direct hit without splashing neighbors or the floor");

            checkOtherModes(level, fixtures, blocks, cauldron);
            check(level.getEntitiesOfClass(BrewDroplet.class, new AABB(cauldron).inflate(16, 40, 16)).isEmpty(),
                    "gas and triggered rituals do not release rain");

            String result = "Ritual rain self-test passed in " + level.dimension().identifier();
            Witchery.LOGGER.info(result);
            source.sendSuccess(() -> Component.literal(result), false);
            return 1;
        } catch (RuntimeException error) {
            Witchery.LOGGER.error("Ritual rain self-test FAILED", error);
            source.sendFailure(Component.literal("Ritual rain self-test FAILED: " + error.getMessage()));
            return 0;
        } finally {
            fixtures.forEach(Entity::discard);
            blocks.forEach(pos -> level.removeBlock(pos, false));
        }
    }

    private static BrewDroplet separateDrop(List<BrewDroplet> drops, BlockPos... occupied) {
        for (BrewDroplet drop : drops) {
            boolean separate = true;
            for (BlockPos pos : occupied) {
                if (drop.blockPosition().atY(pos.getY()).distSqr(pos) <= 4) {
                    separate = false;
                    break;
                }
            }
            if (separate) return drop;
        }
        throw new IllegalStateException("rain did not cover three separate test columns");
    }

    private static BrewData brew(String dispersal) {
        BrewData brew = BrewData.EMPTY;
        for (String item : List.of(dispersal, "witchery:ingredient_mandrakeroot", "minecraft:nether_wart",
                "witchery:ingredient_tearofthegoddess", "minecraft:red_wool", "minecraft:flint", "minecraft:sugar", "witchery:ingredient_dogtongue")) {
            brew = Brewing.add(brew, Brewing.actionFor(item));
        }
        return brew;
    }

    private static Pig pig(ServerLevel level, List<Entity> fixtures, BlockPos at) {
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

    private static void placeStone(ServerLevel level, List<BlockPos> blocks, BlockPos at) {
        level.setBlockAndUpdate(at, Blocks.STONE.defaultBlockState());
        blocks.add(at);
    }

    private static void fall(BrewDroplet drop) {
        for (int i = 0; i < 80 && drop.isAlive(); i++) drop.tick();
        check(!drop.isAlive(), "falling drop is consumed by its first collision");
    }

    private static void checkOtherModes(ServerLevel level, List<Entity> fixtures, List<BlockPos> blocks, BlockPos cauldron) {
        BlockPos ring = cauldron.east();
        placeStone(level, blocks, ring);
        Pig inGas = pig(level, fixtures, ring.above());
        check(BrewRitual.update(level, cauldron, brew(GAS), 0, 1, null, null) == BrewRitual.Status.ONGOING
                && inGas.hasEffect(MobEffects.SPEED), "gas still applies on its outward pulse");

        Vec3 at = Vec3.atCenterOf(cauldron.above());
        ItemEntity item = new ItemEntity(level, at.x, at.y, at.z, new ItemStack(Items.STICK));
        check(level.addFreshEntity(item), "add item fixture");
        fixtures.add(item);
        check(BrewRitual.update(level, cauldron, brew(TRIGGERED), 0, 1, null, null) == BrewRitual.Status.COMPLETE
                && item.getItem().has(com.witcheryport.registry.WitcheryComponents.ITEM_CURSE.get()),
                "triggered ritual still curses the item above the cauldron");
    }

    private static void check(boolean condition, String description) {
        if (!condition) throw new IllegalStateException(description);
    }
}
