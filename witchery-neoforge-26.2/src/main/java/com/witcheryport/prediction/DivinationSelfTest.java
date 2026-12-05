package com.witcheryport.prediction;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.witcheryport.block.DreamCatcherBlock;
import com.witcheryport.block.entity.CrystalBallBlockEntity;
import com.witcheryport.block.entity.DreamCatcherBlockEntity;
import com.witcheryport.item.BiomeBookItem;
import com.witcheryport.item.DreamWeaveItem;
import com.witcheryport.item.Taglocks;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryComponents.BoundEntity;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * {@code /witchery divination selftest}: block 5 (crystal ball, predictions, dream catchers, diviners, player compass,
 * book of biomes). Works in the sky above x 420, z 420 (that chunk must be force loaded) and clears up after itself.
 */
public final class DivinationSelfTest {
    private static final BlockPos BASE = new BlockPos(420, 250, 420);

    private DivinationSelfTest() {
    }

    public static int run(CommandSourceStack source) {
        ServerLevel level = source.getLevel();
        List<String> failures = new ArrayList<>();
        // dropped items are only visible in a chunk that is loaded for entities: run `forceload add 420 420` first
        if (!level.isPositionEntityTicking(BASE)) {
            source.sendSuccess(() -> Component.literal("Divination self-test needs the chunk at 420 420 loaded (forceload add 420 420)"), true);
            return 1;
        }
        try {
            recipes(level, failures);
            blocks(level, failures);
            crystalBall(level, failures);
            predictions(level, failures);
            kinds(level, failures);
            diviners(level, failures);
            compass(level, failures);
            biomeBook(level, failures);
            dreamCatchers(level, failures);
        } catch (RuntimeException e) {
            failures.add("exception " + e);
            com.witcheryport.Witchery.LOGGER.error("Divination self-test", e);
        } finally {
            for (BlockPos p : BlockPos.betweenClosed(BASE.offset(-4, -1, -4), BASE.offset(4, 3, 4))) {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            level.getEntitiesOfClass(ItemEntity.class, new AABB(BASE).inflate(6)).forEach(ItemEntity::discard);
        }
        String summary = failures.isEmpty() ? "Divination self-test: all checks passed" : "Divination self-test FAILED: " + String.join("; ", failures);
        source.sendSuccess(() -> Component.literal(summary), true);
        com.witcheryport.Witchery.LOGGER.info(summary);
        return failures.size();
    }

    /** Step 1: the weaver and book recipes, the biome note copy and the compass binding. */
    private static void recipes(ServerLevel level, List<String> failures) {
        var recipes = level.getServer().getRecipeManager();
        for (String name : List.of("craft_ingredient_weavemovefast_1", "craft_ingredient_weavedigfast_1", "craft_ingredient_weavesaturation_1",
                "craft_ingredient_weavenightmares_1", "craft_ingredient_weaveintensity_1", "craft_ingredient_bookbiomes_1", "craft_bookbiomes2_1",
                "biome_copy", "bind_playercompass")) {
            check(failures, "recipe " + name, recipes.byKey(ResourceKey.create(Registries.RECIPE, Identifier.fromNamespaceAndPath("witchery", name))).isPresent());
        }

        ItemStack frame = new ItemStack(Items.ITEM_FRAME);
        ItemStack fanciful = stack("ingredient_fancifulthread");
        ItemStack twine = stack("ingredient_tormentedtwine");
        ItemStack feather = new ItemStack(Items.FEATHER);
        ItemStack vapour = stack("ingredient_diamondvapour");
        ItemStack swift = PotionContents.createItemStack(Items.SPLASH_POTION, Potions.LONG_SWIFTNESS);
        ItemStack slow = PotionContents.createItemStack(Items.SPLASH_POTION, Potions.LONG_SLOWNESS);
        ItemStack drinkSwift = PotionContents.createItemStack(Items.POTION, Potions.LONG_SWIFTNESS);
        check(failures, "fleet foot weaver crafts", craft(level, swift, vapour, slow, fanciful, frame, fanciful, feather, twine, feather)
                .is(item("ingredient_weavemovefast")));
        check(failures, "fleet foot weaver needs splash potions", craft(level, drinkSwift, vapour, slow, fanciful, frame, fanciful, feather, twine, feather).isEmpty());

        ItemStack book = stack("bookbiomes2");
        ItemStack paper = new ItemStack(Items.PAPER);
        ItemStack note = craft(level, book, paper, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY);
        check(failures, "new book copies the beach", note.is(item("biomenote")) && Biomes.BEACH.equals(note.get(WitcheryComponents.BIOME.get())));
        BiomeBookItem.select(book, Biomes.DARK_FOREST);
        CraftingInput input = CraftingInput.of(3, 3, List.of(paper, book, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY));
        var copy = recipes.getRecipeFor(RecipeType.CRAFTING, input, level);
        check(failures, "book page copies to a note", copy.isPresent()
                && Biomes.DARK_FOREST.equals(copy.get().value().assemble(input).get(WitcheryComponents.BIOME.get())));
        check(failures, "book stays in the grid", copy.isPresent() && copy.get().value().getRemainingItems(input).get(1).is(item("bookbiomes2")));
        check(failures, "note is named after its biome (" + note.getHoverName().getString() + ")", note.getHoverName().getString().equals("Biome Beach"));

        ItemStack kit = stack("taglockkit");
        Taglocks.set(kit, 1, new BoundEntity(UUID.randomUUID(), "Steve"));
        ItemStack compass = craft(level, stack("playercompass"), kit, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY,
                ItemStack.EMPTY, ItemStack.EMPTY);
        check(failures, "compass binds to the taglock", compass.is(item("playercompass")) && "Steve".equals(Taglocks.name(compass, 1)));
    }

    /** Step 1: the crystal ball rests after use and needs a floor; a dream catcher drops its weave when its wall goes. */
    private static void blocks(ServerLevel level, List<String> failures) {
        level.setBlock(BASE, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        BlockPos ball = BASE.above();
        level.setBlock(ball, WitcheryBlocks.ALL.get("crystalball").get().defaultBlockState(), Block.UPDATE_ALL);
        if (level.getBlockEntity(ball) instanceof CrystalBallBlockEntity entity) {
            check(failures, "fresh crystal ball can be used", entity.canBeUsed());
            entity.onUsed();
            check(failures, "crystal ball rests after use", !entity.canBeUsed());
        } else {
            failures.add("crystal ball block entity");
        }
        level.setBlock(BASE, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        check(failures, "crystal ball falls without a floor", level.getBlockState(ball).isAir());

        BlockPos wall = BASE.east(2);
        BlockPos catcher = wall.north();
        level.setBlock(wall, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(catcher, WitcheryBlocks.ALL.get("dreamcatcher").get().defaultBlockState().setValue(DreamCatcherBlock.FACING, Direction.NORTH), Block.UPDATE_ALL);
        if (level.getBlockEntity(catcher) instanceof DreamCatcherBlockEntity entity) {
            entity.setWeave(DreamWeaveItem.Weave.SATURATION);
        } else {
            failures.add("dream catcher block entity");
        }
        level.setBlock(wall, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        check(failures, "dream catcher falls without its wall", level.getBlockState(catcher).isAir());
        check(failures, "dream catcher drops its weave", !level.getEntitiesOfClass(ItemEntity.class, new AABB(catcher).inflate(2),
                e -> e.getItem().is(item("ingredient_weavesaturation"))).isEmpty());
    }

    private static final com.mojang.authlib.GameProfile GAZER = new com.mojang.authlib.GameProfile(
            UUID.fromString("5f0b1c2e-7a43-4c1d-9e1a-77c0a3e5f006"), "[WitcheryGazerTest]");
    private static final com.mojang.authlib.GameProfile NEAR = new com.mojang.authlib.GameProfile(
            UUID.fromString("5f0b1c2e-7a43-4c1d-9e1a-77c0a3e5f007"), "[WitcheryNearTest]");
    private static final com.mojang.authlib.GameProfile FAR = new com.mojang.authlib.GameProfile(
            UUID.fromString("5f0b1c2e-7a43-4c1d-9e1a-77c0a3e5f008"), "[WitcheryFarTest]");

    /** Step 4: gazing into the crystal ball — rest, altar power, skill, whose future it tells; the ritual that makes the ball. */
    private static void crystalBall(ServerLevel level, List<String> failures) {
        BlockPos ballPos = BASE.offset(-2, 1, 0);
        BlockPos altarPos = BASE.offset(2, 1, 0);
        level.setBlock(ballPos.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(altarPos, WitcheryBlocks.ALL.get("altar").get().defaultBlockState(), Block.UPDATE_ALL);
        placeBall(level, ballPos);
        net.minecraft.server.level.ServerPlayer gazer = fake(level, GAZER, ballPos.getX() + 0.5, ballPos.getY(), ballPos.getZ() + 1.5);
        net.minecraft.server.level.ServerPlayer near = fake(level, NEAR, ballPos.getX() + 3.5, ballPos.getY(), ballPos.getZ() + 0.5);
        net.minecraft.server.level.ServerPlayer far = fake(level, FAR, ballPos.getX() + 8.5, ballPos.getY(), ballPos.getZ() + 0.5);
        if (!(level.getBlockEntity(altarPos) instanceof com.witcheryport.block.entity.AltarBlockEntity altar)) {
            failures.add("altar block entity");
            return;
        }

        check(failures, "ball without an altar has no power", com.witcheryport.block.CrystalBallBlock.gaze(level, ballPos, gazer)
                == com.witcheryport.block.CrystalBallBlock.Gaze.NO_POWER && ball(level, ballPos).canBeUsed());
        altar.chargeForTest(400.0F);
        check(failures, "400 power is not enough", com.witcheryport.block.CrystalBallBlock.gaze(level, ballPos, gazer)
                == com.witcheryport.block.CrystalBallBlock.Gaze.NO_POWER && altar.getPower() == 400.0F && ball(level, ballPos).canBeUsed());
        altar.chargeForTest(1200.0F);
        check(failures, "an unskilled gaze still costs 500 and rests the ball", com.witcheryport.block.CrystalBallBlock.gaze(level, ballPos, gazer)
                == com.witcheryport.block.CrystalBallBlock.Gaze.GAZED && altar.getPower() == 700.0F && !ball(level, ballPos).canBeUsed()
                && Predictions.held(gazer).isEmpty());
        check(failures, "a resting ball refuses and costs nothing", com.witcheryport.block.CrystalBallBlock.gaze(level, ballPos, gazer)
                == com.witcheryport.block.CrystalBallBlock.Gaze.RECHARGING && altar.getPower() == 700.0F);

        placeBall(level, ballPos);
        Predictions.setFortuneTeller(gazer, true);
        check(failures, "alone, the fortune teller reads her own future", com.witcheryport.block.CrystalBallBlock.gaze(level, ballPos, gazer)
                == com.witcheryport.block.CrystalBallBlock.Gaze.GAZED && Predictions.held(gazer).size() == 1 && altar.getPower() == 200.0F);

        placeBall(level, ballPos);
        altar.chargeForTest(1200.0F);
        level.addNewPlayer(near);
        level.addNewPlayer(far);
        try {
            List<Predictions.Held> own = Predictions.held(gazer);
            com.witcheryport.block.CrystalBallBlock.gaze(level, ballPos, gazer);
            check(failures, "the nearest other player within 5 blocks gets the prediction", Predictions.held(near).size() == 1
                    && Predictions.held(far).isEmpty() && Predictions.held(gazer).equals(own));
        } finally {
            level.removePlayerImmediately(near, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            level.removePlayerImmediately(far, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        }

        // ritual 57 conjures the ball; with nobody to teach (the fake player is not on the player list) it only conjures
        List<com.witcheryport.ritual.RitualStep> steps = new ArrayList<>();
        new com.witcheryport.ritual.rite.SummonItemRite(() -> item("crystalball"), 1, com.witcheryport.ritual.rite.SummonItemRite.Binding.NONE).addSteps(steps);
        BlockPos circle = BASE.offset(0, 1, -3);
        com.witcheryport.ritual.ActiveRitual ritual = new com.witcheryport.ritual.ActiveRitual(null, new ArrayList<>(), null, 0);
        check(failures, "ritual 57 conjures a crystal ball", steps.get(0).run(level, circle, 20, ritual) == com.witcheryport.ritual.RitualStep.Result.COMPLETED
                && !level.getEntitiesOfClass(ItemEntity.class, new AABB(circle).inflate(2), e -> e.getItem().is(item("crystalball"))).isEmpty());
    }

    private static void placeBall(ServerLevel level, BlockPos pos) {
        level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(pos, WitcheryBlocks.ALL.get("crystalball").get().defaultBlockState(), Block.UPDATE_ALL);
    }

    private static CrystalBallBlockEntity ball(ServerLevel level, BlockPos pos) {
        return (CrystalBallBlockEntity) level.getBlockEntity(pos);
    }

    private static net.minecraft.server.level.ServerPlayer fake(ServerLevel level, com.mojang.authlib.GameProfile profile, double x, double y, double z) {
        net.neoforged.neoforge.common.util.FakePlayer player = new net.neoforged.neoforge.common.util.FakePlayer(level, profile);
        player.setPos(x, y, z);
        return player;
    }

    private static final com.mojang.authlib.GameProfile SEER = new com.mojang.authlib.GameProfile(
            UUID.fromString("5f0b1c2e-7a43-4c1d-9e1a-77c0a3e5f005"), "[WitcheryDivinationTest]");
    private static final int TEST_ID = 900;

    /** A kind that records how its hooks were called and answers what the test sets. */
    private static final class Probe extends Prediction {
        boolean hurt;
        boolean drops;
        boolean tick;
        boolean self;
        boolean sawPastDue;
        boolean sawVeryOld;
        int hookCalls;

        Probe(double selfFulfilChance) {
            super(TEST_ID, 0, selfFulfilChance, "witchery.prediction.fall");
        }

        private boolean answer(boolean pastDue, boolean veryOld, boolean result) {
            hookCalls++;
            sawPastDue = pastDue;
            sawVeryOld = veryOld;
            return result;
        }

        @Override
        public boolean onHurt(net.minecraft.server.level.ServerPlayer player, net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent event,
                boolean pastDue, boolean veryOld) {
            return answer(pastDue, veryOld, hurt);
        }

        @Override
        public boolean onBlockDrops(net.minecraft.server.level.ServerPlayer player, net.neoforged.neoforge.event.level.BlockDropsEvent event,
                boolean pastDue, boolean veryOld) {
            return answer(pastDue, veryOld, drops);
        }

        @Override
        public boolean onTick(net.minecraft.server.level.ServerPlayer player, boolean pastDue, boolean veryOld) {
            return answer(pastDue, veryOld, tick);
        }

        @Override
        public boolean selfFulfil(net.minecraft.server.level.ServerPlayer player) {
            return self;
        }
    }

    /** Step 2: the prediction engine — skill, one held prediction, weights, hooks, due times, storage. */
    private static void predictions(ServerLevel level, List<String> failures) {
        net.neoforged.neoforge.common.util.FakePlayer player = new net.neoforged.neoforge.common.util.FakePlayer(level, SEER);
        // a fake player is made invulnerable, and a server player is until its client reports the world loaded
        player.setInvulnerable(false);
        player.connection.markClientLoaded();
        player.setPos(BASE.getX() + 0.5, BASE.getY() + 1, BASE.getZ() + 0.5);
        long now = Predictions.now(level.getServer());

        check(failures, "17 legacy predictions registered", Predictions.all().size() == 17
                && Predictions.all().stream().mapToInt(p -> p.weight).sum() == 122);
        check(failures, "unskilled gaze tells nothing", Predictions.make(player, player, false) == null && Predictions.held(player).isEmpty());
        player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        check(failures, "a creative player needs no fortune teller", Predictions.make(player, player, false) != null);
        Predictions.clear(player);
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);

        Predictions.setFortuneTeller(player, true);
        Prediction first = Predictions.make(player, player, false);
        List<Predictions.Held> held = Predictions.held(player);
        check(failures, "fortune teller gives one prediction", first != null && held.size() == 1 && held.get(0).id() == first.id && held.get(0).madeAt() == now);
        Prediction again = Predictions.make(player, player, false);
        check(failures, "gazing again repeats the held prediction", again == first && Predictions.held(player).size() == 1);
        Predictions.setVisitedNether(player);
        Predictions.State state = Predictions.state(player);
        check(failures, "the nether visit keeps skill and prediction", state.visitedNether() && state.fortuneTeller() && state.held().size() == 1);

        // storage survives a codec round trip
        var encoded = Predictions.State.CODEC.codec().encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, state).getOrThrow();
        Predictions.State decoded = Predictions.State.CODEC.codec().parse(net.minecraft.nbt.NbtOps.INSTANCE, encoded).getOrThrow();
        check(failures, "prediction state codec round trip", decoded.equals(state));

        // weights: 20000 picks among the 17 kinds; zombie 13 of 122, the crone's favour 2 of 122
        net.minecraft.util.RandomSource random = net.minecraft.util.RandomSource.create(42L);
        List<Prediction> all = new ArrayList<>(Predictions.all());
        int zombie = 0;
        int crone = 0;
        for (int i = 0; i < 20000; i++) {
            Prediction picked = Predictions.pick(random, all);
            zombie += picked != null && picked.id == 1 ? 1 : 0;
            crone += picked != null && picked.id == 11 ? 1 : 0;
        }
        check(failures, "zombie picked by weight (" + zombie + " of 20000)", Math.abs(zombie / 20000.0 - 13 / 122.0) < 0.015);
        check(failures, "crone picked by weight (" + crone + " of 20000)", Math.abs(crone / 20000.0 - 2 / 122.0) < 0.006);
        check(failures, "nothing to pick gives nothing", Predictions.pick(random, List.of()) == null);

        Prediction.AlwaysForced forced = (Prediction.AlwaysForced) Predictions.byId(6);
        check(failures, "always-forced due after its own 1208 ticks", forced != null && !forced.isPastDue(0, 1208) && forced.isPastDue(0, 1209));
        check(failures, "plain prediction due after 9600 ticks", first != null && (first instanceof Prediction.AlwaysForced || !first.isPastDue(0, 9600) && first.isPastDue(0, 9601)));

        Probe probe = new Probe(1.0);
        Predictions.register(probe);
        try {
            // a real blow through hurtServer
            hold(player, now);
            player.invulnerableTime = 0;
            player.hurtServer(level, level.damageSources().generic(), 1.0F);
            check(failures, "a blow asks the held prediction", probe.hookCalls == 1 && Predictions.held(player).size() == 1);
            probe.hurt = true;
            player.invulnerableTime = 0;
            player.hurtServer(level, level.damageSources().generic(), 1.0F);
            check(failures, "a blow fulfils the prediction", Predictions.held(player).isEmpty());
            probe.hurt = false;

            // a broken block that drops its items
            hold(player, now);
            probe.drops = true;
            BlockPos dirt = BASE.offset(-2, 0, -2);
            level.setBlock(dirt, Blocks.DIRT.defaultBlockState(), Block.UPDATE_ALL);
            Block.dropResources(level.getBlockState(dirt), level, dirt, null, player, new ItemStack(Items.IRON_SHOVEL));
            check(failures, "block drops fulfil the prediction", Predictions.held(player).isEmpty());
            probe.drops = false;
            hold(player, now);
            Block.dropResources(level.getBlockState(dirt), level, dirt, null, null, ItemStack.EMPTY);
            check(failures, "drops without a breaking player do not count", Predictions.held(player).size() == 1);

            // the periodic check
            probe.tick = true;
            Predictions.onTick(player);
            check(failures, "the tick fulfils the prediction", Predictions.held(player).isEmpty());
            probe.tick = false;

            // forced fulfilment only once past due
            probe.self = true;
            hold(player, now);
            Predictions.onTick(player);
            check(failures, "not forced before it is due", Predictions.held(player).size() == 1 && !probe.sawPastDue);
            hold(player, now - Prediction.DUE_TICKS - 1);
            Predictions.onTick(player);
            check(failures, "forced once past due", Predictions.held(player).isEmpty() && probe.sawPastDue && !probe.sawVeryOld);
            probe.self = false;
            hold(player, now - Predictions.VERY_OLD_TICKS - 1);
            Predictions.onTick(player);
            check(failures, "very old predictions are flagged", probe.sawVeryOld && Predictions.held(player).size() == 1);

            // a kind that is no longer registered: kept by blows, dropped by the tick
            Predictions.setHeld(player, List.of(new Predictions.Held(TEST_ID + 1, now)));
            player.invulnerableTime = 0;
            player.hurtServer(level, level.damageSources().generic(), 1.0F);
            check(failures, "an unknown prediction survives a blow", Predictions.held(player).size() == 1);
            Predictions.onTick(player);
            check(failures, "the tick drops an unknown prediction", Predictions.held(player).isEmpty());
            check(failures, "weight 0 is never told", Predictions.all().contains(probe) && Predictions.make(player, player, false) != probe);
        } finally {
            Predictions.unregister(TEST_ID);
            Predictions.clear(player);
            level.setBlock(BASE.offset(-2, 0, -2), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    private static final com.mojang.authlib.GameProfile LUCKY = new com.mojang.authlib.GameProfile(
            UUID.fromString("5f0b1c2e-7a43-4c1d-9e1a-77c0a3e5f009"), "[WitcheryLuckyTest]");

    /**
     * Step 3: what each of the 17 kinds does. Kinds that roll a chance are tested through copies under spare ids with
     * the chance set to 1. Works on a 15x15 stone floor at BASE (the run's area is 9x9, this one is wiped here).
     */
    private static void kinds(ServerLevel level, List<String> failures) {
        net.minecraft.server.level.ServerPlayer player = fake(level, LUCKY, BASE.getX() + 0.5, BASE.getY() + 1, BASE.getZ() + 0.5);
        player.setInvulnerable(false);
        player.connection.markClientLoaded();
        long now = Predictions.now(level.getServer());
        for (BlockPos p : BlockPos.betweenClosed(BASE.offset(-7, 0, -7), BASE.offset(7, 0, 7))) {
            level.setBlock(p, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        }
        AABB area = new AABB(BASE).inflate(16);
        var zombie = net.minecraft.world.entity.EntityTypes.ZOMBIE.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        zombie.snapTo(BASE.getX() + 2.5, BASE.getY() + 1, BASE.getZ() + 0.5, 0.0F, 0.0F);
        java.util.function.IntPredicate held = id -> Predictions.held(player).stream().anyMatch(h -> h.id() == id);
        java.util.function.IntConsumer give = id -> Predictions.setHeld(player, List.of(new Predictions.Held(id, now)));
        try {
            check(failures, "17 kinds behave", Predictions.all().stream().filter(p -> p.id < 100).allMatch(p -> p.getClass() != Prediction.class
                    && p.getClass() != Prediction.AlwaysForced.class));

            // fights: a blow from the right kind fulfils; forced, the creature comes and hunts — or befriends
            give.accept(1);
            hit(level, player, level.damageSources().generic());
            check(failures, "a plain blow is not the zombie's", held.test(1));
            hit(level, player, level.damageSources().mobAttack(zombie));
            check(failures, "a zombie blow fulfils the zombie prediction", !held.test(1));
            check(failures, "forced zombie comes 2 to 4 blocks away and hunts", Predictions.byId(1).selfFulfil(player)
                    && level.getEntitiesOfClass(net.minecraft.world.entity.monster.zombie.Zombie.class, area,
                            z -> z.getTarget() == player && near(z, player, 2, 4)).size() == 1);
            check(failures, "forced friend is a tamed wolf", Predictions.byId(12).selfFulfil(player)
                    && level.getEntitiesOfClass(net.minecraft.world.entity.animal.wolf.Wolf.class, area,
                            w -> w.isTame() && w.getTarget() == null).size() == 1);
            check(failures, "forced good crone is owned", Predictions.byId(11).selfFulfil(player)
                    && level.getEntitiesOfClass(com.witcheryport.entity.BabaYaga.class, area, b -> player.getUUID().equals(b.getOwner())).size() == 1);
            check(failures, "forced ent comes", Predictions.byId(3).selfFulfil(player)
                    && level.getEntitiesOfClass(com.witcheryport.entity.Ent.class, area, e -> e.getTarget() == player).size() == 1);
            check(failures, "forced bad crone is wild and hunts", Predictions.byId(10).selfFulfil(player)
                    && level.getEntitiesOfClass(com.witcheryport.entity.BabaYaga.class, area, b -> b.getOwner() == null && b.getTarget() == player).size() == 1);
            give.accept(2);
            hit(level, player, level.damageSources().mobAttack(zombie));
            check(failures, "a zombie blow is no arrow", held.test(2));
            hit(level, player, level.damageSources().source(net.minecraft.world.damagesource.DamageTypes.ARROW, zombie));
            check(failures, "an arrow fulfils the arrow prediction", !held.test(2));

            // rescue: the first creature blow brings an owl against the attacker
            give.accept(13);
            hit(level, player, level.damageSources().generic());
            check(failures, "no rescue without an attacker", held.test(13));
            hit(level, player, level.damageSources().mobAttack(zombie));
            check(failures, "an owl rescues from the attacker", !held.test(13)
                    && level.getEntitiesOfClass(com.witcheryport.entity.Owl.class, area, o -> o.getTarget() == zombie).size() == 1);
            give.accept(14);
            hit(level, player, level.damageSources().mobAttack(zombie));
            check(failures, "a wolf rescues from the attacker", !held.test(14)
                    && level.getEntitiesOfClass(net.minecraft.world.entity.animal.wolf.Wolf.class, area, w -> w.getTarget() == zombie).size() == 1);

            // fall: fall damage fulfils; forced, the dirt under the player gives way
            give.accept(4);
            hit(level, player, level.damageSources().fall());
            check(failures, "a fall fulfils the fall prediction", !held.test(4));
            BlockPos pit = BASE.offset(4, -1, 4);
            for (BlockPos p : BlockPos.betweenClosed(pit.offset(-1, -6, -1), pit.offset(1, 0, 1))) {
                level.setBlock(p, (p.getY() == pit.getY() ? Blocks.DIRT : Blocks.STONE).defaultBlockState(), Block.UPDATE_ALL);
            }
            player.setPos(pit.getX() + 0.5, pit.getY() + 1, pit.getZ() + 0.5);
            check(failures, "forced fall opens a gravel pit", Predictions.byId(4).selfFulfil(player) && level.getBlockState(pit).is(Blocks.GRAVEL)
                    && level.getBlockState(pit.below()).isAir() && level.getBlockState(pit.below(5)).isAir() && level.getBlockState(pit.below(6)).is(Blocks.STONE));
            check(failures, "no fall over gravel", !Predictions.byId(4).selfFulfil(player));
            for (BlockPos p : BlockPos.betweenClosed(pit.offset(-1, -6, -1), pit.offset(1, 0, 1))) {
                level.setBlock(p, (p.getY() == pit.getY() ? Blocks.GRASS_BLOCK : Blocks.STONE).defaultBlockState(), Block.UPDATE_ALL);
            }
            boolean wet = Predictions.byId(15).selfFulfil(player);
            check(failures, "forced wetting floods under gravel (" + wet + " " + level.getBlockState(pit) + " " + level.getBlockState(pit.below())
                    + " " + level.getBlockState(pit.below(2)) + " " + level.getBlockState(pit.below(3)) + ")", wet && level.getBlockState(pit).is(Blocks.GRAVEL)
                    && level.getBlockState(pit.below()).is(Blocks.WATER) && level.getBlockState(pit.below(2)).is(Blocks.WATER)
                    && level.getBlockState(pit.below(3)).is(Blocks.STONE));
            check(failures, "dry player is not wet", !Predictions.byId(15).onTick(player, false, false));
            for (BlockPos p : BlockPos.betweenClosed(pit.offset(-1, -6, -1), pit.offset(1, 0, 1))) {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            }
            player.setPos(BASE.getX() + 0.5, BASE.getY() + 1, BASE.getZ() + 0.5);
            level.setBlock(BASE.above(), Blocks.WATER.defaultBlockState(), Block.UPDATE_ALL);
            player.baseTick();
            check(failures, "a player in water is wet", Predictions.byId(15).onTick(player, false, false));
            level.setBlock(BASE.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            player.baseTick();

            // the nether trip: only for those who have been; the landing platform and its portal
            Prediction trip = Predictions.byId(16);
            check(failures, "nether trip needs a visit", !trip.isPossible(player));
            Predictions.setVisitedNether(player);
            check(failures, "nether trip told after a visit", trip.isPossible(player));
            ServerLevel nether = level.getServer().getLevel(net.minecraft.world.level.Level.NETHER);
            net.minecraft.server.level.ServerPlayer farer = fake(nether, NETHERFARER, 0.5, 70, 0.5);
            Predictions.setVisitedNether(farer);
            check(failures, "nether trip is not told in the nether", !trip.isPossible(farer));
            check(failures, "being in the nether fulfils the trip", trip.onTick(farer, false, false) && !trip.onTick(player, false, false));
            player.setPos(800.0, 70, -1600.0);
            BlockPos landing = PredictionKinds.NetherTrip.netherPlatform(player, level, nether);
            check(failures, "landing scaled by 8 (" + landing + ")", landing.getX() == 100 && landing.getZ() == -200 && landing.getY() == 70);
            player.setPos(800.0, 300, -1600.0);
            check(failures, "landing stays under the nether roof", PredictionKinds.NetherTrip.netherPlatform(player, level, nether).getY() == 100);
            player.setPos(BASE.getX() + 0.5, BASE.getY() + 1, BASE.getZ() + 0.5);
            BlockPos centre = BASE.offset(0, -20, 0);
            for (BlockPos p : BlockPos.betweenClosed(centre.offset(-5, 0, -5), centre.offset(5, 8, 5))) {
                level.setBlock(p, (p.getX() == centre.getX() + 5 ? Blocks.LAVA : Blocks.NETHERRACK).defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            PredictionKinds.NetherTrip.buildPlatform(level, centre);
            check(failures, "platform floor is 8x8 cobblestone", level.getBlockState(centre.offset(-3, 0, -3)).is(Blocks.COBBLESTONE)
                    && level.getBlockState(centre.offset(4, 0, 4)).is(Blocks.COBBLESTONE) && level.getBlockState(centre.offset(-4, 0, 0)).is(Blocks.NETHERRACK)
                    && level.getBlockState(centre.offset(4, 6, 4)).isAir());
            check(failures, "lava next to the room is sealed", level.getBlockState(centre.offset(5, 2, 0)).is(Blocks.NETHERRACK));
            check(failures, "portal frame stands in the middle", level.getBlockState(centre.offset(-1, 1, 0)).is(Blocks.OBSIDIAN)
                    && level.getBlockState(centre.offset(2, 5, 0)).is(Blocks.OBSIDIAN) && level.getBlockState(centre.offset(0, 2, 0)).is(Blocks.NETHER_PORTAL)
                    && level.getBlockState(centre.offset(1, 4, 0)).is(Blocks.NETHER_PORTAL) && level.getBlockState(centre.offset(0, 1, 2)).isAir());
            for (BlockPos p : BlockPos.betweenClosed(centre.offset(-5, 0, -5), centre.offset(5, 8, 5))) {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }

            // the registered rich pickings follow the agreed ore rules (deepslate too, raw iron)
            check(failures, "iron: both iron ores, 8 to 20 raw iron", pays(5, List.of(Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE), Items.RAW_IRON, 8, 20));
            check(failures, "diamond: stone and deepslate, 1", pays(6, List.of(Blocks.STONE, Blocks.DEEPSLATE), Items.DIAMOND, 1, 1));
            check(failures, "emerald: stone and deepslate, 1", pays(7, List.of(Blocks.STONE, Blocks.DEEPSLATE), Items.EMERALD, 1, 1));
            check(failures, "coal: both coal ores, 10 to 20 coal", pays(17, List.of(Blocks.COAL_ORE, Blocks.DEEPSLATE_COAL_ORE), Items.COAL, 10, 20));

            // rich pickings and treasure, through copies that always roll true
            Predictions.register(new PredictionKinds.MultiMine(TEST_ID + 2, 0, 1.0, "witchery.prediction.iron", 1212, 1.0,
                    List.of(Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE), () -> Items.RAW_IRON, 8, 20));
            Predictions.register(new PredictionKinds.BuriedTreasure(TEST_ID + 3, 0, 1.0, "witchery.prediction.treasure", 1210, 1.0));
            Predictions.register(new PredictionKinds.FallInLove(TEST_ID + 4, 0, 1.0, "witchery.prediction.love", 1210, 1.0));
            BlockPos ore = BASE.offset(-5, 1, -5);
            ItemStack pick = new ItemStack(Items.IRON_PICKAXE);
            give.accept(TEST_ID + 2);
            level.setBlock(ore, Blocks.DEEPSLATE_IRON_ORE.defaultBlockState(), Block.UPDATE_ALL);
            Block.dropResources(level.getBlockState(ore), level, ore, null, player, pick);
            int iron = level.getEntitiesOfClass(ItemEntity.class, new AABB(ore).inflate(2), e -> e.getItem().is(Items.RAW_IRON)).stream()
                    .mapToInt(e -> e.getItem().getCount()).sum();
            check(failures, "deepslate iron ore gives 9 to 20 extra raw iron (" + iron + ")", !held.test(TEST_ID + 2) && iron >= 10 && iron <= 21);
            level.getEntitiesOfClass(ItemEntity.class, new AABB(ore).inflate(2)).forEach(ItemEntity::discard);
            give.accept(TEST_ID + 2);
            level.setBlock(ore, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            Block.dropResources(level.getBlockState(ore), level, ore, null, player, pick);
            check(failures, "fresh prediction ignores stone", held.test(TEST_ID + 2));
            Predictions.setHeld(player, List.of(new Predictions.Held(TEST_ID + 2, now - Predictions.VERY_OLD_TICKS - 1)));
            Block.dropResources(level.getBlockState(ore), level, ore, null, player, pick);
            check(failures, "very old prediction pays out on stone", !held.test(TEST_ID + 2)
                    && !level.getEntitiesOfClass(ItemEntity.class, new AABB(ore).inflate(2), e -> e.getItem().is(Items.RAW_IRON)).isEmpty());
            level.getEntitiesOfClass(ItemEntity.class, new AABB(ore).inflate(2)).forEach(ItemEntity::discard);

            BlockPos grass = BASE.offset(5, 1, -5);
            level.setBlock(grass, Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
            give.accept(TEST_ID + 3);
            Block.dropResources(level.getBlockState(grass), level, grass, null, player, ItemStack.EMPTY);
            check(failures, "treasure needs ground under the dig", held.test(TEST_ID + 3) && !level.getBlockState(grass.below()).is(Blocks.CHEST));
            for (BlockPos p : BlockPos.betweenClosed(grass.offset(-1, -2, -1), grass.offset(1, -1, 1))) {
                level.setBlock(p, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            }
            Block.dropResources(level.getBlockState(grass), level, grass, null, player, ItemStack.EMPTY);
            check(failures, "treasure chest of mineshaft loot under the dig", !held.test(TEST_ID + 3)
                    && level.getBlockEntity(grass.below()) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest
                    && net.minecraft.world.level.storage.loot.BuiltInLootTables.ABANDONED_MINESHAFT.equals(chest.getLootTable()));
            level.setBlock(grass.below(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            // back to the plain floor (grass.below() is a floor block) so the lover below has somewhere to stand
            for (BlockPos p : BlockPos.betweenClosed(grass.offset(-1, -2, -1), grass.offset(1, 0, 1))) {
                level.setBlock(p, (p.getY() == BASE.getY() ? Blocks.STONE : Blocks.AIR).defaultBlockState(), Block.UPDATE_ALL);
            }

            // love: a villager turns up, walks over and has a baby; the walk needs the player in the level
            level.addNewPlayer(player);
            try {
                give.accept(TEST_ID + 4);
                Predictions.byId(TEST_ID + 4).onTick(player, false, false);
                var lovers = level.getEntitiesOfClass(net.minecraft.world.entity.npc.villager.Villager.class, area, v -> v.hasData(Predictions.LOVER.get()));
                check(failures, "a lover turns up 4 to 6 blocks away (" + lovers.stream().map(v -> v.blockPosition().toShortString()).toList() + ")",
                        lovers.size() == 1 && near(lovers.get(0), player, 4, 6));
                if (lovers.size() == 1) {
                    var lover = lovers.get(0);
                    PredictionKinds.FallInLove.tickLover(lover);
                    check(failures, "the lover walks to the player", lover.getBrain().getMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.WALK_TARGET).isPresent()
                            && lover.getData(Predictions.LOVER.get()).ticksLeft() == PredictionKinds.FallInLove.TIMEOUT - 1);
                    lover.snapTo(player.getX() + 1.0, player.getY(), player.getZ(), 0.0F, 0.0F);
                    PredictionKinds.FallInLove.tickLover(lover);
                    check(failures, "close by, the lover has a baby", !lover.hasData(Predictions.LOVER.get()) && lover.getAge() == 6000
                            && level.getEntitiesOfClass(net.minecraft.world.entity.npc.villager.Villager.class, area, v -> v.getAge() < 0).size() == 1);
                }
            } finally {
                level.removePlayerImmediately(player, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            }
        } finally {
            Predictions.unregister(TEST_ID + 2);
            Predictions.unregister(TEST_ID + 3);
            Predictions.unregister(TEST_ID + 4);
            level.getEntitiesOfClass(net.minecraft.world.entity.Mob.class, area).forEach(net.minecraft.world.entity.Entity::discard);
            level.getEntitiesOfClass(ItemEntity.class, area).forEach(ItemEntity::discard);
            for (BlockPos p : BlockPos.betweenClosed(BASE.offset(-7, -3, -7), BASE.offset(7, 1, 7))) {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    }

    private static final com.mojang.authlib.GameProfile NETHERFARER = new com.mojang.authlib.GameProfile(
            UUID.fromString("5f0b1c2e-7a43-4c1d-9e1a-77c0a3e5f010"), "[WitcheryNetherTest]");

    private static boolean pays(int id, List<Block> blocks, Item item, int min, int max) {
        return Predictions.byId(id) instanceof PredictionKinds.MultiMine mine && mine.blocks.equals(blocks) && mine.item.get() == item
                && mine.min == min && mine.max == max;
    }

    private static final com.mojang.authlib.GameProfile DOWSER = new com.mojang.authlib.GameProfile(
            UUID.fromString("5f0b1c2e-7a43-4c1d-9e1a-77c0a3e5f00a"), "[WitcheryDowserTest]");

    /** Step 6: the diviners feel down a column one block a tick; a whole search through onUseTick with a fake player. */
    private static void diviners(ServerLevel level, List<String> failures) {
        BlockPos top = BASE.offset(-3, -10, 3);
        BlockPos dry = top.east(2);
        try {
            for (int d = 0; d <= 8; d++) {
                level.setBlock(top.below(d), (d == 5 ? Blocks.WATER : d == 7 ? Blocks.LAVA : Blocks.STONE).defaultBlockState(), Block.UPDATE_CLIENTS);
                level.setBlock(dry.below(d), (d == 3 ? Blocks.BEDROCK : d == 2 ? Blocks.LAVA : Blocks.STONE).defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            var water = net.minecraft.tags.FluidTags.WATER;
            var lava = net.minecraft.tags.FluidTags.LAVA;
            boolean deeper = true;
            for (int d = 0; d < 5; d++) {
                deeper &= com.witcheryport.item.DivinerItem.probe(level, top, d, water) == com.witcheryport.item.DivinerItem.Probe.DEEPER;
            }
            check(failures, "water diviner feels down through stone", deeper);
            check(failures, "water diviner finds water 5 down", com.witcheryport.item.DivinerItem.probe(level, top, 5, water) == com.witcheryport.item.DivinerItem.Probe.FOUND);
            check(failures, "lava diviner passes water", com.witcheryport.item.DivinerItem.probe(level, top, 5, lava) == com.witcheryport.item.DivinerItem.Probe.DEEPER);
            check(failures, "lava diviner finds lava 7 down", com.witcheryport.item.DivinerItem.probe(level, top, 7, lava) == com.witcheryport.item.DivinerItem.Probe.FOUND);
            check(failures, "bedrock ends the search", com.witcheryport.item.DivinerItem.probe(level, dry, 3, water) == com.witcheryport.item.DivinerItem.Probe.NOTHING);
            check(failures, "the world bottom ends the search", com.witcheryport.item.DivinerItem.probe(level, dry, dry.getY() - level.getMinY(), water)
                    == com.witcheryport.item.DivinerItem.Probe.NOTHING);

            // a whole search: the fake player looks straight down at the top of the column
            net.minecraft.server.level.ServerPlayer dowser = fake(level, DOWSER, top.getX() + 0.5, top.getY() + 1, top.getZ() + 0.5);
            dowser.setXRot(90.0F);
            ItemStack rod = stack("divinerwater");
            com.witcheryport.item.DivinerItem item = (com.witcheryport.item.DivinerItem) rod.getItem();
            var aim = com.witcheryport.item.DivinerItem.aim(dowser);
            check(failures, "diviner aims at the top under the feet", aim != null && aim.getBlockPos().equals(top));
            int ticks = 0;
            while (ticks < 20 && rod.getDamageValue() == 0) {
                item.onUseTick(level, dowser, rod, com.witcheryport.item.DivinerItem.USE_TICKS - ticks);
                ticks++;
            }
            check(failures, "a search to water 5 down takes 6 ticks and one use (" + ticks + ", " + rod.getDamageValue() + ")", ticks == 6 && rod.getDamageValue() == 1);
            dowser.setXRot(0.0F);
            item.onUseTick(level, dowser, rod, com.witcheryport.item.DivinerItem.USE_TICKS);
            check(failures, "looking away ends the search for free", rod.getDamageValue() == 1);
        } finally {
            for (int d = 0; d <= 8; d++) {
                level.setBlock(top.below(d), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                level.setBlock(dry.below(d), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
    }

    private static final com.mojang.authlib.GameProfile SEEKER = new com.mojang.authlib.GameProfile(
            UUID.fromString("5f0b1c2e-7a43-4c1d-9e1a-77c0a3e5f00b"), "[WitcherySeekerTest]");

    /** Step 7: the player compass — which creatures a holder tracks, what the server sends, how the needle points. */
    private static void compass(ServerLevel level, List<String> failures) {
        // needle frames of the legacy formula for a holder facing south (yaw 0): ahead 17, behind 1, east 9, west 25
        check(failures, "needle ahead", com.witcheryport.item.PlayerCompassItem.needle(0, 10, 0.0F) == 17);
        check(failures, "needle behind", com.witcheryport.item.PlayerCompassItem.needle(0, -10, 0.0F) == 1);
        check(failures, "needle east", com.witcheryport.item.PlayerCompassItem.needle(10, 0, 0.0F) == 9);
        check(failures, "needle west", com.witcheryport.item.PlayerCompassItem.needle(-10, 0, 0.0F) == 25);
        check(failures, "needle turns with the holder", com.witcheryport.item.PlayerCompassItem.needle(-10, 0, 90.0F) == 17
                && com.witcheryport.item.PlayerCompassItem.needle(-10, 0, -270.0F) == 17);

        net.minecraft.server.level.ServerPlayer seeker = fake(level, SEEKER, BASE.getX() + 0.5, BASE.getY() + 1, BASE.getZ() + 0.5);
        var target = net.minecraft.world.entity.EntityTypes.PIG.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        target.snapTo(BASE.getX() + 0.5, BASE.getY() + 1, BASE.getZ() + 10.5, 0.0F, 0.0F);
        target.setNoGravity(true);
        level.addFreshEntity(target);
        UUID lost = UUID.randomUUID();
        try {
            ItemStack bound = stack("playercompass");
            Taglocks.set(bound, 1, new BoundEntity(target.getUUID(), "Pig"));
            ItemStack twin = bound.copy();
            ItemStack astray = stack("playercompass");
            Taglocks.set(astray, 1, new BoundEntity(lost, "Nobody"));
            seeker.getInventory().setItem(9, stack("playercompass"));
            check(failures, "holder with only an unbound compass tracks nothing", com.witcheryport.item.PlayerCompassItem.boundIn(seeker).isEmpty());
            seeker.getInventory().setItem(0, bound);
            seeker.getInventory().setItem(5, twin);
            java.util.Set<UUID> ids = com.witcheryport.item.PlayerCompassItem.boundIn(seeker);
            check(failures, "two compasses on one pig track it once", ids.equals(java.util.Set.of(target.getUUID())));
            seeker.getInventory().setItem(10, astray);
            ids = com.witcheryport.item.PlayerCompassItem.boundIn(seeker);
            var found = com.witcheryport.item.PlayerCompassItem.locate(seeker, ids, 512);
            check(failures, "the loaded pig is located, the missing creature is not", ids.size() == 2 && found.size() == 1
                    && found.get(0).id().equals(target.getUUID()) && found.get(0).z() == target.getZ());
            check(failures, "beyond the range the pig is not sent", com.witcheryport.item.PlayerCompassItem.locate(seeker, ids, 8).isEmpty());

            var payload = new com.witcheryport.network.LocatorTargetsPayload(found);
            var buf = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), level.registryAccess());
            com.witcheryport.network.LocatorTargetsPayload.CODEC.encode(buf, payload);
            check(failures, "locator packet round trip", com.witcheryport.network.LocatorTargetsPayload.CODEC.decode(buf).equals(payload));

            // the client side: what came in points the needle; stale or missing positions spin; unbound reads 0
            com.witcheryport.item.PlayerCompassItem.forgetAll();
            long now = 1000L;
            com.witcheryport.item.PlayerCompassItem.accept(found, now);
            check(failures, "compass points at the pig ahead", com.witcheryport.item.PlayerCompassItem.frame(bound, seeker.getX(), seeker.getZ(), 0.0F, now, 0) == 17);
            check(failures, "unbound compass shows frame 0", com.witcheryport.item.PlayerCompassItem.frame(stack("playercompass"), 0, 0, 0.0F, now, 0) == 0);
            java.util.Set<Integer> spins = new java.util.HashSet<>();
            for (int t = 0; t < 8; t++) {
                int frame = com.witcheryport.item.PlayerCompassItem.frame(astray, 0, 0, 0.0F, now + t * com.witcheryport.item.PlayerCompassItem.SEND_PERIOD, 0);
                if (frame >= 1 && frame <= 32) {
                    spins.add(frame);
                }
            }
            check(failures, "a creature out of reach makes the needle spin (" + spins + ")", spins.size() >= 3);
            long late = now + com.witcheryport.item.PlayerCompassItem.FORGET_TICKS + 1;
            com.witcheryport.item.PlayerCompassItem.accept(List.of(), late);
            check(failures, "positions not repeated are forgotten", !com.witcheryport.item.PlayerCompassItem.knows(target.getUUID()));
        } finally {
            com.witcheryport.item.PlayerCompassItem.forgetAll();
            target.discard();
        }
    }

    private static final com.mojang.authlib.GameProfile READER = new com.mojang.authlib.GameProfile(
            UUID.fromString("5f0b1c2e-7a43-4c1d-9e1a-77c0a3e5f00e"), "[WitcheryReaderTest]");

    /** Step 8: the pages and sections of the book of biomes, what a page says, the page packet. */
    private static void biomeBook(ServerLevel level, List<String> failures) {
        var biomes = level.registryAccess().lookupOrThrow(Registries.BIOME);
        com.witcheryport.item.BiomeBookPages.Pages pages = com.witcheryport.item.BiomeBookPages.build(biomes);
        int[] starts = pages.sectionStarts();
        check(failures, "14 sections in legacy order", starts.length == 14 && com.witcheryport.item.BiomeBookPages.SECTIONS.get(3).name().equals("mesa"));
        boolean ordered = true;
        for (int i = 1; i < starts.length; i++) {
            ordered &= starts[i] >= starts[i - 1];
        }
        check(failures, "sections follow each other (" + pages.size() + " pages)", ordered && pages.size() > 50);
        check(failures, "a new book opens on the beach, page 0", pages.indexOf(BiomeBookItem.DEFAULT) == 0 && pages.get(0).equals(Biomes.BEACH));
        int forest = pages.indexOf(Biomes.DARK_FOREST);
        check(failures, "the dark forest is in the forest section (page " + forest + ")", forest >= starts[1] && forest < starts[2]);
        List<String> empty = java.util.stream.IntStream.range(0, 14)
                .filter(i -> (i + 1 < 14 ? starts[i + 1] : pages.size()) == starts[i])
                .mapToObj(i -> com.witcheryport.item.BiomeBookPages.SECTIONS.get(i).name()).toList();
        // c:is_wasteland and c:is_magical hold no vanilla biome (only modded ones); an empty section's bookmark opens the next section
        check(failures, "only modded sections are empty " + empty, List.of("wasteland", "magical").containsAll(empty));
        check(failures, "a biome outside the book opens page 0", pages.indexOf(net.minecraft.world.level.biome.Biomes.THE_VOID) == 0);

        var plains = com.witcheryport.item.BiomeBookPages.Info.of(biomes.getValueOrThrow(Biomes.PLAINS));
        check(failures, "plains: rain 0.4, temp 0.8, rain and lightning, no snow", plains.downfall() == 0.4F && plains.temperature() == 0.8F
                && !plains.humid() && !plains.snows() && plains.lightning());
        var snowy = com.witcheryport.item.BiomeBookPages.Info.of(biomes.getValueOrThrow(Biomes.SNOWY_PLAINS));
        check(failures, "snowy plains snow without lightning", snowy.snows() && !snowy.lightning());
        var jungle = com.witcheryport.item.BiomeBookPages.Info.of(biomes.getValueOrThrow(Biomes.JUNGLE));
        check(failures, "the jungle is humid", jungle.humid());
        var desert = com.witcheryport.item.BiomeBookPages.Info.of(biomes.getValueOrThrow(Biomes.DESERT));
        check(failures, "the desert neither snows nor storms", !desert.snows() && !desert.lightning());

        net.minecraft.server.level.ServerPlayer reader = fake(level, READER, BASE.getX() + 0.5, BASE.getY() + 1, BASE.getZ() + 0.5);
        var main = net.minecraft.world.InteractionHand.MAIN_HAND;
        var off = net.minecraft.world.InteractionHand.OFF_HAND;
        reader.setItemInHand(main, stack("bookbiomes2"));
        reader.setItemInHand(off, new ItemStack(Items.PAPER));
        check(failures, "the packet turns the held book", BiomeBookItem.turnTo(reader, main, Biomes.DARK_FOREST)
                && BiomeBookItem.selected(reader.getItemInHand(main)).equals(Biomes.DARK_FOREST));
        check(failures, "the packet ignores what is not a book", !BiomeBookItem.turnTo(reader, off, Biomes.DESERT)
                && !reader.getItemInHand(off).has(WitcheryComponents.BIOME.get()));
        ResourceKey<net.minecraft.world.level.biome.Biome> unknown = ResourceKey.create(Registries.BIOME, Identifier.fromNamespaceAndPath("witchery", "nowhere"));
        check(failures, "the packet ignores a biome this world lacks", !BiomeBookItem.turnTo(reader, main, unknown)
                && BiomeBookItem.selected(reader.getItemInHand(main)).equals(Biomes.DARK_FOREST));
        var payload = new com.witcheryport.network.BiomePagePayload(off, Biomes.MUSHROOM_FIELDS);
        var buf = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), level.registryAccess());
        com.witcheryport.network.BiomePagePayload.CODEC.encode(buf, payload);
        check(failures, "page packet round trip", com.witcheryport.network.BiomePagePayload.CODEC.decode(buf).equals(payload));
    }

    private static final com.mojang.authlib.GameProfile SLEEPER = new com.mojang.authlib.GameProfile(
            UUID.fromString("5f0b1c2e-7a43-4c1d-9e1a-77c0a3e5f00c"), "[WitcherySleeperTest]");
    private static final com.mojang.authlib.GameProfile WAKER = new com.mojang.authlib.GameProfile(
            UUID.fromString("5f0b1c2e-7a43-4c1d-9e1a-77c0a3e5f00d"), "[WitcheryWakerTest]");

    /** Step 5: hanging weaves, who counts as asleep, which dream the sleepers nearby get. */
    private static void dreamCatchers(ServerLevel level, List<String> failures) {
        BlockPos wall = BASE.offset(0, 1, -3);
        net.minecraft.server.level.ServerPlayer sleeper = fake(level, SLEEPER, BASE.getX() + 0.5, BASE.getY() + 1, BASE.getZ() - 1.5);
        net.minecraft.server.level.ServerPlayer waker = fake(level, WAKER, BASE.getX() + 1.5, BASE.getY() + 1, BASE.getZ() - 1.5);
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        try {
            level.setBlock(BASE.offset(0, 0, -3), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(wall, Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
            ItemStack weaves = stack("ingredient_weavesaturation");
            weaves.setCount(3);
            sleeper.setItemInHand(hand, weaves);
            var item = (DreamWeaveItem) weaves.getItem();
            var side = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(wall), Direction.SOUTH, wall, false);
            item.useOn(new net.minecraft.world.item.context.UseOnContext(sleeper, hand, side));
            BlockPos hung = wall.south();
            BlockState state = level.getBlockState(hung);
            check(failures, "a weave hangs on the side of a block as a dream catcher", state.getBlock() instanceof DreamCatcherBlock
                    && state.getValue(DreamCatcherBlock.FACING) == Direction.SOUTH && state.getValue(DreamCatcherBlock.WEAVE) == DreamWeaveItem.Weave.SATURATION
                    && weaves.getCount() == 2);
            check(failures, "no second catcher in the same place", item.useOn(new net.minecraft.world.item.context.UseOnContext(sleeper, hand, side))
                    == net.minecraft.world.InteractionResult.FAIL && weaves.getCount() == 2);
            var top = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(wall), Direction.UP, wall, false);
            item.useOn(new net.minecraft.world.item.context.UseOnContext(sleeper, hand, top));
            check(failures, "nothing hangs on top of a block", !(level.getBlockState(wall.above()).getBlock() instanceof DreamCatcherBlock) && weaves.getCount() == 2);
            check(failures, "picking a catcher gives its weave", state.getCloneItemStack(level, hung, false).is(item("ingredient_weavesaturation")));

            // who counts as asleep
            sleeper.startSleeping(sleeper.blockPosition());
            List<net.minecraft.server.level.ServerPlayer> two = List.of(sleeper, waker);
            check(failures, "nobody online is nobody asleep", !DreamCatcherBlockEntity.enoughAsleep(List.of(), 100));
            check(failures, "one of two in bed is not everyone", !DreamCatcherBlockEntity.enoughAsleep(two, 100));
            check(failures, "one of two in bed is half", DreamCatcherBlockEntity.enoughAsleep(two, 50));
            check(failures, "the one in bed is everyone", DreamCatcherBlockEntity.enoughAsleep(List.of(sleeper), 100));

            // the dreams: day sleepers who are not vampires; a nightmare weaver nearby; an intensity weaver nearby
            sleeper.stopSleeping();
            level.addNewPlayer(sleeper);
            try {
                DreamCatcherBlockEntity.giveDreams(level, hung, DreamWeaveItem.Weave.SATURATION, true);
                var fed = sleeper.getEffect(net.minecraft.world.effect.MobEffects.SATURATION);
                check(failures, "waking to day gives the saturation dream", fed != null && fed.getDuration() == 4800 && fed.getAmplifier() == 0);
                sleeper.removeAllEffects();
                DreamCatcherBlockEntity.giveDreams(level, hung, DreamWeaveItem.Weave.SATURATION, false);
                check(failures, "waking to night gives a human nothing", sleeper.getActiveEffects().isEmpty());
                com.witcheryport.vampire.Vampirism.setLevel(sleeper, 1);
                DreamCatcherBlockEntity.giveDreams(level, hung, DreamWeaveItem.Weave.SATURATION, true);
                check(failures, "waking to day gives a vampire nothing", sleeper.getActiveEffects().isEmpty());
                DreamCatcherBlockEntity.giveDreams(level, hung, DreamWeaveItem.Weave.SATURATION, false);
                check(failures, "a vampire waking to night dreams", sleeper.hasEffect(net.minecraft.world.effect.MobEffects.SATURATION));
                com.witcheryport.vampire.Vampirism.setLevel(sleeper, 0);
                sleeper.removeAllEffects();

                BlockPos second = hung.east(2);
                level.setBlock(second.north(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
                level.setBlock(second, DreamWeaveItem.place(level, second, Direction.SOUTH, DreamWeaveItem.Weave.INTENSITY), Block.UPDATE_ALL);
                DreamCatcherBlockEntity.giveDreams(level, hung, DreamWeaveItem.Weave.SATURATION, true);
                fed = sleeper.getEffect(net.minecraft.world.effect.MobEffects.SATURATION);
                check(failures, "intensity lengthens the saturation dream", fed != null && fed.getDuration() == 7200 && fed.getAmplifier() == 0);
                sleeper.removeAllEffects();
                DreamCatcherBlockEntity.giveDreams(level, hung, DreamWeaveItem.Weave.MOVE_FAST, true);
                var fast = sleeper.getEffect(net.minecraft.world.effect.MobEffects.SPEED);
                check(failures, "intensity strengthens and shortens other dreams", fast != null && fast.getDuration() == 4800 && fast.getAmplifier() == 1);
                sleeper.removeAllEffects();
                level.setBlock(second, level.getBlockState(second).setValue(DreamCatcherBlock.WEAVE, DreamWeaveItem.Weave.NIGHTMARES), Block.UPDATE_ALL);
                DreamCatcherBlockEntity.giveDreams(level, hung, DreamWeaveItem.Weave.SATURATION, true);
                var hungry = sleeper.getEffect(net.minecraft.world.effect.MobEffects.HUNGER);
                check(failures, "a nightmare weaver nearby gives the nightmare", hungry != null && hungry.getDuration() == 4800
                        && !sleeper.hasEffect(net.minecraft.world.effect.MobEffects.SATURATION));
                sleeper.removeAllEffects();
                DreamCatcherBlockEntity.apply(sleeper, DreamWeaveItem.Weave.INTENSITY, true, true);
                check(failures, "an intensity dream shortened below nothing is skipped", sleeper.getActiveEffects().isEmpty());
                level.setBlock(second, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                level.setBlock(second.north(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);

                // the watch: with the sleeper in bed the catcher waits for the opposite time of day
                sleeper.startSleeping(sleeper.blockPosition());
                if (level.getBlockEntity(hung) instanceof DreamCatcherBlockEntity catcher) {
                    DreamCatcherBlockEntity.serverTick(level, hung, level.getBlockState(hung), catcher);
                    boolean first = catcher.isWaiting();
                    DreamCatcherBlockEntity.serverTick(level, hung, level.getBlockState(hung), catcher);
                    check(failures, "the catcher keeps watching while the sleeper lies in bed", first && catcher.isWaiting());
                    sleeper.stopSleeping();
                    DreamCatcherBlockEntity.serverTick(level, hung, level.getBlockState(hung), catcher);
                    check(failures, "a sleeper who got up before the change is forgotten", !catcher.isWaiting());
                } else {
                    failures.add("hung dream catcher has no block entity");
                }
            } finally {
                level.removePlayerImmediately(sleeper, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            }

            level.setBlock(wall, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            check(failures, "the catcher falls with its wall and gives back its weave", level.getBlockState(hung).isAir()
                    && !level.getEntitiesOfClass(ItemEntity.class, new AABB(hung).inflate(2), e -> e.getItem().is(item("ingredient_weavesaturation"))).isEmpty());
        } finally {
            for (BlockPos p : BlockPos.betweenClosed(BASE.offset(-1, 0, -4), BASE.offset(3, 2, -1))) {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            level.getEntitiesOfClass(ItemEntity.class, new AABB(BASE).inflate(8)).forEach(ItemEntity::discard);
        }
    }

    private static void hit(ServerLevel level, net.minecraft.server.level.ServerPlayer player, net.minecraft.world.damagesource.DamageSource source) {
        player.invulnerableTime = 0;
        player.setHealth(player.getMaxHealth());
        player.hurtServer(level, source, 1.0F);
    }

    /** Within min..max blocks of the player along x and along z (the legacy spot rule). */
    private static boolean near(net.minecraft.world.entity.Entity entity, net.minecraft.server.level.ServerPlayer player, int min, int max) {
        int dx = Math.abs(entity.getBlockX() - player.getBlockX());
        int dz = Math.abs(entity.getBlockZ() - player.getBlockZ());
        return dx >= min && dx <= max && dz >= min && dz <= max;
    }

    private static void hold(net.minecraft.server.level.ServerPlayer player, long madeAt) {
        Predictions.setHeld(player, List.of(new Predictions.Held(TEST_ID, madeAt)));
    }

    private static ItemStack craft(ServerLevel level, ItemStack... grid) {
        CraftingInput input = CraftingInput.of(3, 3, List.of(grid));
        return level.getServer().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level)
                .map(holder -> holder.value().assemble(input)).orElse(ItemStack.EMPTY);
    }

    private static Item item(String name) {
        return WitcheryItems.ALL.get(name).get();
    }

    private static ItemStack stack(String name) {
        return new ItemStack(item(name));
    }

    private static void check(List<String> failures, String what, boolean ok) {
        if (!ok) {
            failures.add(what);
        }
    }
}
