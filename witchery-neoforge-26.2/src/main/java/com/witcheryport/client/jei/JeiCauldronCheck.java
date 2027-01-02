package com.witcheryport.client.jei;

import java.util.List;
import java.util.stream.Stream;

import com.witcheryport.client.jei.JeiCauldronCategory.Entry;
import com.witcheryport.item.BrewFuelItem;
import com.witcheryport.registry.WitcheryItems;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class JeiCauldronCheck {
    private JeiCauldronCheck() {}

    static String run(IJeiRuntime runtime) {
        var manager = runtime.getRecipeManager();
        var type = JeiCauldronCategory.TYPE;
        var category = manager.getRecipeCategory(type);
        var recipes = JeiCauldronCategory.recipes();
        var keys = recipes.stream().map(category::getIdentifier).sorted().toList();
        require(keys.size() == 27 && keys.stream().distinct().count() == 27, "27 distinct cauldron keys");
        require(recipes.stream().filter(entry -> !entry.product().isEmpty()).count() == 26, "26 item results");
        require(manager.createRecipeLookup(type).get().map(category::getIdentifier).sorted().toList().equals(keys),
                "all cauldron cards in the category");

        var focuses = runtime.getJeiHelpers().getFocusFactory();
        Search search = (role, stack, expected) -> {
            var focus = focuses.createFocus(role, VanillaTypes.ITEM_STACK, stack);
            var actual = manager.createRecipeLookup(type).limitFocus(List.of(focus)).get()
                    .map(category::getIdentifier).sorted().toList();
            require(actual.equals(expected.map(category::getIdentifier).sorted().toList()),
                    role + " for " + stack + " damage=" + stack.getDamageValue() + ": " + actual);
        };
        var station = JeiCauldronCategory.station();
        require(ItemStack.listMatches(manager.createCraftingStationLookup(type).getItemStack().toList(), List.of(station)),
                "cauldron crafting station");
        search.verify(RecipeIngredientRole.CRAFTING_STATION, station, recipes.stream());
        var noFocus = focuses.createFocusGroup(List.of());
        for (var entry : recipes) {
            var card = manager.createRecipeLayoutDrawable(category, entry, noFocus)
                    .orElseThrow(() -> new IllegalStateException("missing card " + category.getIdentifier(entry)));
            var slots = card.getRecipeSlotsView();
            var inputs = entry.sequence().stream().map(JeiCauldronCheck::item).toList();
            require(ItemStack.listMatches(stacks(slots, RecipeIngredientRole.INPUT), inputs)
                    && slots.findSlotByName("ingredient_" + (inputs.size() - 1)).isPresent(), "ordered inputs " + entry.sequence());
            var product = entry.product();
            var result = product.isEmpty() ? List.<ItemStack>of() : List.of(product);
            require(ItemStack.listMatches(stacks(slots, RecipeIngredientRole.OUTPUT), result), "output " + entry.sequence());
            for (String id : entry.sequence()) {
                search.verify(RecipeIngredientRole.INPUT, item(id),
                        recipes.stream().filter(match -> match.sequence().contains(id)));
            }
            if (!product.isEmpty()) {
                search.verify(RecipeIngredientRole.OUTPUT, product, recipes.stream().filter(match ->
                        ItemStack.isSameItemSameComponents(match.product(), product)));
            }
        }

        var mutandis = recipes.stream().filter(entry -> entry.sequence().getLast().equals("minecraft:egg")).findFirst().orElseThrow();
        require(mutandis.sequence().equals(List.of("witchery:ingredient_mandrakeroot", "witchery:ingredient_exhaleofthehornedone", "minecraft:egg"))
                && mutandis.product().is(WitcheryItems.ALL.get("ingredient_mutandis").get()) && mutandis.product().getCount() == 6,
                "Mutandis sequence and yield");
        require(recipes.stream().filter(entry -> entry.sequence().getLast().equals("witchery:chalkritual")).count() == 3,
                "three ritual chalk applications");
        require(recipes.stream().filter(entry -> entry.sequence().getLast().equals("minecraft:charcoal"))
                .map(entry -> BrewFuelItem.tier(entry.product())).sorted().toList().equals(List.of(0, 1, 2, 3)),
                "four fuel levels");
        require(recipes.stream().filter(entry -> entry.sequence().getLast().equals("minecraft:snow_block"))
                .map(entry -> entry.product().getDamageValue()).sorted().toList().equals(List.of(0, 50, 80, 95)),
                "four starting water variants");
        var worn = item("witchery:brew.water");
        worn.setDamageValue(1);
        search.verify(RecipeIngredientRole.OUTPUT, worn, Stream.empty());

        var pork = new ItemStack(Items.COOKED_PORKCHOP);
        search.verify(RecipeIngredientRole.OUTPUT, pork,
                recipes.stream().filter(entry -> entry.sequence().equals(List.of("minecraft:porkchop"))));
        var porkFocus = focuses.createFocus(RecipeIngredientRole.OUTPUT, VanillaTypes.ITEM_STACK, pork);
        require(manager.createRecipeLookup(RecipeTypes.SMELTING).limitFocus(List.of(porkFocus)).get().findAny().isPresent(),
                "cooked pork also has vanilla smelting");
        require(manager.createRecipeLookup(JeiOvenCategory.TYPE).limitFocus(List.of(porkFocus)).get().findAny().isPresent(),
                "cooked pork also has oven recipes");

        var summon = recipes.stream().filter(entry -> entry.recipe().creature() != null).findFirst().orElseThrow();
        require(summon.sequence().equals(List.of("minecraft:nether_wart", "witchery:ingredient_tearofthegoddess",
                "witchery:ingredient_diamondvapour", "minecraft:diamond", "minecraft:nether_star", "witchery:witchhat")),
                "Leonard sequence");
        search.verify(RecipeIngredientRole.OUTPUT, item("witchery:leonard_spawn_egg"), Stream.empty());
        search.verify(RecipeIngredientRole.OUTPUT, new ItemStack(Items.WITHER_SKELETON_SKULL), Stream.empty());
        search.verify(RecipeIngredientRole.INPUT, item("witchery:ingredient_dogtongue"), Stream.empty());
        search.verify(RecipeIngredientRole.INPUT, item("witchery:taglockkit"), Stream.empty());
        return "JEI check cauldron passed (27 layouts, all searches, eight exact variants and summon)";
    }

    private static List<ItemStack> stacks(IRecipeSlotsView slots, RecipeIngredientRole role) {
        return slots.getSlotViews(role).stream().map(slot -> slot.getDisplayedItemStack().orElseThrow()).toList();
    }

    private static ItemStack item(String id) {
        return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(id)));
    }

    private static void require(boolean passed, String message) {
        if (!passed) throw new IllegalStateException(message);
    }

    @FunctionalInterface
    private interface Search {
        void verify(RecipeIngredientRole role, ItemStack stack, Stream<Entry> expected);
    }
}
