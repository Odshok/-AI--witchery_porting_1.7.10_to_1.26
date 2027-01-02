package com.witcheryport.book;

import static com.witcheryport.book.BookCauldronSelfTest.drop;
import static com.witcheryport.book.BookCauldronSelfTest.require;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.block.entity.AltarBlockEntity;
import com.witcheryport.block.entity.CauldronBlockEntity;
import com.witcheryport.brew.BrewRitual;
import com.witcheryport.brew.Brewing;
import com.witcheryport.item.BrewFuelItem;
import com.witcheryport.item.CauldronCatalogue;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.ritual.CircleConfig;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayer;

public final class BookRecipesSelfTest {
    private BookRecipesSelfTest() {}

    public static int run(CommandSourceStack source) {
        try {
            var level = source.getLevel();
            var pos = BlockPos.containing(source.getPosition());
            int entries = checkBook(level);
            checkRituals(level, pos);
            String result = "Books recipes selftest passed (" + entries
                    + " catalogue entries, all 26 item results, eight stack variants, circle costs and Leonard timing)";
            Witchery.LOGGER.info(result);
            source.sendSuccess(() -> Component.literal(result), false);
            return 1;
        } catch (RuntimeException error) {
            Witchery.LOGGER.error("Books recipes selftest failed", error);
            source.sendFailure(Component.literal("Books recipes selftest failed: " + error.getMessage()));
            return 0;
        }
    }

