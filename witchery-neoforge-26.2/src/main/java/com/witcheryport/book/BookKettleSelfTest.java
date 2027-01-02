package com.witcheryport.book;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import com.witcheryport.Witchery;
import com.witcheryport.block.KettleBlock;
import com.witcheryport.block.BrambleBlock;
import com.witcheryport.block.entity.AltarBlockEntity;
import com.witcheryport.block.entity.KettleBlockEntity;
import com.witcheryport.brewing.KettleRecipes;
import com.witcheryport.familiar.Familiar;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryDimensions;
import com.witcheryport.registry.WitcheryItems;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

public final class BookKettleSelfTest {
    private static final BlockPos POT = new BlockPos(440, 240, 440);
    private static final BlockPos ALTAR = POT.east(3);
    private static final List<BlockPos> FIXTURE = List.of(POT, POT.below(), POT.below(2), ALTAR);
    private BookKettleSelfTest() {}

    public static int run(CommandSourceStack source) {
        var home = source.getServer().overworld();
        var spirit = source.getServer().getLevel(WitcheryDimensions.SPIRIT_WORLD);
        if (spirit == null || !ready(home) || !ready(spirit)) {
            source.sendFailure(Component.literal("Books kettle needs loaded empty fixture at 440 240 440 in Overworld and Spirit World"));
            return 0;
        }
        try {
            var reader = new BookOpenSelfTest.Reader(home);
            reader.setItemInHand(InteractionHand.MAIN_HAND, stack("ingredient_bookinfusions"));
            var opened = reader.open(InteractionHand.MAIN_HAND);
            List<GuideBook.Page> entries = opened.pages().stream().filter(p -> !p.results().isEmpty()).toList();
            var publicRecipes = KettleRecipes.all().stream().filter(KettleRecipes.Recipe::inBook).toList();
            require(entries.size() == 33 && entries.size() == publicRecipes.size(), "public recipe count");
            require(opened.pages().size() == entries.size() + 3, "three instruction pages");
            for (var intro : opened.pages().subList(0, 3)) {
                require(BookOpenSelfTest.translated(intro.title()) && BookOpenSelfTest.translated(intro.text()), "translated introduction");
            }
            setup(home);
            setup(spirit);
            for (int i = 0; i < entries.size(); i++) {
                var page = entries.get(i);
                var recipe = publicRecipes.get(i);
                require(page.items().size() == 6 && page.results().size() == 1, "six separate inputs and one output " + page.key());
                require(page.results().getFirst().is(recipe.output()) && page.results().getFirst().getCount() == recipe.outputCount(), "base output " + page.key());
                require(BookOpenSelfTest.translated(page.text()), "translated requirements " + page.key());
                var inputs = new ArrayList<>(page.items());
                Collections.reverse(inputs);
                var level = recipe.dimension().isEmpty() ? home : spirit;
                require(KettleRecipes.getResult(inputs, false, level) == recipe, "reordered shown inputs match " + page.key());
                if (level == spirit) {
                    require(KettleRecipes.getResult(inputs, false, home) == null, "flowing spirit forbidden in Overworld");
                    var wrongWorld = (KettleBlockEntity) home.getBlockEntity(POT);
                    wrongWorld.reset(true);
                    wrongWorld.fillWater();
                    for (var item : inputs) require(wrongWorld.acceptThrownItem(item.copy(), false), "accept in wrong dimension");
                    tick(home, wrongWorld);
                    require(wrongWorld.isRuined() && !wrongWorld.isReady(), "wrong dimension spoils real batch");
                }
                var withoutOne = new ArrayList<>(inputs);
                withoutOne.set(0, ItemStack.EMPTY);
                require(KettleRecipes.getResult(withoutOne, false, level) == null, "missing ingredient " + page.key());
                for (int slot = 0; slot < inputs.size(); slot++) {
                    if (inputs.get(slot).is(Items.POTION)) {
                        var wrong = new ArrayList<>(inputs);
                        wrong.set(slot, PotionContents.createItemStack(Items.POTION, Potions.WATER));
                        require(KettleRecipes.getResult(wrong, false, level) == null, "wrong potion " + page.key());
                    }
                    if (inputs.get(slot).is(WitcheryItems.ALL.get("bramble").get())) {
                        var wrong = new ArrayList<>(inputs);
                        var ender = inputs.get(slot).copy();
                        ender.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY.with(BrambleBlock.WILD, false));
                        wrong.set(slot, ender);
                        require(KettleRecipes.getResult(wrong, false, level) == null, "wrong bramble variant");
                    }
                }
                batch(level, inputs, recipe);
            }
            var hidden = KettleRecipes.all().stream().filter(recipe -> !recipe.inBook()).toList();
            require(hidden.stream().map(recipe -> recipe.createOutput().getItem())
                    .collect(Collectors.toSet()).equals(Set.of(
                            stack("ingredient_brewsolidstone").getItem(), stack("ingredient_brewsolidsand").getItem(),
                            stack("ingredient_brewsolidsandstone").getItem(), stack("ingredient_brewsoliderosion").getItem())),
                    "four hidden recipe outputs");
            for (var recipe : hidden) {
                var inputs = inputs(recipe);
                Collections.reverse(inputs);
                require(KettleRecipes.getResult(inputs, false, home) == recipe, "reordered hidden inputs");
                var incomplete = new ArrayList<>(inputs);
                incomplete.set(5, ItemStack.EMPTY);
                require(KettleRecipes.getResult(incomplete, false, home) == null, "incomplete hidden batch");
                batch(home, inputs, recipe);
            }
            exactInputs(home);
            automate(home);
            bottlingBonuses(home);
            var flowing = entries.stream().filter(p -> p.results().getFirst().is(WitcheryItems.ALL.get("ingredient_brewflowingspirit").get())).findFirst().orElseThrow();
            require(reader.close(opened, flowing.key()) && reader.open(InteractionHand.MAIN_HAND).bookmark().equals(flowing.key()), "bookmark");
            Witchery.LOGGER.info("Books kettle selftest passed (33 public and 4 hidden batches, exact inputs, dimensions, power, familiars and bottling)");
            source.sendSuccess(() -> Component.literal("Books kettle selftest passed"), false);
            return 1;
        } catch (RuntimeException error) {
            Witchery.LOGGER.error("Books kettle selftest failed", error);
            source.sendFailure(Component.literal("Books kettle selftest failed: " + error.getMessage()));
            return 0;
        } finally {
            for (var level : List.of(home, spirit)) {
                if (level.getBlockEntity(POT) instanceof KettleBlockEntity kettle) kettle.clearContent();
                for (var pos : FIXTURE) level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
            }
        }
    }

    private static boolean ready(ServerLevel level) {
        return FIXTURE.stream().allMatch(pos -> level.isLoaded(pos) && level.isEmptyBlock(pos));
    }

    private static void setup(ServerLevel level) {
        level.setBlockAndUpdate(POT.below(2), Blocks.NETHERRACK.defaultBlockState());
        level.setBlockAndUpdate(POT.below(), Blocks.FIRE.defaultBlockState());
        level.setBlockAndUpdate(POT, WitcheryBlocks.ALL.get("kettle").get().defaultBlockState());
        level.setBlockAndUpdate(ALTAR, WitcheryBlocks.ALL.get("altar").get().defaultBlockState());
    }

    private static void batch(ServerLevel level, List<ItemStack> inputs, KettleRecipes.Recipe recipe) {
        var kettle = cook(level, inputs, recipe);
        var effective = KettleRecipes.findRecipeFor(recipe.createOutput());
        var brewer = new BookOpenSelfTest.Reader(level);
        var hit = new BlockHitResult(Vec3.atCenterOf(POT), Direction.UP, POT, false);
        if (effective.familiarType() != Familiar.NONE) {
            require(kettle.acceptThrownItem(new ItemStack(Items.GLASS_BOTTLE), true), "store bottle");
            require(extract(kettle, 1) == 0 && kettle.bottleCount() == 1, "familiar brew blocks automatic extraction");
            for (int type : List.of(Familiar.NONE, Familiar.CAT, Familiar.TOAD, Familiar.OWL)) {
                if (type == effective.familiarType()) continue;
                setFamiliar(brewer, type);
                bottle(level, brewer, hit);
                require(brewer.getMainHandItem().is(Items.GLASS_BOTTLE) && kettle.isReady(), "requires correct active familiar");
            }
            setFamiliar(brewer, effective.familiarType());
        }
        int count = 0;
        while (kettle.isReady()) {
            bottle(level, brewer, hit);
            require(brewer.getMainHandItem().is(recipe.output()), "bottling recipe " + recipe.output());
            count++;
            require(count <= recipe.outputCount(), "too many bottles");
        }
        require(count == recipe.outputCount() && !kettle.isFilled(), "base number of bottle operations");
    }

    private static KettleBlockEntity cook(ServerLevel level, List<ItemStack> inputs, KettleRecipes.Recipe recipe) {
        var kettle = (KettleBlockEntity) level.getBlockEntity(POT);
        var altar = (AltarBlockEntity) level.getBlockEntity(ALTAR);
        kettle.clearContent();
        kettle.reset(true);
        require(kettle.fillWater() && !kettle.fillWater(), "one bucket fills the kettle");
        for (var item : inputs) require(kettle.acceptThrownItem(item.copy(), false), "accept input");
        if (recipe.power() > 0) {
            altar.chargeForTest(recipe.power() - 1);
            tick(level, kettle);
            require(!kettle.isReady() && !kettle.isRuined() && altar.getPower() == recipe.power() - 1, "one missing power " + recipe.output());
        }
        if (altar != null) altar.chargeForTest(recipe.power());
        tick(level, kettle);
        require(kettle.isReady() && ItemStack.matches(kettle.getItem(KettleBlockEntity.RESULT_SLOT), recipe.createOutput())
                && (altar == null || altar.getPower() == 0), "real batch result and power " + recipe.output());
        return kettle;
    }

    private static void bottle(ServerLevel level, BookOpenSelfTest.Reader brewer, BlockHitResult hit) {
        brewer.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GLASS_BOTTLE));
        level.getBlockState(POT).useItemOn(brewer.getMainHandItem(), level, brewer, InteractionHand.MAIN_HAND, hit);
    }

    private static void setFamiliar(BookOpenSelfTest.Reader brewer, int type) {
        brewer.setData(Familiar.BOND.get(), new Familiar.Bond(java.util.Optional.of(java.util.UUID.randomUUID()), type, "Test", 0,
                type != Familiar.NONE));
    }

    private static void exactInputs(ServerLevel level) {
        var revealing = recipe("ingredient_brewrevealing");
        var inputs = inputs(revealing);
        int potion = IntStream.range(0, inputs.size()).filter(i -> inputs.get(i).is(Items.POTION)).findFirst().orElseThrow();
        inputs.set(potion, PotionContents.createItemStack(Items.POTION, Potions.LONG_NIGHT_VISION));
        reject(level, inputs, "extended night vision");
        inputs.set(potion, PotionContents.createItemStack(Items.POTION, Potions.NIGHT_VISION));
        int eye = IntStream.range(0, inputs.size()).filter(i -> inputs.get(i).is(Items.SPIDER_EYE)).findFirst().orElseThrow();
        inputs.set(eye, new ItemStack(Items.FERMENTED_SPIDER_EYE));
        reject(level, inputs, "replaced one of two spider eyes");

        var oil = inputs(recipe("ingredient_happenstanceoil"));
        int extended = IntStream.range(0, oil.size()).filter(i -> oil.get(i).is(Items.POTION)).findFirst().orElseThrow();
        oil.set(extended, PotionContents.createItemStack(Items.POTION, Potions.NIGHT_VISION));
        reject(level, oil, "ordinary night vision in the extended potion recipe");

        var doubling = KettleRecipes.all().stream().filter(recipe -> recipe.output() == stack("ingredient_infusionbase").getItem()
                && recipe.outputCount() == 2).findFirst().orElseThrow();
        var baseInputs = inputs(doubling);
        var wild = stack("bramble").getItem();
        int bramble = IntStream.range(0, baseInputs.size()).filter(i -> baseInputs.get(i).is(wild))
                .findFirst().orElseThrow();
        var teleporting = stack("bramble");
        teleporting.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY.with(BrambleBlock.WILD, false));
        baseInputs.set(bramble, teleporting);
        reject(level, baseInputs, "explicit teleporting bramble");
        baseInputs.set(bramble, stack("bramble"));
        batch(level, baseInputs, doubling);
    }

    private static void reject(ServerLevel level, List<ItemStack> inputs, String label) {
        var kettle = (KettleBlockEntity) level.getBlockEntity(POT);
        kettle.reset(true);
        kettle.fillWater();
        for (var input : inputs) require(kettle.acceptThrownItem(input.copy(), false), "accept invalid batch input");
        tick(level, kettle);
        require(kettle.isRuined() && !kettle.isReady(), "reject " + label);
    }

    private static void automate(ServerLevel level) {
        level.setBlockAndUpdate(ALTAR, Blocks.AIR.defaultBlockState());
        var recipe = recipe("ingredient_brewvines");
        var kettle = cook(level, inputs(recipe), recipe);
        require(extract(kettle, 3) == 0 && kettle.getItem(KettleBlockEntity.RESULT_SLOT).getCount() == 3, "no stored bottles");
        kettle.acceptThrownItem(new ItemStack(Items.GLASS_BOTTLE), true);
        require(extract(kettle, 3) == 1 && kettle.bottleCount() == 0 && kettle.isFilled()
                && kettle.getItem(KettleBlockEntity.RESULT_SLOT).getCount() == 2, "one bottle leaves two portions");
        kettle.acceptThrownItem(new ItemStack(Items.GLASS_BOTTLE, 3), true);
        require(extract(kettle, 3) == 2 && kettle.bottleCount() == 1 && !kettle.isFilled(), "two portions consume two bottles");
    }

    private static int extract(KettleBlockEntity kettle, int amount) {
        var handler = kettle.itemHandler();
        int slot = KettleBlockEntity.RESULT_SLOT;
        ItemResource resource = handler.getResource(slot);
        try (var transaction = Transaction.openRoot()) {
            int extracted = handler.extract(slot, resource, amount, transaction);
            transaction.commit();
            return extracted;
        }
    }

    private static void bottlingBonuses(ServerLevel level) {
        var brewer = new BookOpenSelfTest.Reader(level);
        var vines = recipe("ingredient_brewvines");
        var raising = recipe("ingredient_brewraising");
        brewer.setItemSlot(EquipmentSlot.HEAD, stack("witchhat"));
        require(bonus(brewer, vines, 0.34) == 1 && bonus(brewer, vines, 0.36) == 0, "witch hat chance");
        brewer.setItemSlot(EquipmentSlot.HEAD, stack("babashat"));
        require(bonus(brewer, vines, 0.24, 0.24) == 2 && bonus(brewer, vines, 0.26, 0.24) == 1, "Baba Yaga's independent rolls");
        brewer.setItemSlot(EquipmentSlot.CHEST, stack("witchrobe"));
        require(bonus(brewer, vines, 0.59, 0.26) == 1 && bonus(brewer, raising, 0.59, 0.26) == 0, "matching witch robe");
        brewer.setItemSlot(EquipmentSlot.CHEST, stack("necromancerrobe"));
        require(bonus(brewer, raising, 0.59, 0.26) == 1, "raising uses necromancer robe");
        setFamiliar(brewer, Familiar.TOAD);
        require(bonus(brewer, vines, 0.29, 0.29) == 2, "active toad improves both rolls");
        require(bonus(brewer, recipe("ingredient_brewinfection")) == 0, "zero bonus consumes no random draws");
        for (var base : KettleRecipes.all().stream().filter(recipe -> recipe.output() == stack("ingredient_infusionbase").getItem()).toList()) {
            require(bonus(brewer, KettleRecipes.findRecipeFor(base.createOutput()), 0.29, 0.29) == 2, "both bases use first recipe's bonus");
        }
    }

    private static int bonus(BookOpenSelfTest.Reader brewer, KettleRecipes.Recipe recipe, double... rolls) {
        var random = new LegacyRandomSource(0) {
            private int index;
            @Override public double nextDouble() { return rolls[index++]; }
        };
        return KettleBlock.clothingBonus(random, brewer, recipe);
    }

    private static ArrayList<ItemStack> inputs(KettleRecipes.Recipe recipe) {
        return new ArrayList<>(recipe.inputs().stream().map(KettleRecipes.Input::displayStack).toList());
    }

    private static KettleRecipes.Recipe recipe(String id) { return KettleRecipes.findRecipeFor(stack(id)); }

    private static void tick(ServerLevel level, KettleBlockEntity kettle) {
        for (int i = 0; i < 20; i++) KettleBlockEntity.serverTick(level, POT, kettle.getBlockState(), kettle);
    }

    private static ItemStack stack(String id) { return new ItemStack(WitcheryItems.ALL.get(id).get()); }
    private static void require(boolean passed, String message) { if (!passed) throw new IllegalStateException(message); }
}
