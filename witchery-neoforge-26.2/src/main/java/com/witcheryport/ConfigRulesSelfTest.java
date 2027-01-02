package com.witcheryport;

import com.mojang.authlib.GameProfile;
import com.witcheryport.book.GuideBook;
import com.witcheryport.entity.Follower;
import com.witcheryport.item.GlassGobletItem;
import com.witcheryport.item.Taglocks;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.registry.WitcheryRecipes;
import com.witcheryport.ritual.ActiveRitual;
import com.witcheryport.ritual.BiomePainter;
import com.witcheryport.ritual.Rite;
import com.witcheryport.ritual.RiteState;
import com.witcheryport.ritual.Ritual;
import com.witcheryport.ritual.RitualStep;
import com.witcheryport.ritual.rite.EclipseRite;
import com.witcheryport.ritual.rite.LateRites;
import com.witcheryport.vampire.LilithOffers;
import com.witcheryport.vampire.Vampirism;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.players.NameAndId;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.level.LevelEvent;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

/** Exercises the gameplay outcomes of the settings after the server loads its TOML. */
public final class ConfigRulesSelfTest {
    private ConfigRulesSelfTest() {}

    public static int run(CommandSourceStack source) {
        var level = source.getLevel();
        var at = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 25);
        if (level.dimension() != Level.OVERWORLD || !level.hasChunksAt(at.offset(-10, 0, -10), at.offset(10, 0, 10))
                || !level.isEmptyBlock(at) || !level.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(8, 2, 8)).isEmpty()) {
            source.sendFailure(Component.literal("Config rules requires loaded, empty Overworld sky at " + at));
            return 0;
        }
        var collector = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "ConfigCollector"));
        var target = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "ConfigTarget"));
        collector.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        target.snapTo(at.getX() + 1.5, at.getY(), at.getZ() + 0.5, 0, 0);
        try {
            verifyBramble(level, collector);
            verifyClimate(level, at, collector);
            verifyTaglocks(level, collector, target);
            verifyVampire(level, at, collector);
            verifySpawns(level, at);
            verifyEclipse(level, at, collector, target);
            Witchery.LOGGER.info("Config rules selftest passed (bramble, climate, taglocks, vampires, spawns and eclipses)");
            source.sendSuccess(() -> Component.literal("Config rules selftest passed"), false);
            return 1;
        } catch (RuntimeException error) {
            Witchery.LOGGER.error("Config rules selftest failed", error);
            source.sendFailure(Component.literal("Config rules selftest failed: " + error.getMessage()));
            return 0;
        }
    }

    private static void verifyBramble(ServerLevel level, FakePlayer reader) {
        boolean enabled = Config.ALLOW_VOID_BRAMBLE_RECIPE.get();
        var luck = item("ingredient_dropofluck");
        var mutandis = item("ingredient_mutandisextremis");
        var star = new ItemStack(Items.NETHER_STAR);
        var input = CraftingInput.of(3, 3, List.of(luck, mutandis, luck, star, item("bramble"), star, luck, mutandis, luck));
        var match = level.recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, level);
        require(match.isPresent() == enabled, "void bramble output availability");
        if (match.isPresent()) {
            var result = match.orElseThrow().value().assemble(input);
            require(result.is(item("voidbramble").getItem()) && result.getCount() == 4, "four void brambles crafted");
        }
        var displays = new ArrayList<>();
        level.recipeAccess().listDisplaysForRecipe(WitcheryRecipes.VOID_BRAMBLE, displays::add);
        require(displays.isEmpty() != enabled, "void bramble recipe book availability");
        var page = GuideBook.HERBS.pages(reader).stream()
                .filter(p -> p.key().getPath().equals("herbs/voidbramble")).findFirst().orElseThrow();
        require(page.text().getContents() instanceof TranslatableContents text
                && text.getKey().endsWith(enabled ? ".text" : ".disabled"), "herb guide follows actual recipe");
    }

    private static void verifyClimate(ServerLevel level, BlockPos at, FakePlayer reader) {
        var chunk = level.getChunkAt(at);
        int x = at.getX() >> 2;
        int z = at.getZ() >> 2;
        var original = chunk.getNoiseBiome(x, at.getY() >> 2, z);
        require(!original.is(Biomes.MUSHROOM_FIELDS), "climate test needs a different original biome");
        for (int y = level.getMinY() >> 2; y <= level.getMaxY() >> 2; y++) {
            require(chunk.getNoiseBiome(x, y, z).equals(original), "climate test needs a uniform biome column");
        }
        var focus = new ItemEntity(level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, new ItemStack(Items.RED_MUSHROOM));
        require(level.addFreshEntity(focus), "could not place climate focus");
        try {
            boolean enabled = Config.ALLOW_BIOME_MODIFICATION_RITUALS.get();
            var ritual = fixture(new LateRites.ClimateChange(1), 4);
            var step = ritual.steps().getFirst();
            RitualStep.Result result = RitualStep.Result.STARTING;
            for (int tick = 0; tick <= 80 && (result == RitualStep.Result.STARTING || result == RitualStep.Result.UPKEEP); tick += 20) {
                result = step.run(level, at, tick, ritual);
            }
            require(result == (enabled ? RitualStep.Result.COMPLETED : RitualStep.Result.ABORTED_REFUND), "climate rite result");
            var current = chunk.getNoiseBiome(x, at.getY() >> 2, z);
            require(enabled ? current.is(Biomes.MUSHROOM_FIELDS) : current.equals(original), "climate changed only when enabled");
            var intro = GuideBook.BIOMES.pages(reader).getFirst().text();
            require(intro.getContents() instanceof TranslatableContents text
                    && text.getKey().endsWith(enabled ? ".text" : ".disabled"), "biome guide follows current setting");
        } finally {
            focus.discard();
            BiomePainter.paint(level, at, 1, original, false);
        }
    }

    private static void verifyTaglocks(ServerLevel level, FakePlayer collector, FakePlayer target) {
        boolean pvp = level.isPvpAllowed();
        var operators = level.getServer().getPlayerList();
        var targetId = new NameAndId(target.getGameProfile());
        try {
            level.getGameRules().set(GameRules.PVP, false, level.getServer());
            tryBind(collector, target, !Config.RESTRICT_TAGLOCK_COLLECTION_ON_NON_PVP_SERVERS.get());
            level.getGameRules().set(GameRules.PVP, true, level.getServer());
            tryBind(collector, target, true);
            operators.op(targetId);
            tryBind(collector, target, !Config.RESTRICT_TAGLOCK_COLLECTION_FOR_OPS.get());
            tryBind(target, target, true);
        } finally {
            operators.deop(targetId);
            level.getGameRules().set(GameRules.PVP, pvp, level.getServer());
        }
    }

    private static void tryBind(FakePlayer collector, FakePlayer target, boolean allowed) {
        var kit = item("taglockkit");
        collector.setItemInHand(InteractionHand.MAIN_HAND, kit);
        kit.getItem().interactLivingEntity(kit, collector, target, InteractionHand.MAIN_HAND);
        var result = collector.getMainHandItem();
        require(allowed ? Taglocks.isBoundTo(result, target, 1) : result == kit && kit.getCount() == 1
                && !Taglocks.has(kit, 1), "taglock collection and kit consumption follow the rule");
    }

    private static void verifyEclipse(ServerLevel level, BlockPos at, FakePlayer first, FakePlayer second) {
        var clock = level.dimensionType().defaultClock().orElseThrow();
        long oldTime = level.clockManager().getTotalTicks(clock);
        var last = level.getExistingData(RiteState.LAST_ECLIPSE.get());
        try {
            level.addNewPlayer(first);
            level.addNewPlayer(second);
            level.removeData(RiteState.LAST_ECLIPSE.get());
            var ritual = fixture(new EclipseRite(), 0);
            var step = ritual.steps().getFirst();
            level.clockManager().setTotalTicks(clock, 1000);
            require(step.run(level, at, 30, ritual) == RitualStep.Result.COMPLETED
                    && level.clockManager().getTotalTicks(clock) == 18000, "first eclipse changes the clock");
            level.clockManager().setTotalTicks(clock, 1100);
            boolean restricted = Config.RITE_OF_ECLIPSE_COOLDOWN_SECONDS.get() > 0;
            require(step.run(level, at, 30, ritual) == (restricted ? RitualStep.Result.ABORTED_REFUND : RitualStep.Result.COMPLETED)
                    && level.clockManager().getTotalTicks(clock) == (restricted ? 1100 : 18000), "second eclipse obeys the cooldown");
        } finally {
            level.clockManager().setTotalTicks(clock, oldTime);
            level.removeData(RiteState.LAST_ECLIPSE.get());
            last.ifPresent(tick -> level.setData(RiteState.LAST_ECLIPSE.get(), tick));
            if (level.players().contains(second)) level.removePlayerImmediately(second, Entity.RemovalReason.DISCARDED);
            if (level.players().contains(first)) level.removePlayerImmediately(first, Entity.RemovalReason.DISCARDED);
        }
    }

    private static void verifySpawns(ServerLevel level, BlockPos at) {
        var fixture = WeightedList.<MobSpawnSettings.SpawnerData>builder()
                .add(new MobSpawnSettings.SpawnerData(WitcheryEntities.GOBLIN.get(), 1, 3), 3)
                .add(new MobSpawnSettings.SpawnerData(EntityTypes.PIG, 1, 3), 10).build();
        var event = NeoForge.EVENT_BUS.post(new LevelEvent.PotentialSpawns(level, MobCategory.CREATURE, at, fixture));
        require(event.getSpawnerDataList().stream().anyMatch(entry -> entry.value().type() == WitcheryEntities.GOBLIN.get()
                        && entry.weight() == Config.HOBGOBLIN_SPAWN_WEIGHT.get()), "hobgoblin weight in the spawn list");
        require(event.getSpawnerDataList().stream().anyMatch(entry -> entry.value().type() == EntityTypes.PIG
                        && entry.weight() == 10), "the other mob retains its weight");

        var floor = at.below();
        require(level.isEmptyBlock(floor), "spawn test needs an empty block for its fixture");
        level.setBlockAndUpdate(floor, Blocks.STONE.defaultBlockState());
        try {
            var witch = WitcheryEntities.COVEN_WITCH.get();
            var first = new LegacyRandomSource(0) {
                @Override public int nextInt(int bound) { return 0; }
            };
            var last = new LegacyRandomSource(0) {
                @Override public int nextInt(int bound) { return bound - 1; }
            };
            require(SpawnPlacements.checkSpawnRules(witch, level, EntitySpawnReason.NATURAL, at, first),
                    "first coven witch roll succeeds");
            require(SpawnPlacements.checkSpawnRules(witch, level, EntitySpawnReason.NATURAL, at, last)
                    == (Config.COVEN_WITCH_SPAWN_WEIGHT.get() == 1), "last coven witch roll follows the setting");
        } finally {
            level.removeBlock(floor, false);
        }
    }

    private static void verifyVampire(ServerLevel level, BlockPos at, FakePlayer player) {
        boolean quests = Config.ALLOW_VAMPIRE_QUESTS.get();
        Vampirism.setLevel(player, 1);
        Vampirism.setBlood(player, 0);
        Vampirism.addBlood(player, Vampirism.maxBlood(1));
        require(Vampirism.level(player) == (quests ? 2 : 1), "full blood advances the first vampire quest only when allowed");
        Vampirism.setLevel(player, 6);
        Vampirism.increaseCap(player, 7);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.POPPY));
        require(LilithOffers.offer(player) == quests && Vampirism.level(player) == (quests ? 7 : 6),
                "Lilith's quest raises the player only when allowed");
        Vampirism.setLevel(player, 0);

        var area = AABB.encapsulatingFullBlocks(at.offset(-3, -1, -3), at.offset(3, 2, 3));
        require(BlockPos.betweenClosedStream(at.offset(-3, -1, -3), at.offset(3, 2, 3))
                .allMatch(level::isEmptyBlock) && level.getEntitiesOfClass(Follower.class, area.inflate(32)).isEmpty(),
                "birth rite test needs empty sky and no other follower nearby");
        var clock = level.dimensionType().defaultClock().orElseThrow();
        long startTime = level.clockManager().getTotalTicks(clock);
        try {
            for (int x = -3; x <= 3; x++) {
                for (int z = -3; z <= 3; z++) {
                    level.setBlockAndUpdate(at.offset(x, -1, z), Blocks.STONE.defaultBlockState());
                    var state = Math.abs(x) == 3 && Math.abs(z) == 3 ? Blocks.TORCH
                            : Math.max(Math.abs(x), Math.abs(z)) == 3 || Math.abs(x) == 2 && Math.abs(z) == 2 ? Blocks.TRIPWIRE
                            : Math.max(Math.abs(x), Math.abs(z)) == 1 ? Blocks.REDSTONE_WIRE : Blocks.AIR;
                    if (state != Blocks.AIR) level.setBlockAndUpdate(at.offset(x, 0, z), state.defaultBlockState());
                }
            }
            level.setBlockAndUpdate(at, Blocks.SKELETON_SKULL.defaultBlockState());
            // Populate the one southern corner excluded by the required ring as well; the rite accepts extra string.
            require(GlassGobletItem.isRitual(level, at), "valid birth rite fixture");
            level.clockManager().setTotalTicks(clock, 18000);
            level.updateSkyBrightness();
            require(!level.isBrightOutside(), "birth rite is attempted at night");
            player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 1.6, 180, 0);
            player.lookAt(EntityAnchorArgument.Anchor.EYES, Vec3.atBottomCenterOf(at).add(0, 0.27, 0));
            var goblet = item("glassgoblet");
            goblet.set(WitcheryComponents.BLOOD_OWNER.get(), "chicken");
            player.setItemInHand(InteractionHand.MAIN_HAND, goblet);
            goblet.getItem().use(level, player, InteractionHand.MAIN_HAND);
            boolean summon = Config.ALLOW_VAMPIRE_RITUAL.get();
            require(GlassGobletItem.hasBlood(goblet) != summon
                    && (level.getEntitiesOfClass(Follower.class, area.inflate(4)).size() == 1) == summon,
                    "Elle and consumed blood follow the birth rite setting");
        } finally {
            player.stopUsingItem();
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            level.getEntitiesOfClass(Follower.class, area.inflate(4)).forEach(Entity::discard);
            BlockPos.betweenClosedStream(at.offset(-3, -1, -3), at.offset(3, 0, 3))
                    .forEach(pos -> level.removeBlock(pos, false));
            level.clockManager().setTotalTicks(clock, startTime);
            level.updateSkyBrightness();
        }
    }

    private static ActiveRitual fixture(Rite rite, int coven) {
        var steps = new ArrayList<RitualStep>();
        rite.addSteps(steps);
        var ritual = new Ritual(-1, "config_selftest", rite, null, EnumSet.noneOf(Ritual.Trait.class), List.of());
        return new ActiveRitual(ritual, steps, null, coven);
    }

    private static ItemStack item(String name) {
        return new ItemStack(WitcheryItems.ALL.get(name).get());
    }

    private static void require(boolean passed, String label) {
        if (!passed) throw new IllegalStateException(label);
    }
}
