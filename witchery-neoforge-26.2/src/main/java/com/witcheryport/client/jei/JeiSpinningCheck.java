package com.witcheryport.client.jei;

import java.util.List;
import java.util.stream.Stream;

import com.witcheryport.brewing.SpinningRecipes;
import com.witcheryport.brewing.SpinningRecipes.Recipe;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryItems;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class JeiSpinningCheck {
    private JeiSpinningCheck() {}

    static String run(IJeiRuntime runtime) {
        var manager = runtime.getRecipeManager();
        var category = manager.getRecipeCategory(JeiSpinningCategory.TYPE);
        var model = SpinningRecipes.all();
        var expected = keys(category, model.stream());
        var recipes = manager.createRecipeLookup(JeiSpinningCategory.TYPE).get().toList();
        require(expected.size() == 4 && expected.stream().distinct().count() == 4
                && keys(category, recipes.stream()).equals(expected), "four unique spinning batches");
        var station = JeiSpinningCategory.station();
        require(ItemStack.listMatches(manager.createCraftingStationLookup(JeiSpinningCategory.TYPE).getItemStack().toList(),
                List.of(station)), "spinning wheel crafting station");
        verifySearch(runtime, category, RecipeIngredientRole.CRAFTING_STATION, station, model.stream());

        var noFocus = runtime.getJeiHelpers().getFocusFactory().createFocusGroup(List.of());
        for (var entry : model) {
            var recipe = recipes.stream().filter(found -> category.getIdentifier(found).equals(category.getIdentifier(entry)))
                    .findFirst().orElseThrow();
            var layout = manager.createRecipeLayoutDrawable(category, recipe, noFocus)
                    .orElseThrow(() -> new IllegalStateException("missing spinning layout for " + category.getIdentifier(entry)));
            verifyLayout(layout.getRecipeSlotsView(), entry);
        }

        var requiredItems = model.stream().flatMap(recipe -> Stream.concat(Stream.of(recipe.fibre()), recipe.modifiers().stream()))
                .distinct().toList();
        for (var item : requiredItems) {
            var stack = new ItemStack(item);
            verifySearch(runtime, category, RecipeIngredientRole.INPUT, stack,
                    model.stream().filter(recipe -> recipe.usesFibre(stack) || recipe.usesModifier(stack)));
        }
        for (var item : model.stream().map(recipe -> recipe.result().getItem()).distinct().toList()) {
            verifySearch(runtime, category, RecipeIngredientRole.OUTPUT, new ItemStack(item),
                    model.stream().filter(recipe -> recipe.result().is(item)));
        }
        verifySearch(runtime, category, RecipeIngredientRole.INPUT, new ItemStack(Items.COBBLESTONE), Stream.empty());

        var cobweb = model.stream().filter(recipe -> recipe.result().is(Items.COBWEB)).findFirst().orElseThrow();
        require(cobweb.fibre() == Items.STRING && cobweb.fibreCount() == 8 && cobweb.modifiers().isEmpty()
                && cobweb.result().getCount() == 1, "eight strings alone yield one cobweb");
        var goldThread = WitcheryItems.ALL.get("ingredient_goldenthread").get();
        var whiff = WitcheryItems.ALL.get("ingredient_whiffofmagic").get();
        var gold = model.stream().filter(recipe -> recipe.result().is(goldThread)).findFirst().orElseThrow();
        require(gold.fibre() == Items.HAY_BLOCK && gold.fibreCount() == 1 && gold.modifiers().equals(List.of(whiff))
                && gold.result().getCount() == 3, "one hay bale and one Whiff of Magic yield three golden threads");
        var fanciful = silkBatch(model, WitcheryBlocks.ALL.get("somniancotton").get().asItem(),
                "ingredient_odourofpurity", "ingredient_fancifulthread");
        var tormented = silkBatch(model, item("ingredient_disturbedcotton"), "ingredient_reekofmisfortune", "ingredient_tormentedtwine");
        var stringFocus = runtime.getJeiHelpers().getFocusFactory().createFocus(RecipeIngredientRole.INPUT,
                VanillaTypes.ITEM_STACK, new ItemStack(Items.STRING));
        var stringRecipes = manager.createRecipeLookup(JeiSpinningCategory.TYPE).limitFocus(List.of(stringFocus)).get().toList();
        require(keys(category, stringRecipes.stream()).equals(keys(category, Stream.of(cobweb, fanciful, tormented))),
                "ordinary string must find one fibre batch and two modifier batches, once each");
        var stringGroup = runtime.getJeiHelpers().getFocusFactory().createFocusGroup(List.of(stringFocus));
        for (var recipe : stringRecipes) {
            var displayed = manager.createRecipeLayoutDrawable(category, recipe, stringGroup)
                    .orElseThrow(() -> new IllegalStateException("missing string-focused layout for " + category.getIdentifier(recipe)));
            verifyLayout(displayed.getRecipeSlotsView(), recipe);
        }
        String duration = JeiSpinningCategory.durationLabel().getString();
        String power = JeiSpinningCategory.powerLabel().getString();
        require(duration.contains("300") && power.contains("0.6") && power.contains("180"), "spinning time and altar demand");
        return "JEI check spinning passed: " + recipes.size() + " batches, " + requiredItems.size()
                + " input queries, string=" + keys(category, stringRecipes.stream()) + ", " + duration + ", " + power;
    }

    private static Recipe silkBatch(List<Recipe> recipes, Item fibre, String fume, String product) {
        var recipe = recipes.stream().filter(entry -> entry.result().is(item(product))).findFirst().orElseThrow();
        require(recipe.fibre() == fibre && recipe.fibreCount() == 4 && recipe.result().getCount() == 1
                && recipe.modifiers().equals(List.of(Items.STRING, item(fume))), "silk and required modifiers for " + product);
        return recipe;
    }

    private static Item item(String id) {
        return WitcheryItems.ALL.get(id).get();
    }

    private static void verifyLayout(IRecipeSlotsView slots, Recipe recipe) {
        verifySlot(slots, "fibre", RecipeIngredientRole.INPUT, new ItemStack(recipe.fibre(), recipe.fibreCount()));
        for (int i = 0; i < recipe.modifiers().size(); i++) {
            verifySlot(slots, "modifier_" + i, RecipeIngredientRole.INPUT, new ItemStack(recipe.modifiers().get(i)));
        }
        require(slots.getSlotViews(RecipeIngredientRole.INPUT).stream().filter(slot -> !slot.isEmpty()).count()
                == 1 + recipe.modifiers().size(), "spinning input slot count for " + recipe.result());
        verifySlot(slots, "product", RecipeIngredientRole.OUTPUT, recipe.result());
    }

    private static void verifySlot(IRecipeSlotsView slots, String name, RecipeIngredientRole role, ItemStack expected) {
        var slot = slots.findSlotByName(name).orElseThrow(() -> new IllegalStateException("missing spinning slot " + name));
        require(slot.getRole() == role && ItemStack.listMatches(slot.getItemStacks().toList(), List.of(expected)),
                "spinning slot " + name + " for " + expected);
    }

    private static void verifySearch(IJeiRuntime runtime, IRecipeCategory<Recipe> category, RecipeIngredientRole role,
                                     ItemStack stack, Stream<Recipe> expected) {
        var focus = runtime.getJeiHelpers().getFocusFactory().createFocus(role, VanillaTypes.ITEM_STACK, stack);
        var found = runtime.getRecipeManager().createRecipeLookup(JeiSpinningCategory.TYPE).limitFocus(List.of(focus)).get();
        require(keys(category, found).equals(keys(category, expected)), role + " lookup for " + stack);
    }

    private static List<Identifier> keys(IRecipeCategory<Recipe> category, Stream<Recipe> recipes) {
        return recipes.map(category::getIdentifier).sorted().toList();
    }

    private static void require(boolean passed, String message) {
        if (!passed) throw new IllegalStateException(message);
    }
}
