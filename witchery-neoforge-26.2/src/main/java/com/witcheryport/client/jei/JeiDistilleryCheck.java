package com.witcheryport.client.jei;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import com.witcheryport.brewing.DistilleryRecipes;
import com.witcheryport.brewing.DistilleryRecipes.Recipe;
import com.witcheryport.registry.WitcheryItems;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class JeiDistilleryCheck {
    private JeiDistilleryCheck() {}

    static String run(IJeiRuntime runtime) {
        var manager = runtime.getRecipeManager();
        var category = manager.getRecipeCategory(JeiDistilleryCategory.TYPE);
        var expected = DistilleryRecipes.all();
        var all = keys(expected.stream());
        require(all.size() == 9 && all.stream().distinct().count() == 9, "nine distinct recipes");
        var actual = manager.createRecipeLookup(JeiDistilleryCategory.TYPE).get().toList();
        require(keys(actual.stream()).equals(all), "full category");

        var station = JeiDistilleryCategory.station();
        var stations = manager.createCraftingStationLookup(JeiDistilleryCategory.TYPE).getItemStack().toList();
        require(ItemStack.listMatches(stations, List.of(station)), "distillery crafting station");
        verifySearch(runtime, RecipeIngredientRole.CRAFTING_STATION, station, all);

        var jarItem = WitcheryItems.ALL.get("ingredient_clayjar").get();
        Map<Item, List<Identifier>> uses = new HashMap<>();
        Map<Item, List<Identifier>> products = new HashMap<>();
        var noFocus = runtime.getJeiHelpers().getFocusFactory().createFocusGroup(List.of());
        for (var entry : expected) {
            var recipe = actual.stream().filter(found -> entry.key().equals(found.key())).findFirst().orElseThrow();
            var slots = manager.createRecipeLayoutDrawable(category, recipe, noFocus)
                    .orElseThrow(() -> new IllegalStateException("no layout for " + entry.key())).getRecipeSlotsView();
            var first = entry.input1() == null ? ItemStack.EMPTY : new ItemStack(entry.input1());
            var second = entry.input2() == null ? ItemStack.EMPTY : new ItemStack(entry.input2());
            var jars = new ItemStack(jarItem, entry.jars());
            verifySlot(slots, "input_0", RecipeIngredientRole.INPUT, first);
            verifySlot(slots, "input_1", RecipeIngredientRole.INPUT, second);
            verifySlot(slots, "jars", RecipeIngredientRole.INPUT, jars);
            verifyOutputs(slots, entry.outputs());
            addSearchKeys(uses, Stream.of(first, second, jars), entry.key());
            addSearchKeys(products, entry.outputs().stream(), entry.key());
            require(DistilleryRecipes.getResult(first, second, jars) == entry
                    && DistilleryRecipes.getResult(second, first, jars) == entry, "reversed inputs for " + entry.key());
        }

        uses.forEach((item, ids) -> verifySearch(runtime, RecipeIngredientRole.INPUT, new ItemStack(item), ids));
        products.forEach((item, ids) -> verifySearch(runtime, RecipeIngredientRole.OUTPUT, new ItemStack(item), ids));
        verifySearch(runtime, RecipeIngredientRole.INPUT, new ItemStack(Items.COBBLESTONE), List.of());
        verifySearch(runtime, RecipeIngredientRole.OUTPUT, new ItemStack(Items.COBBLESTONE), List.of());
        var pearl = expected.stream().filter(recipe -> recipe.input1() == Items.ENDER_PEARL).findFirst().orElseThrow();
        var dew = product("ingredient_enderdew");
        var whiff = product("ingredient_whiffofmagic");
        require(pearl.input2() == null && pearl.jars() == 6 && ItemStack.listMatches(pearl.outputs(), List.of(
                dew.copyWithCount(2), dew.copyWithCount(2), dew, whiff)), "ender pearl batch");
        var diamond = expected.stream().filter(recipe -> recipe.input1() == Items.DIAMOND).findFirst().orElseThrow();
        var vapour = product("ingredient_diamondvapour");
        require(diamond.input2() == product("ingredient_oilofvitriol").getItem() && diamond.jars() == 3
                && ItemStack.listMatches(diamond.outputs(), List.of(
                        vapour, vapour.copy(), product("ingredient_odourofpurity"), ItemStack.EMPTY)), "diamond batch");
        require(expected.stream().anyMatch(recipe -> recipe.jars() == 1), "one-jar batch");
        String power = JeiDistilleryCategory.powerLabel().getString();
        require(power.contains("0.6") && power.contains("480"), "altar demand");
        return "JEI check distillery passed: " + all.size() + " batches, " + uses.size()
                + " input and " + products.size() + " output queries, " + power;
    }

    private static ItemStack product(String id) {
        return new ItemStack(WitcheryItems.ALL.get(id).get());
    }

    private static void verifyOutputs(IRecipeSlotsView slots, List<ItemStack> outputs) {
        for (int slot = 0; slot < DistilleryRecipes.OUTPUT_SLOTS; slot++) {
            verifySlot(slots, "output_" + slot, RecipeIngredientRole.OUTPUT, outputs.get(slot));
        }
    }

    private static void addSearchKeys(Map<Item, List<Identifier>> search, Stream<ItemStack> stacks, Identifier key) {
        stacks.filter(stack -> !stack.isEmpty()).map(ItemStack::getItem).distinct()
                .forEach(item -> search.computeIfAbsent(item, ignored -> new ArrayList<>()).add(key));
    }

    private static void verifySlot(IRecipeSlotsView slots, String name, RecipeIngredientRole role, ItemStack expected) {
        var slot = slots.findSlotByName(name);
        if (expected.isEmpty()) {
            require(slot.isEmpty() || slot.orElseThrow().isEmpty(), "expected an empty " + name);
        } else {
            require(slot.isPresent() && slot.orElseThrow().getRole() == role
                    && ItemStack.listMatches(slot.orElseThrow().getItemStacks().toList(), List.of(expected)), "incorrect " + name);
        }
    }

    private static void verifySearch(IJeiRuntime runtime, RecipeIngredientRole role, ItemStack stack, List<Identifier> expected) {
        var focus = runtime.getJeiHelpers().getFocusFactory().createFocus(role, VanillaTypes.ITEM_STACK, stack);
        var manager = runtime.getRecipeManager();
        var found = manager.createRecipeLookup(JeiDistilleryCategory.TYPE).limitFocus(List.of(focus)).get().toList();
        require(keys(found.stream()).equals(expected.stream().sorted().toList()), role + " lookup for " + stack);
        if (role == RecipeIngredientRole.OUTPUT) {
            var group = runtime.getJeiHelpers().getFocusFactory().createFocusGroup(List.of(focus));
            var category = manager.getRecipeCategory(JeiDistilleryCategory.TYPE);
            for (var recipe : found) {
                var displayed = manager.createRecipeLayoutDrawable(category, recipe, group)
                        .orElseThrow(() -> new IllegalStateException("no output-focused layout for " + recipe.key()));
                verifyOutputs(displayed.getRecipeSlotsView(), recipe.outputs());
            }
        }
    }

    private static List<Identifier> keys(Stream<Recipe> recipes) {
        return recipes.map(Recipe::key).sorted().toList();
    }

    private static void require(boolean passed, String message) {
        if (!passed) throw new IllegalStateException(message);
    }
}
