package com.witcheryport.item;

import java.util.ArrayList;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

public final class SpawnEggSelfTest {
    // All LivingRef entries with setEgg in 1.7.10, using the port's lowercase IDs.
    private static final Set<String> MOBS = Set.of(
            "demon", "mandrake", "treefyd", "hornedhuntsman", "ent", "owl", "toad", "babayaga",
            "covenwitch", "nightmare", "spectre", "poltergeist", "banshee", "spirit", "death", "witchhunter",
            "lordoftorment", "imp", "mindrake", "goblin", "goblinmog", "goblingulg", "leonard", "lostsoul",
            "wolfman", "hellhound", "werevillager", "villageguard", "vampire", "lilith", "wingedmonkey", "reflection");
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;

    private SpawnEggSelfTest() {}

    public static int run(CommandSourceStack source) {
        try {
            var level = source.getLevel();
            var center = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 32);
            verifyRegistry();
            exercise(level, center);
            String message = "UI eggs selftest passed (32 eggs, 64 spawns, Survival and Creative counts, use in empty air)";
            Witchery.LOGGER.info(message);
            source.sendSuccess(() -> Component.literal(message), false);
            return 1;
        } catch (RuntimeException error) {
            Witchery.LOGGER.error("UI eggs selftest failed", error);
            source.sendFailure(Component.literal("UI eggs selftest failed: " + error.getMessage()));
            return 0;
        }
    }

    private static void verifyRegistry() {
        var registered = BuiltInRegistries.ITEM.keySet().stream()
                .filter(id -> id.getNamespace().equals(Witchery.MODID))
                .filter(id -> BuiltInRegistries.ITEM.getValue(id) instanceof SpawnEggItem || id.getPath().endsWith("_spawn_egg"))
                .map(Identifier::getPath).collect(Collectors.toSet());
        var expected = MOBS.stream().map(mob -> mob + "_spawn_egg").collect(Collectors.toSet());
        require(registered.equals(expected), "wrong set of registered spawn eggs: " + registered);
        for (String mob : MOBS) {
            var stack = egg(mob);
            var expectedType = BuiltInRegistries.ENTITY_TYPE.getOptional(id(mob)).orElseThrow();
            require(stack.getItem() instanceof SpawnEggItem && SpawnEggItem.getType(stack) == expectedType,
                    mob + " points to the wrong entity type");
        }
    }

    private static void exercise(ServerLevel level, BlockPos center) {
        require(level.getDifficulty() != Difficulty.PEACEFUL, "use Easy, Normal or Hard difficulty");
        var min = center.offset(-8, -1, -8);
        var max = center.offset(8, 8, 8);
        var area = AABB.encapsulatingFullBlocks(min, max);
        require(level.hasChunksAt(min, max) && level.isPositionEntityTicking(center), "load the test site at " + center.toShortString());
        require(BlockPos.betweenClosedStream(min, max).allMatch(level::isEmptyBlock)
                && level.getEntities((Entity)null, area, entity -> true).isEmpty(), "use an empty site in the sky at " + center.toShortString());

        var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "WitcheryEggTest"));
        player.snapTo(center.getX() + 0.5, center.getY() + 1, center.getZ() - 1.5, 0, -90);
        var floor = new ArrayList<BlockPos>();
        try {
            for (BlockPos pos : BlockPos.betweenClosed(center.offset(-2, 0, -2), center.offset(2, 0, 2))) {
                floor.add(pos.immutable());
                level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
            }
            var hit = new BlockHitResult(Vec3.atCenterOf(center).add(0, 0.5, 0), Direction.UP, center, false);
            for (GameType mode : new GameType[]{GameType.SURVIVAL, GameType.CREATIVE}) {
                player.setGameMode(mode);
                int remaining = mode == GameType.SURVIVAL ? 1 : 2;
                for (String mob : MOBS.stream().sorted().toList()) {
                    try {
                        var stack = egg(mob);
                        player.setItemInHand(HAND, stack);
                        var result = player.gameMode.useItemOn(player, level, stack, HAND, hit);
                        var spawned = level.getEntities((Entity)null, area, entity -> true);
                        require(result.consumesAction() && spawned.size() == 1
                                        && BuiltInRegistries.ENTITY_TYPE.getKey(spawned.getFirst().getType()).equals(id(mob)),
                                mob + " in " + mode + " must spawn exactly one matching entity, saw " + spawned);
                        require(player.getItemInHand(HAND).getCount() == remaining, mob + " has the wrong egg count in " + mode);
                    } finally {
                        // Discard instead of killing, before any boss can tick, attack or drop loot.
                        level.getEntities((Entity)null, area, entity -> true).forEach(Entity::discard);
                    }
                }
                var owl = egg("owl");
                player.setItemInHand(HAND, owl);
                require(!owl.use(level, player, HAND).consumesAction() && owl.getCount() == 2
                                && level.getEntities((Entity)null, area, entity -> true).isEmpty(),
                        "using an egg towards empty sky must not spawn or consume it in " + mode);
            }
        } finally {
            floor.forEach(pos -> level.removeBlock(pos, false));
        }
    }

    private static ItemStack egg(String mob) {
        return new ItemStack(BuiltInRegistries.ITEM.getValue(id(mob + "_spawn_egg")), 2);
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Witchery.MODID, path);
    }

    private static void require(boolean passed, String message) {
        if (!passed) throw new IllegalStateException(message);
    }
}
