package com.witcheryport.infusion;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

/** Exercises both smelting gestures through the Witch's Hand. */
public final class OverworldSmeltingSelfTest {
    private final ServerLevel level;
    private final BlockPos base;
    private final BlockPos aimed;
    private final AABB area;
    private final FakePlayer caster;
    private final ItemStack hand = new ItemStack(WitcheryItems.ALL.get("witchhand").get());
    private final List<String> failures = new ArrayList<>();
    private final List<BlockPos> fixtures = new ArrayList<>();

    private OverworldSmeltingSelfTest(ServerLevel level, BlockPos base, AABB area) {
        this.level = level;
        this.base = base;
        this.area = area;
        aimed = base.south(3).above();
        caster = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "WitcherySmelting"));
        caster.connection.markClientLoaded();
        caster.setGameMode(GameType.SURVIVAL);
        caster.snapTo(base.getX() + 0.5, base.getY(), base.getZ() + 0.5, 0, 0);
        caster.setShiftKeyDown(true);
        caster.setItemInHand(InteractionHand.MAIN_HAND, hand);
    }

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos base = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 24);
        BlockPos min = base.offset(-7, -4, -7);
        BlockPos max = base.offset(7, 5, 7);
        AABB area = AABB.encapsulatingFullBlocks(min, max);
        if (!level.hasChunksAt(min, max) || !level.getEntities((Entity) null, area).isEmpty()
                || BlockPos.betweenClosedStream(min, max).anyMatch(pos -> !level.isEmptyBlock(pos))) {
            source.sendFailure(Component.literal("Overworld smelting self-test needs loaded, empty test space"));
            return 0;
        }

        OverworldSmeltingSelfTest test = new OverworldSmeltingSelfTest(level, base, area);
        try {
            test.aimedSmelting();
            test.clearFixtures();
            test.pulseSmelting();
        } catch (RuntimeException exception) {
            Witchery.LOGGER.error("Overworld smelting self-test crashed", exception);
            test.failures.add(exception.toString());
        } finally {
            test.clearFixtures();
            test.caster.discard();
        }
        if (!test.failures.isEmpty()) {
            String message = "Overworld smelting self-test FAILED: " + String.join("; ", test.failures);
            Witchery.LOGGER.error(message);
            source.sendFailure(Component.literal(message));
            return 0;
        }
        Witchery.LOGGER.info("Overworld smelting self-test: all checks passed");
        source.sendSuccess(() -> Component.literal("Overworld smelting self-test: all checks passed"), false);
        return 1;
    }

    private void aimedSmelting() {
        put(aimed, Blocks.IRON_ORE);
        charge(2);
        release(5);
        check(is(aimed, Blocks.STONE) && count(Items.IRON_INGOT) == 2 && charges() == 0,
                "quick sneaking release replaces iron ore with stone and drops two ingots for two charges");
        put(aimed, Blocks.DEEPSLATE_GOLD_ORE);
        charge(2);
        release(4);
        check(is(aimed, Blocks.STONE) && count(Items.GOLD_INGOT) == 2 && charges() == 0,
                "deepslate gold ore has an ingot recipe and gives two gold ingots");
        put(aimed, Blocks.COPPER_ORE);
        charge(1);
        release(5);
        check(is(aimed, Blocks.COPPER_ORE) && count(Items.COPPER_INGOT) == 0 && charges() == 1
                && Infusions.id(caster) == Infusions.OVERWORLD, "insufficient release charge preserves the ore and the remaining infusion");
        put(aimed, Blocks.SAND);
        charge(2);
        release(5);
        check(is(aimed, Blocks.SAND) && count(Items.GLASS) == 0 && charges() == 0,
                "aiming at a non-ore spends two charges without smelting it");
        put(aimed, Blocks.DIAMOND_ORE);
        charge(2);
        release(5);
        check(is(aimed, Blocks.DIAMOND_ORE) && count(Items.DIAMOND) == 0 && charges() == 0,
                "aiming at an ore without an ingot recipe spends two charges and leaves the ore");
    }

    private void pulseSmelting() {
        BlockPos first = base.offset(-6, 3, 6);
        BlockPos next = base.offset(6, -3, -6);
        BlockPos outHorizontal = base.east(7);
        BlockPos outVertical = base.above(4);
        put(first, Blocks.IRON_ORE);
        put(next, Blocks.COPPER_ORE);
        put(outHorizontal, Blocks.IRON_ORE);
        put(outVertical, Blocks.GOLD_ORE);
        charge(3);
        tick(39);
        check(is(first, Blocks.IRON_ORE) && charges() == 3, "the first pulse waits until tick 40");
        tick(40);
        check(is(first, Blocks.STONE) && count(Items.IRON_INGOT) == 1 && charges() == 0
                && is(next, Blocks.COPPER_ORE), "a one-charge pulse with a two-charge budget for ore smelts only the first eligible block");
        check(is(outHorizontal, Blocks.IRON_ORE) && is(outVertical, Blocks.GOLD_ORE), "ore outside the pulse bounds stays in place");
        charge(3);
        tick(41);
        check(is(next, Blocks.COPPER_ORE) && charges() == 3, "intervening ticks do not pulse");
        tick(44);
        check(is(next, Blocks.STONE) && count(Items.COPPER_INGOT) == 1 && charges() == 0,
                "a pulse at tick 44 smelts copper on the opposite boundary");

        ItemEntity iron = spawnMetal(Items.IRON_INGOT, base.south(2));
        ItemEntity gold = spawnMetal(Items.GOLD_INGOT, base.north(2));
        charge(1);
        tick(48);
        check(charges() == 0 && iron.getDeltaMovement().lengthSqr() > 0 && gold.getDeltaMovement().lengthSqr() > 0,
                "one pulse attracts multiple metal drops for one shared charge");
        put(next, Blocks.COPPER_ORE);
        charge(2);
        tick(52);
        check(charges() == 1 && is(next, Blocks.COPPER_ORE), "a pulse can spend its own charge without being able to smelt an ore");
        caster.setShiftKeyDown(false);
        charge(3);
        tick(60);
        check(charges() == 3 && is(next, Blocks.COPPER_ORE), "standing use never starts smelting");
    }

    private void charge(int charges) {
        Infusions.infuse(caster, Infusions.OVERWORLD, charges);
    }

    private int charges() {
        return Infusions.charges(caster);
    }

    private void release(int elapsed) {
        hand.getItem().use(level, caster, InteractionHand.MAIN_HAND);
        hand.getItem().releaseUsing(hand, level, caster, hand.getUseDuration(caster) - elapsed);
        caster.stopUsingItem();
    }

    private void tick(int elapsed) {
        hand.getItem().onUseTick(level, caster, hand, hand.getUseDuration(caster) - elapsed);
    }

    private void put(BlockPos pos, Block block) {
        if (!fixtures.contains(pos)) fixtures.add(pos);
        level.setBlockAndUpdate(pos, block.defaultBlockState());
    }

    private boolean is(BlockPos pos, Block block) {
        return level.getBlockState(pos).is(block);
    }

    private ItemEntity spawnMetal(Item metal, BlockPos pos) {
        ItemEntity drop = new ItemEntity(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, new ItemStack(metal), 0, 0, 0);
        level.addFreshEntity(drop);
        return drop;
    }

    private int count(Item item) {
        return level.getEntitiesOfClass(ItemEntity.class, area, drop -> drop.getItem().is(item))
                .stream().mapToInt(drop -> drop.getItem().getCount()).sum();
    }

    private void clearFixtures() {
        fixtures.forEach(pos -> level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS));
        fixtures.clear();
        level.getEntitiesOfClass(ItemEntity.class, area).forEach(Entity::discard);
    }

    private void check(boolean passed, String message) {
        if (!passed) failures.add(message);
    }
}
