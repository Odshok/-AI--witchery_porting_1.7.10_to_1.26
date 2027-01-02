package com.witcheryport.block.entity;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Config;
import com.witcheryport.Witchery;
import com.witcheryport.book.GuideBook;
import com.witcheryport.brewing.DistilleryRecipes;
import com.witcheryport.brewing.OvenRecipes;
import com.witcheryport.item.BrewFuelItem;
import com.witcheryport.menu.WitchesOvenMenu;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.neoforged.neoforge.common.util.FakePlayer;

public final class BookMachineSelfTest {
    private static final BlockPos OVEN = new BlockPos(420, 240, 420);
    private static final BlockPos DISTILLERY = OVEN.east(4);
    private static final BlockPos ALTAR = OVEN.east(6);
    private static final List<BlockPos> FIXTURE = List.of(OVEN, OVEN.east(), OVEN.west(), OVEN.above(), DISTILLERY, ALTAR);

    private BookMachineSelfTest() {}

    public static int run(CommandSourceStack source) {
        var level = source.getLevel();
        if (!level.isPositionEntityTicking(OVEN) || FIXTURE.stream().anyMatch(pos -> !level.isEmptyBlock(pos))) {
            source.sendFailure(Component.literal("Books machines needs empty sky and a loaded chunk at 420 240 420"));
            return 0;
        }
        var reader = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "MachineBookReader"));
        try {
            verifyOven(level, GuideBook.OVEN.pages(reader));
            verifyDistilling(level, GuideBook.DISTILLING.pages(reader));
            Witchery.LOGGER.info("Books machines selftest passed");
            source.sendSuccess(() -> Component.literal("Books machines selftest passed"), false);
            return 1;
        } catch (RuntimeException error) {
            Witchery.LOGGER.error("Books machines selftest failed", error);
            source.sendFailure(Component.literal("Books machines selftest failed: " + error.getMessage()));
            return 0;
        } finally {
            if (level.getBlockEntity(OVEN) instanceof WitchesOvenBlockEntity oven) oven.clearContent();
            if (level.getBlockEntity(DISTILLERY) instanceof DistilleryBlockEntity distillery) distillery.clearContent();
            for (BlockPos pos : FIXTURE) {
                level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            }
        }
    }

    private static void verifyOven(ServerLevel level, List<GuideBook.Page> pages) {
        verifyOvenFuel(level);
        require(OvenRecipes.bakeResult(level, new ItemStack(Items.OAK_LOG)).is(Items.CHARCOAL),
                "oven turns oak logs into charcoal");
        verifyRejectedSmelting(level, item("ingredient_clayjarsoft"), item("ingredient_clayjar"));
        verifyRejectedSmelting(level, block("bloodedwool").asItem(), item("ingredient_darkcloth"));
        verifyRejectedSmelting(level, item("ingredient_goldenthread"), Items.GOLD_NUGGET);
        require(pages.size() == 10, "three instructions and seven oven batches");
        boolean enhancedFilter = Config.DOUBLE_FUME_FILTER_CHANCE.get();
        require(pages.get(2).text().getString().contains("25%")
                && pages.get(2).text().getString().contains(enhancedFilter ? "80%" : "30%"),
                "funnel page displays both side bonuses");
        for (var entry : pages.subList(3, pages.size())) {
            require(entry.text().getString().contains("30%"), "oven batch displays the base chance");
            ovenBatch(level, entry, true, 0.30, 180, true);
        }
        var oak = pages.stream().filter(page -> page.items().getFirst().is(Items.OAK_SAPLING)).findFirst().orElseThrow();
        require(oak.results().get(0).is(item("ingredient_ashwood")) && oak.results().get(1).is(item("ingredient_exhaleofthehornedone")),
                "oak page lists wood ash and Exhale of the Horned One");
        ovenBatch(level, oak, false, 0, 180, false);
        ovenBatch(level, oak, true, 0.31, 180, false);
        ovenBatch(level, oak, true, 0, 180, false, new ItemStack(OvenRecipes.fume(new ItemStack(Items.BIRCH_SAPLING))));
        ItemStack full = oak.results().get(1);
        ovenBatch(level, oak, true, 0, 180, false, full.copyWithCount(full.getMaxStackSize()));
        funnel(level, OVEN.east(), "fumefunnel", Direction.NORTH);
        ovenBatch(level, oak, true, 0.54, 160, true);
        ovenBatch(level, oak, true, 0.575, 160, false);
        funnel(level, OVEN.east(), "filteredfumefunnel", Direction.NORTH);
        ovenBatch(level, oak, true, 0.575, 160, true);
        ovenBatch(level, oak, true, 0.99, 160, enhancedFilter);
        funnel(level, OVEN.west(), "fumefunnel", Direction.NORTH);
        ovenBatch(level, oak, true, 0.845, 140, true);
        ovenBatch(level, oak, true, 0.99, 140, enhancedFilter);
        level.setBlockAndUpdate(OVEN.west(), Blocks.AIR.defaultBlockState());
        funnel(level, OVEN.east(), "filteredfumefunnel", Direction.SOUTH);
        ovenBatch(level, oak, true, 0.40, 180, false);
        level.setBlockAndUpdate(OVEN.east(), Blocks.AIR.defaultBlockState());
        funnel(level, OVEN.above(), "filteredfumefunnel", Direction.NORTH);
        ovenBatch(level, oak, true, 0.40, 160, false);
        funnel(level, OVEN.east(), "filteredfumefunnel", Direction.NORTH);
        funnel(level, OVEN.west(), "filteredfumefunnel", Direction.NORTH);
        ovenBatch(level, oak, true, 0.89, 120, true);
        ovenBatch(level, oak, true, 0.91, 120, enhancedFilter);
    }

    private static void ovenBatch(ServerLevel level, GuideBook.Page entry, boolean jar, double roll, int time, boolean fume) {
        ovenBatch(level, entry, jar, roll, time, fume, ItemStack.EMPTY);
    }

    private static void ovenBatch(ServerLevel level, GuideBook.Page entry, boolean jar, double roll,
                                  int time, boolean fume, ItemStack existingFume) {
        level.setBlockAndUpdate(OVEN, block("witchesovenidle").defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH));
        var oven = (WitchesOvenBlockEntity) level.getBlockEntity(OVEN);
        oven.setItem(WitchesOvenBlockEntity.SLOT_INPUT, entry.items().getFirst());
        oven.setItem(WitchesOvenBlockEntity.SLOT_FUEL, new ItemStack(Items.COAL));
        oven.setItem(WitchesOvenBlockEntity.SLOT_BY_PRODUCT, existingFume.copy());
        if (jar) oven.setItem(WitchesOvenBlockEntity.SLOT_JARS, entry.items().get(1));
        var random = new LegacyRandomSource(0) {
            @Override
            public double nextDouble() {
                require(jar, "no fume roll without a jar");
                return roll;
            }
        };
        for (int tick = 1; tick < time; tick++) {
            WitchesOvenBlockEntity.serverTick(level, OVEN, oven.getBlockState(), oven, random);
        }
        require(oven.getItem(WitchesOvenBlockEntity.SLOT_PRODUCT).isEmpty(), "oven finished early at " + entry.key());
        WitchesOvenBlockEntity.serverTick(level, OVEN, oven.getBlockState(), oven, random);
        var outputs = entry.results();
        require(ItemStack.matches(oven.getItem(WitchesOvenBlockEntity.SLOT_PRODUCT), outputs.getFirst()),
                "oven primary product differs from " + entry.key());
        require(ItemStack.matches(oven.getItem(WitchesOvenBlockEntity.SLOT_BY_PRODUCT), fume ? outputs.get(1) : existingFume),
                "oven fume differs from " + entry.key() + " at roll " + roll);
        require(oven.getItem(WitchesOvenBlockEntity.SLOT_INPUT).isEmpty()
                && oven.getItem(WitchesOvenBlockEntity.SLOT_JARS).getCount() == (jar && !fume ? 1 : 0), "oven used the wrong inputs");
        oven.clearContent();
        level.setBlockAndUpdate(OVEN, Blocks.AIR.defaultBlockState());
    }

    private static void verifyOvenFuel(ServerLevel level) {
        verifyFuel(level, new ItemStack(Items.COAL), 1600, ItemStack.EMPTY);
        verifyFuel(level, new ItemStack(Items.LAVA_BUCKET), 20000, new ItemStack(Items.BUCKET));
        verifyFuel(level, new ItemStack(Items.COBBLESTONE), 0, new ItemStack(Items.COBBLESTONE));
        int[] burnTimes = {2400, 5000, 10000, 50000};
        for (int tier = 0; tier < burnTimes.length; tier++) {
            verifyFuel(level, BrewFuelItem.create(tier), burnTimes[tier], ItemStack.EMPTY);
        }
    }

    private static void verifyRejectedSmelting(ServerLevel level, Item input, Item product) {
        var single = new SingleRecipeInput(new ItemStack(input));
        var ordinary = OvenRecipes.smeltingRecipe(level, single).orElseThrow().value().assemble(single);
        require(ordinary.is(product), "ordinary smelting of " + input);
        require(OvenRecipes.bakeResult(level, single.item()).isEmpty(), "oven rejects " + input);
    }

    private static void verifyFuel(ServerLevel level, ItemStack fuel, int duration, ItemStack remainder) {
        level.setBlockAndUpdate(OVEN, block("witchesovenidle").defaultBlockState());
        var oven = (WitchesOvenBlockEntity) level.getBlockEntity(OVEN);
        var reader = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "OvenFuelReader"));
        var menu = (WitchesOvenMenu) oven.createMenu(0, reader.getInventory(), reader);
        int fuelSlot = WitchesOvenBlockEntity.SLOT_FUEL;
        require(menu.getSlot(fuelSlot).mayPlace(fuel) == (duration > 0), "oven fuel slot for " + fuel);
        oven.setItem(fuelSlot, fuel.copy());
        oven.setItem(WitchesOvenBlockEntity.SLOT_INPUT, new ItemStack(Items.POTATO));
        WitchesOvenBlockEntity.serverTick(level, OVEN, oven.getBlockState(), oven);
        require(menu.getBurnTime() == duration && ItemStack.matches(oven.getItem(fuelSlot), remainder),
                "oven burn duration and remainder for " + fuel);
        oven.clearContent();
        level.setBlockAndUpdate(OVEN, Blocks.AIR.defaultBlockState());
    }

    private static void verifyDistilling(ServerLevel level, List<GuideBook.Page> pages) {
        require(pages.size() == 10, "intro and nine distillery batches");
        String intro = pages.getFirst().text().getString();
        require(intro.contains("800") && intro.contains("0.6"), "distilling intro displays time and altar demand");
        require(intro.contains(Config.DOUBLE_FUME_FILTER_CHANCE.get() ? "80%" : "30%"),
                "distilling intro displays the current filter bonus for obtaining fumes");
        level.setBlockAndUpdate(DISTILLERY, block("distilleryidle").defaultBlockState());
        var distillery = (DistilleryBlockEntity) level.getBlockEntity(DISTILLERY);
        level.setBlockAndUpdate(ALTAR, block("altar").defaultBlockState());
        var altar = (AltarBlockEntity) level.getBlockEntity(ALTAR);
        for (var entry : pages.subList(1, pages.size())) {
            require(entry.text().getContents() instanceof TranslatableContents text && Language.getInstance().has(text.getKey()),
                    "distilling batch text must translate");
            var displayed = entry.items();
            var jars = displayed.getLast();
            require(DistilleryBlockEntity.isClayJar(jars) && entry.text().getString().contains(String.valueOf(jars.getCount())),
                    "distilling page must specify its jars");
            var inputs = displayed.subList(0, displayed.size() - 1);
            require(inputs.size() == 1 || inputs.size() == 2, "distilling page must specify all input items");
            if (inputs.getFirst().is(Items.ENDER_PEARL)) {
                require(inputs.size() == 1 && jars.getCount() == 6 && entry.results().size() == 4
                        && entry.results().stream().mapToInt(ItemStack::getCount).sum() == 6, "ender pearl page and quantities");
            }

            ItemStack first = inputs.getFirst();
            ItemStack second = inputs.size() == 2 ? inputs.getLast() : ItemStack.EMPTY;
            var recipe = DistilleryRecipes.getResult(first, second, jars);
            require(recipe != null && DistilleryRecipes.getResult(second, first, jars) == recipe,
                    "both ingredient orders must select the same batch for " + entry.key());
            ItemStack missingJar = jars.copyWithCount(jars.getCount() - 1);
            distillery.setItem(0, second.copy());
            distillery.setItem(1, first.copy());
            distillery.setItem(DistilleryBlockEntity.SLOT_JARS, missingJar.copy());
            altar.chargeForTest(800);
            ticks(level, distillery, 800);
            require(altar.getPower() == 800 && products(distillery).isEmpty(), "one missing jar must stop " + entry.key());
            requireDistilleryInputs(distillery, second, first, missingJar);

            distillery.setItem(DistilleryBlockEntity.SLOT_JARS, jars.copy());
            altar.chargeForTest(0);
            ticks(level, distillery, 800);
            require(products(distillery).isEmpty(), "insufficient altar power must stop " + entry.key());
            requireDistilleryInputs(distillery, second, first, jars);

            altar.chargeForTest(800);
            ticks(level, distillery, 400);
            float remainingPower = altar.getPower();
            require(Math.abs(remainingPower - 560) < 0.1, "half a batch uses 240 altar power");
            altar.chargeForTest(0);
            ticks(level, distillery, 20);
            require(products(distillery).isEmpty(), "interrupted distilling produced items");
            requireDistilleryInputs(distillery, second, first, jars);
            altar.chargeForTest(remainingPower);
            ticks(level, distillery, 399);
            require(products(distillery).isEmpty(), "distilling finished early at " + entry.key());
            ticks(level, distillery, 1);
            require(stacksMatch(products(distillery), entry.results()), "distilled products differ from " + entry.key());
            requireDistilleryOutputs(distillery, recipe.outputs());
            require(distillery.getItem(0).isEmpty() && distillery.getItem(1).isEmpty()
                    && distillery.getItem(DistilleryBlockEntity.SLOT_JARS).isEmpty(), "distillery used the wrong inputs");
            require(Math.abs(altar.getPower() - 320) < 0.1, "distilling used the wrong amount of altar power");
            distillery.clearContent();
        }
        verifyDistilleryCapacity(level, distillery, altar);
    }

    private static void verifyDistilleryCapacity(ServerLevel level, DistilleryBlockEntity distillery, AltarBlockEntity altar) {
        ItemStack pearl = new ItemStack(Items.ENDER_PEARL);
        ItemStack jars = new ItemStack(item("ingredient_clayjar"), 6);
        ItemStack dew = new ItemStack(item("ingredient_enderdew"));
        ItemStack blocker = new ItemStack(Items.COBBLESTONE);
        int first = DistilleryBlockEntity.FIRST_OUTPUT;
        int last = first + DistilleryRecipes.OUTPUT_SLOTS - 1;
        int batchTime = DistilleryBlockEntity.COOK_TIME;
        distillery.setItem(0, pearl.copy());
        distillery.setItem(DistilleryBlockEntity.SLOT_JARS, jars.copy());
        altar.chargeForTest(800);

        distillery.setItem(last, blocker.copy());
        ticks(level, distillery, batchTime);
        requireDistilleryInputs(distillery, pearl, ItemStack.EMPTY, jars);
        requireDistilleryOutputs(distillery, List.of(ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, blocker));
        require(altar.getPower() == 800, "wrong item in the last output must prevent all altar use");

        distillery.setItem(last, ItemStack.EMPTY);
        ItemStack almostFull = dew.copyWithCount(dew.getMaxStackSize() - 1);
        distillery.setItem(first + 1, almostFull.copy());
        ticks(level, distillery, batchTime);
        requireDistilleryInputs(distillery, pearl, ItemStack.EMPTY, jars);
        requireDistilleryOutputs(distillery, List.of(ItemStack.EMPTY, almostFull, ItemStack.EMPTY, ItemStack.EMPTY));
        require(altar.getPower() == 800, "insufficient space in a matching output must prevent all altar use");

        ItemStack exactFit = dew.copyWithCount(dew.getMaxStackSize() - 2);
        distillery.setItem(first + 1, exactFit.copy());
        ticks(level, distillery, batchTime - 1);
        requireDistilleryInputs(distillery, pearl, ItemStack.EMPTY, jars);
        requireDistilleryOutputs(distillery, List.of(ItemStack.EMPTY, exactFit, ItemStack.EMPTY, ItemStack.EMPTY));
        ticks(level, distillery, 1);
        requireDistilleryInputs(distillery, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY);
        var result = List.of(dew.copyWithCount(2), dew.copyWithCount(dew.getMaxStackSize()), dew,
                new ItemStack(item("ingredient_whiffofmagic")));
        requireDistilleryOutputs(distillery, result);
        ticks(level, distillery, batchTime);
        requireDistilleryOutputs(distillery, result);
        require(Math.abs(altar.getPower() - 320) < 0.1, "released outputs must yield and charge exactly one batch");
    }

    private static void requireDistilleryOutputs(DistilleryBlockEntity distillery, List<ItemStack> expected) {
        for (int slot = 0; slot < DistilleryRecipes.OUTPUT_SLOTS; slot++) {
            ItemStack actual = distillery.getItem(DistilleryBlockEntity.FIRST_OUTPUT + slot);
            require(ItemStack.matches(actual, expected.get(slot)),
                    "distillery output " + (slot + 1) + " expected " + expected.get(slot) + ", got " + actual);
        }
    }

    private static void requireDistilleryInputs(DistilleryBlockEntity distillery, ItemStack first, ItemStack second, ItemStack jars) {
        require(ItemStack.matches(distillery.getItem(0), first) && ItemStack.matches(distillery.getItem(1), second)
                && ItemStack.matches(distillery.getItem(DistilleryBlockEntity.SLOT_JARS), jars),
                "distillery consumed inputs before finishing");
    }

    private static List<ItemStack> products(DistilleryBlockEntity distillery) {
        var actual = new ArrayList<ItemStack>();
        for (int i = DistilleryBlockEntity.FIRST_OUTPUT; i < distillery.getContainerSize(); i++) {
            var stack = distillery.getItem(i);
            if (!stack.isEmpty()) actual.add(stack);
        }
        return actual;
    }

    private static boolean stacksMatch(List<ItemStack> a, List<ItemStack> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            if (!ItemStack.matches(a.get(i), b.get(i))) return false;
        }
        return true;
    }

    private static void ticks(ServerLevel level, DistilleryBlockEntity distillery, int ticks) {
        for (int i = 0; i < ticks; i++) {
            DistilleryBlockEntity.serverTick(level, DISTILLERY, distillery.getBlockState(), distillery);
        }
    }

    private static void funnel(ServerLevel level, BlockPos pos, String id, Direction facing) {
        level.setBlockAndUpdate(pos, block(id).defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, facing));
    }

    private static net.minecraft.world.level.block.Block block(String id) {
        return WitcheryBlocks.ALL.get(id).get();
    }

    private static Item item(String id) {
        return WitcheryItems.ALL.get(id).get();
    }

    private static void require(boolean passed, String message) {
        if (!passed) {
            throw new IllegalStateException(message);
        }
    }
}