    private static int checkBook(ServerLevel level) {
        var reader = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "RecipeReader")) {
            @Override
            public void openItemGui(ItemStack book, InteractionHand hand) {}
        };
        var stack = new ItemStack(WitcheryItems.ALL.get("cauldronbook").get());
        reader.setItemInHand(InteractionHand.MAIN_HAND, stack);
        stack.use(level, reader, InteractionHand.MAIN_HAND);
        List<Component> pages = stack.get(DataComponents.WRITTEN_BOOK_CONTENT).getPages(false);
        var actual = new HashSet<String>();
        for (Component page : pages) {
            String ingredients = page.getStyle().getInsertion();
            if (ingredients != null) require(actual.add(ingredients), "duplicate catalogue entry " + ingredients);
        }
        int entries = actual.size();

        for (var action : Brewing.allActions()) {
            if (action instanceof BrewRitual.Action ritual && !ritual.recipes().isEmpty()) {
                for (var recipe : ritual.recipes()) {
                    List<String> inputs = new ArrayList<>(recipe.needed());
                    inputs.add(action.key);
                    require(actual.remove(String.join(" ", inputs)), "missing recipe " + inputs);
                    for (String id : inputs) {
                        String sequence = String.join(" ", inputs);
                        require(CauldronCatalogue.findPages(pages, id).stream().anyMatch(index ->
                                sequence.equals(pages.get(index).getStyle().getInsertion())),
                                "search " + id + " misses " + inputs);
                    }
                }
            } else {
                require(actual.remove(action.key), "missing ingredient " + action.key);
            }
        }
        require(actual.isEmpty(), "unregistered ingredients in the catalogue: " + actual);
        require(CauldronCatalogue.findPages(pages, " MINECRAFT:NETHER_WART ").size() > 5,
                "ID search finds both the modifier and ritual ingredients");
        require(CauldronCatalogue.findPages(pages, "witchery:biomenote").size() == 1, "late seasons effect");
        require(CauldronCatalogue.findPages(pages, "witchery:unused_ingredient").isEmpty(), "unknown ID");
        var ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        var restored = ItemStack.CODEC.parse(ops, ItemStack.CODEC.encodeStart(ops, stack).getOrThrow()).getOrThrow();
        reader.setItemInHand(InteractionHand.OFF_HAND, restored);
        restored.use(level, reader, InteractionHand.OFF_HAND);
        require(pages.equals(restored.get(DataComponents.WRITTEN_BOOK_CONTENT).getPages(false)), "pages and links survive reload");
        return entries;
    }

    private static void checkRituals(ServerLevel level, BlockPos pos) {
        BlockPos altarPos = pos.east(6);
        var fixtures = new ArrayList<>(List.of(pos, pos.below(), pos.below(2), altarPos));
        var small = ring(pos, '1');
        var medium = ring(pos, '2');
        for (var glyph : java.util.stream.Stream.concat(small.stream(), medium.stream()).toList()) {
            fixtures.add(glyph);
            fixtures.add(glyph.below());
        }
        require(fixtures.stream().allMatch(level::isLoaded), "load the test chunks first");
        var previous = fixtures.stream().map(level::getBlockState).toList();
        require(previous.stream().allMatch(state -> state.isAir()), "use an empty site for the cauldron and altar");
        var area = new AABB(pos).inflate(2);
        var existing = new HashSet<>(level.getEntities((Entity)null, area, e -> true));
        try {
            level.setBlockAndUpdate(pos.below(2), Blocks.NETHERRACK.defaultBlockState());
            level.setBlockAndUpdate(pos.below(), Blocks.FIRE.defaultBlockState());
            level.setBlockAndUpdate(pos, WitcheryBlocks.ALL.get("cauldron").get().defaultBlockState());
            level.setBlockAndUpdate(altarPos, WitcheryBlocks.ALL.get("altar").get().defaultBlockState());
            var cauldron = (CauldronBlockEntity) level.getBlockEntity(pos);
            var altar = (AltarBlockEntity) level.getBlockEntity(altarPos);

            heat(cauldron, level, pos, 2000);
            require(!drop(level, pos, "minecraft:porkchop") && !cauldron.hasBrew(), "partial pot rejects even a one-item ritual");
            cauldron.drain(cauldron.getWater());
            int itemRecipes = 0;
            // Run every item sequence through the cauldron and compare the actual ejected stack.
            for (var action : Brewing.allActions()) {
                if (!(action instanceof BrewRitual.Action ritual)) continue;
                for (var recipe : ritual.recipes()) {
                    if (recipe.result() == null) continue;
                    itemRecipes++;
                    fill(level, pos, cauldron);
                    for (String id : recipe.needed()) require(drop(level, pos, id), action.key + " refuses prep ingredient " + id);
                    require(drop(level, pos, action.key), "catalyst refused: " + action.key);
                    var mix = cauldron.getBrew().items();
                    require(BrewRitual.pending(mix) == action &&
                            ritual.recipeFor(mix.subList(0, mix.size() - 1)) == recipe, "recipe shadowed: " + action.key + " " + mix);
                    int cost = BrewRitual.powerCost(cauldron.getPower(), 0, 0);
                    altar.chargeForTest(cost);
                    cauldron.refreshRitualPower(level, pos);
                    pulses(level, pos, cauldron, 20);
                    require(cauldron.isFilled() && newDrops(level, area, existing).isEmpty()
                            && altar.getPower() == cost, "waiting does not pay or yield a result: " + mix);
                    pulses(level, pos, cauldron, 1);
                    var product = takeResult(level, area, existing, cauldron);
                    require(ItemStack.matches(product, recipe.result().get()) && altar.getPower() == 0,
                            "actual item stack and unringed cost: " + mix);
                }
            }
            require(itemRecipes == 26, "26 fixed item rituals");
            checkVariants(level, pos, cauldron, altar, area, existing);

            fill(level, pos, cauldron);
            require(drop(level, pos, "witchery:ingredient_mandrakeroot"), "Mutandis first ingredient");
            require(!drop(level, pos, "minecraft:egg"), "incomplete mixture leaves the catalyst unconsumed");
            require(drop(level, pos, "witchery:ingredient_exhaleofthehornedone"), "Mutandis second ingredient");
            require(drop(level, pos, "minecraft:egg"), "Mutandis catalyst");
            cauldron.refreshRitualPower(level, pos);
            pulses(level, pos, cauldron, 21);
            var mutandis = takeResult(level, area, existing, cauldron);
            require(mutandis.is(WitcheryItems.ALL.get("ingredient_mutandis").get()) && mutandis.getCount() == 6,
                    "ritual yields six Mutandis");

            fill(level, pos, cauldron);
            for (String id : List.of("minecraft:nether_wart", "witchery:ingredient_tearofthegoddess",
                    "witchery:ingredient_diamondvapour", "minecraft:diamond", "minecraft:nether_star", "witchery:witchhat")) {
                require(drop(level, pos, id), "Leonard accepts " + id);
            }
            int power = cauldron.getPower();
            altar.chargeForTest(power);
            cauldron.refreshRitualPower(level, pos);
            pulses(level, pos, cauldron, 20);
            requireWaitingForLeonard(level, area, existing, cauldron, altar, power);
            pulses(level, pos, cauldron, 1);
            requireWaitingForLeonard(level, area, existing, cauldron, altar, power);
            pulses(level, pos, cauldron, 1);
            require(!cauldron.isFilled() && altar.getPower() == power
                    && level.getEntities(WitcheryEntities.LEONARD.get(), area, e -> !existing.contains(e)).isEmpty(),
                    "readiness power cannot pay the unringed pulse or summon Leonard");
            fill(level, pos, cauldron);
            for (String id : List.of("minecraft:nether_wart", "witchery:ingredient_tearofthegoddess",
                    "witchery:ingredient_diamondvapour", "minecraft:diamond", "minecraft:nether_star", "witchery:witchhat")) {
                require(drop(level, pos, id), "Leonard retry accepts " + id);
            }
            int cost = BrewRitual.powerCost(power, 0, 0);
            altar.chargeForTest(cost);
            cauldron.refreshRitualPower(level, pos);
            pulses(level, pos, cauldron, 12);
            altar.chargeForTest(power - 1);
            cauldron.refreshRitualPower(level, pos);
            pulses(level, pos, cauldron, 1);
            require(!cauldron.isPowered() && !cauldron.isRitualInProgress(), "loss of readiness resets the wait");
            requireWaitingForLeonard(level, area, existing, cauldron, altar, power - 1);
            altar.chargeForTest(cost);
            cauldron.refreshRitualPower(level, pos);
            pulses(level, pos, cauldron, 20);
            requireWaitingForLeonard(level, area, existing, cauldron, altar, cost);
            pulses(level, pos, cauldron, 1);
            require(!cauldron.isFilled() && altar.getPower() == 0
                    && level.getEntities(WitcheryEntities.LEONARD.get(), area, e -> !existing.contains(e)).size() == 1,
                    "exact unringed cost summons one Leonard and drains the pot");
            require(newDrops(level, area, existing).isEmpty(), "summoning yields no item");
            checkCircleCosts(level, pos, cauldron, altar, small, medium, area, existing);
        } finally {
            newDrops(level, area, existing).forEach(Entity::discard);
            level.getEntities(WitcheryEntities.LEONARD.get(), area, e -> !existing.contains(e)).forEach(Entity::discard);
            for (int i = 0; i < fixtures.size(); i++) level.setBlockAndUpdate(fixtures.get(i), previous.get(i));
        }
    }

    private static void fill(ServerLevel level, BlockPos pos, CauldronBlockEntity cauldron) {
        heat(cauldron, level, pos, 3000);
    }

    private static void heat(CauldronBlockEntity cauldron, ServerLevel level, BlockPos pos, int water) {
        cauldron.fill(water);
        for (int i = 0; i < 100; i++) CauldronBlockEntity.serverTick(level, pos, level.getBlockState(pos), cauldron);
        require(cauldron.isBoiling(), "pot boils over fire");
    }

    private static List<ItemEntity> newDrops(ServerLevel level, AABB area, Set<Entity> existing) {
        return level.getEntitiesOfClass(ItemEntity.class, area, e -> !existing.contains(e));
    }

    private static ItemStack takeResult(ServerLevel level, AABB area, Set<Entity> existing, CauldronBlockEntity cauldron) {
        var drops = newDrops(level, area, existing);
        require(drops.size() == 1 && !cauldron.isFilled(), "one output stack and an empty pot");
        var drop = drops.getFirst();
        var result = drop.getItem();
        drop.discard();
        return result;
    }

    private static void checkVariants(ServerLevel level, BlockPos pos, CauldronBlockEntity cauldron,
            AltarBlockEntity altar, AABB area, Set<Entity> existing) {
        var waterUses = List.of(5, 20, 50, 100);
        var optional = List.of("minecraft:glowstone_dust", "minecraft:blaze_rod", "witchery:ingredient_attunedstonecharged");
        for (int prep = optional.size(); prep >= 0; prep--) {
            for (boolean water : List.of(true, false)) {
                fill(level, pos, cauldron);
                require(drop(level, pos, water ? "minecraft:nether_wart" : "witchery:ingredient_mandrakeroot"), "variant base");
                for (String id : optional.subList(0, prep)) require(drop(level, pos, id), "variant prep " + id);
                require(drop(level, pos, water ? "minecraft:snow_block" : "minecraft:charcoal"), "variant catalyst");
                altar.chargeForTest(BrewRitual.powerCost(cauldron.getPower(), 0, 0));
                cauldron.refreshRitualPower(level, pos);
                pulses(level, pos, cauldron, 21);
                var result = takeResult(level, area, existing, cauldron);
                var expected = water ? new ItemStack(WitcheryItems.ALL.get("brew.water").get()) : BrewFuelItem.create(prep);
                if (water) expected.setDamageValue(100 - waterUses.get(prep));
                require(ItemStack.matches(result, expected), "variant with " + prep + " optional ingredients: " + result);
            }
        }
    }

    private static void requireWaitingForLeonard(ServerLevel level, AABB area, Set<Entity> existing,
            CauldronBlockEntity cauldron, AltarBlockEntity altar, int charge) {
        require(cauldron.isFilled() && altar.getPower() == charge && newDrops(level, area, existing).isEmpty()
                && level.getEntities(WitcheryEntities.LEONARD.get(), area, e -> !existing.contains(e)).isEmpty(),
                "Leonard has not appeared, charge and pot are intact");
    }

    private static List<BlockPos> ring(BlockPos center, char size) {
        var positions = new ArrayList<BlockPos>();
        for (int z = 0; z < CircleConfig.PATTERN.length; z++) {
            String row = CircleConfig.PATTERN[z];
            for (int x = 0; x < row.length(); x++) {
                if (row.charAt(x) == size) positions.add(center.offset(x - 8, 0, z - 8));
            }
        }
        return positions;
    }

    private static void checkCircleCosts(ServerLevel level, BlockPos pos, CauldronBlockEntity cauldron,
            AltarBlockEntity altar, List<BlockPos> small, List<BlockPos> medium, AABB area, Set<Entity> existing) {
        var glyphs = List.of(Blocks.AIR, WitcheryBlocks.ALL.get("circleglyphritual").get(),
                WitcheryBlocks.ALL.get("circleglyphotherwhere").get(), WitcheryBlocks.ALL.get("circleglyphinfernal").get());
        int[] kinds = {0, 1, 2, 3};
        double[] discounts = {0.0, 0.2, 0.0, 0.37};
        for (int smallKind : kinds) {
            for (int mediumKind : kinds) {
                for (var at : small) {
                    level.setBlockAndUpdate(at.below(), Blocks.STONE.defaultBlockState());
                    level.setBlockAndUpdate(at, glyphs.get(smallKind).defaultBlockState());
                }
                for (var at : medium) {
                    level.setBlockAndUpdate(at.below(), Blocks.STONE.defaultBlockState());
                    level.setBlockAndUpdate(at, glyphs.get(mediumKind).defaultBlockState());
                }
                fill(level, pos, cauldron);
                require(drop(level, pos, "minecraft:nether_wart") && drop(level, pos, "minecraft:snow_block"), "circle test brew");
                int threshold = cauldron.getPower();
                int cost = BrewRitual.powerCost(threshold, smallKind, mediumKind);
                require(cost == (int) Math.floor(threshold * (1.4 - discounts[smallKind] - discounts[mediumKind])),
                        "rounded cost with rings " + smallKind + "/" + mediumKind);
                int initial = Math.max(threshold, cost) + 1;
                altar.chargeForTest(initial);
                cauldron.refreshRitualPower(level, pos);
                pulses(level, pos, cauldron, 21);
                require(takeResult(level, area, existing, cauldron).is(WitcheryItems.ALL.get("brew.water").get())
                        && altar.getPower() == initial - cost, "real charge with rings " + smallKind + "/" + mediumKind);
            }
        }
    }

    private static void pulses(ServerLevel level, BlockPos pos, CauldronBlockEntity cauldron, int count) {
        for (int i = 0; i < count; i++) cauldron.ritualPulse(level, pos);
    }
}
