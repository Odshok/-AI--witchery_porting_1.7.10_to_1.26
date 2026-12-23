package com.witcheryport.werewolf;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.level.BlockDropsEvent;

public final class WolfDiggingSelfTest {
    private WolfDiggingSelfTest() {}

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        BlockPos at = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 28);
        AABB area = new AABB(at).inflate(1.0);
        if (!level.hasChunksAt(at.offset(-1, 0, -1), at.offset(1, 0, 1)) || !level.isEmptyBlock(at)
                || !level.getEntitiesOfClass(ItemEntity.class, area).isEmpty()) {
            source.sendFailure(Component.literal("Wolf digging self-test needs empty, loaded sky at " + at.toShortString()));
            return 0;
        }

        TestWolf player = new TestWolf(level);
        player.connection.markClientLoaded();
        player.snapTo(Vec3.atBottomCenterOf(at.south()));
        try {
            checkEligibility(level, at, player);
            checkMining(level, at, area, player);
            checkCooldown(level, at);
            Witchery.LOGGER.info("Wolf digging self-test passed in {}", level.dimension().identifier());
            source.sendSuccess(() -> Component.literal("Wolf digging self-test passed"), false);
            return 1;
        } catch (IllegalStateException failure) {
            source.sendFailure(Component.literal("Wolf digging self-test failed: " + failure.getMessage()));
            return 0;
        } finally {
            level.removeBlock(at, false);
            level.getEntitiesOfClass(ItemEntity.class, area).forEach(Entity::discard);
        }
    }

    private static void checkEligibility(ServerLevel level, BlockPos at, TestWolf player) {
        long now = 100_000L;
        WerewolfPlayer.setLevel(player, 5);
        BlockDropsEvent human = event(level, at, player, Items.DIRT);
        WerewolfEvents.findBones(human, now);
        check(count(human.getDrops(), Items.BONE) == 0, "human form does not find bones");
        WerewolfPlayer.setForm(player, WerewolfPlayer.FORM_WOLFMAN);
        BlockDropsEvent wolfman = event(level, at, player, Items.DIRT);
        WerewolfEvents.findBones(wolfman, now);
        check(count(wolfman.getDrops(), Items.BONE) == 0, "wolfman form does not find bones");
        WerewolfPlayer.setForm(player, WerewolfPlayer.FORM_WOLF);
        WerewolfPlayer.setLevel(player, 2);
        BlockDropsEvent lowLevel = event(level, at, player, Items.DIRT);
        WerewolfEvents.findBones(lowLevel, now);
        check(count(lowLevel.getDrops(), Items.BONE) == 0, "level two does not find bones");
        WerewolfPlayer.setLevel(player, 3);

        for (BlockDropsEvent invalid : List.of(event(level, at, null, Items.DIRT), event(level, at, player),
                event(level, at, player, Items.GRASS_BLOCK), event(level, at, player, Items.DIRT, Items.DIRT))) {
            WerewolfEvents.findBones(invalid, now);
            check(count(invalid.getDrops(), Items.BONE) == 0, "only player harvests with one plain dirt drop qualify");
        }
        BlockDropsEvent cancelled = event(level, at, player, Items.DIRT);
        cancelled.setCanceled(true);
        NeoForge.EVENT_BUS.post(cancelled);
        check(count(cancelled.getDrops(), Items.BONE) == 0, "cancelled drops cannot produce a find");
    }

    private static void checkMining(ServerLevel level, BlockPos at, AABB area, TestWolf player) {
        ItemStack shovel = new ItemStack(Items.IRON_SHOVEL);
        shovel.enchant(level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH), 1);
        player.setItemInHand(InteractionHand.MAIN_HAND, shovel);
        mine(level, at, player, Blocks.GRASS_BLOCK.defaultBlockState());
        var drops = level.getEntitiesOfClass(ItemEntity.class, area);
        check(count(drops, Items.GRASS_BLOCK) == 1 && count(drops, Items.BONE) == 0,
                "silk touch drops the intact grass block without bones");
        drops.forEach(Entity::discard);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

        player.chance = 1;
        mine(level, at, player, Blocks.DIRT.defaultBlockState());
        drops = level.getEntitiesOfClass(ItemEntity.class, area);
        check(count(drops, Items.DIRT) == 1 && count(drops, Items.BONE) == 0, "a missed roll leaves the dirt drop");
        drops.forEach(Entity::discard);

        player.chance = 0;
        mine(level, at, player, Blocks.GRASS_BLOCK.defaultBlockState());
        drops = level.getEntitiesOfClass(ItemEntity.class, area);
        check(count(drops, Items.DIRT) == 1 && count(drops, Items.BONE) == 1,
                "ordinary grass mining adds a bone to the dirt drop after a missed roll");
        drops.forEach(Entity::discard);

        mine(level, at, player, Blocks.DIRT.defaultBlockState());
        drops = level.getEntitiesOfClass(ItemEntity.class, area);
        check(count(drops, Items.DIRT) == 1 && count(drops, Items.BONE) == 0,
                "a second successful roll cannot produce bones during the cooldown");
    }

    private static void checkCooldown(ServerLevel level, BlockPos at) {
        TestWolf player = new TestWolf(level);
        WerewolfPlayer.setLevel(player, 3);
        WerewolfPlayer.setForm(player, WerewolfPlayer.FORM_WOLF);
        player.amount = 0;
        long now = 100_000L;
        BlockDropsEvent first = event(level, at, player, Items.DIRT);
        WerewolfEvents.findBones(first, now);
        check(count(first.getDrops(), Items.BONE) == 2, "the rare successful roll drops two bones");

        var saved = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
        player.saveWithoutId(saved);
        TestWolf restored = new TestWolf(level);
        restored.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), saved.buildResult()));
        BlockDropsEvent boundary = event(level, at, restored, Items.DIRT);
        WerewolfEvents.findBones(boundary, now + 60_000L);
        check(count(boundary.getDrops(), Items.BONE) == 0, "reloading preserves the cooldown through the exact minute");

        BlockDropsEvent next = event(level, at, restored, Items.DIRT);
        WerewolfEvents.findBones(next, now + 60_001L);
        check(count(next.getDrops(), Items.DIRT) == 1 && count(next.getDrops(), Items.BONE) == 1,
                "the first eligible break after the cooldown can find bones again");
    }

    private static void mine(ServerLevel level, BlockPos at, TestWolf player, BlockState block) {
        check(level.setBlockAndUpdate(at, block) && player.gameMode.destroyBlock(at), "the player can mine the test block");
    }

    private static BlockDropsEvent event(ServerLevel level, BlockPos at, Entity breaker, Item... items) {
        List<ItemEntity> drops = new ArrayList<>();
        for (Item item : items) {
            drops.add(new ItemEntity(level, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, new ItemStack(item)));
        }
        return new BlockDropsEvent(level, at, Blocks.DIRT.defaultBlockState(), null, drops, breaker, ItemStack.EMPTY);
    }

    private static int count(List<ItemEntity> drops, Item item) {
        return drops.stream().map(ItemEntity::getItem).filter(stack -> stack.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    private static void check(boolean passed, String behavior) {
        if (!passed) {
            throw new IllegalStateException(behavior);
        }
    }

    private static final class TestWolf extends FakePlayer {
        private int chance;
        private int amount = 1;
        private final RandomSource diggingRandom = new LegacyRandomSource(0) {
            @Override
            public int nextInt(int bound) {
                return switch (bound) {
                    case 20 -> chance;
                    case 5 -> amount;
                    default -> super.nextInt(bound);
                };
            }
        };

        private TestWolf(ServerLevel level) {
            super(level, new GameProfile(UUID.randomUUID(), "WolfDiggingTest"));
        }

        @Override
        public RandomSource getRandom() {
            return diggingRandom != null ? diggingRandom : super.getRandom();
        }
    }
}
