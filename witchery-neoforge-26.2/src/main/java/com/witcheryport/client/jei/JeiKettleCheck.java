package com.witcheryport.client.jei;

import java.util.List;
import java.util.stream.Stream;

import com.witcheryport.Witchery;
import com.witcheryport.block.BrambleBlock;
import com.witcheryport.brewing.KettleRecipes;
import com.witcheryport.brewing.KettleRecipes.Recipe;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryItems;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.BlockItemStateProperties;

final class JeiKettleCheck {
    private JeiKettleCheck() {}

    static String run(IJeiRuntime runtime) {
        var manager = runtime.getRecipeManager();
        var type = manager.getRecipeType(Identifier.fromNamespaceAndPath(Witchery.MODID, "kettle"), Recipe.class)
                .orElseThrow(() -> new IllegalStateException("missing kettle category"));
        var category = manager.getRecipeCategory(type);
        var recipes = KettleRecipes.all();
        var keys = recipes.stream().map(category::getIdentifier).toList();
        require(keys.size() == 37 && keys.stream().distinct().count() == 37, "37 distinct kettle keys");
        require(recipes.stream().filter(Recipe::inBook).count() == 33, "33 public recipes");
        var station = new ItemStack(WitcheryBlocks.ALL.get("kettle").get());
        require(ItemStack.listMatches(manager.createCraftingStationLookup(type).getItemStack().toList(), List.of(station)),
                "kettle crafting station");
        var focuses = runtime.getJeiHelpers().getFocusFactory();
        Search search = (role, stack, expected) -> {
            var focus = focuses.createFocus(role, VanillaTypes.ITEM_STACK, stack);
            var actual = manager.createRecipeLookup(type).limitFocus(List.of(focus)).get()
                    .map(category::getIdentifier).sorted().toList();
            require(actual.equals(expected.map(category::getIdentifier).sorted().toList()),
                    role + " for " + stack.getHoverName().getString() + ": " + actual);
        };
        search.verify(RecipeIngredientRole.CRAFTING_STATION, station, recipes.stream());
        var noFocus = focuses.createFocusGroup(List.of());
        for (var recipe : recipes) {
            var layout = manager.createRecipeLayoutDrawable(category, recipe, noFocus)
                    .orElseThrow(() -> new IllegalStateException("missing layout " + category.getIdentifier(recipe)));
            var slots = layout.getRecipeSlotsView();
            var inputs = recipe.inputs().stream().map(KettleRecipes.Input::displayStack).toList();
            var actualInputs = slots.getSlotViews(RecipeIngredientRole.INPUT).stream()
                    .map(slot -> slot.getDisplayedItemStack().orElseThrow()).toList();
            require(actualInputs.size() == 6 && ItemStack.listMatches(actualInputs, inputs),
                    "six inputs in " + category.getIdentifier(recipe));
            var actualOutputs = slots.getSlotViews(RecipeIngredientRole.OUTPUT).stream()
                    .map(slot -> slot.getDisplayedItemStack().orElseThrow()).toList();
            require(ItemStack.listMatches(actualOutputs, List.of(recipe.createOutput())), "base output for " + recipe.output());
            for (var input : inputs) verifyInput(search, recipes, input);
            search.verify(RecipeIngredientRole.OUTPUT, recipe.createOutput(),
                    recipes.stream().filter(entry -> entry.output() == recipe.output()));
        }
        var base = item("ingredient_infusionbase");
        require(recipes.stream().filter(recipe -> recipe.output() == base.getItem()).map(Recipe::outputCount).sorted().toList()
                .equals(List.of(1, 2)), "one base or two");
        var revealing = recipe(recipes, "ingredient_brewrevealing");
        require(revealing.inputs().stream().filter(input -> input.item() == Items.SPIDER_EYE).count() == 2, "two spider eyes");
        var night = PotionContents.createItemStack(Items.POTION, Potions.NIGHT_VISION);
        var longNight = PotionContents.createItemStack(Items.POTION, Potions.LONG_NIGHT_VISION);
        search.verify(RecipeIngredientRole.INPUT, night, Stream.of(revealing));
        search.verify(RecipeIngredientRole.INPUT, longNight, Stream.of(recipe(recipes, "ingredient_happenstanceoil")));
        search.verify(RecipeIngredientRole.INPUT, PotionContents.createItemStack(Items.POTION, Potions.WATER), Stream.empty());
        var legacyBramble = item("bramble");
        var teleportingBramble = legacyBramble.copy();
        teleportingBramble.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY.with(BrambleBlock.WILD, false));
        verifyInput(search, recipes, legacyBramble);
        search.verify(RecipeIngredientRole.INPUT, teleportingBramble, Stream.empty());
        return "JEI check kettle passed (37 layouts, all searches, exact potions and bramble)";
    }

    private static void verifyInput(Search search, List<Recipe> recipes, ItemStack stack) {
        search.verify(RecipeIngredientRole.INPUT, stack,
                recipes.stream().filter(recipe -> recipe.inputs().stream().anyMatch(input -> input.matches(stack))));
    }

    private static Recipe recipe(List<Recipe> recipes, String id) {
        return recipes.stream().filter(recipe -> item(id).is(recipe.output())).findFirst().orElseThrow();
    }

    private static ItemStack item(String id) { return new ItemStack(WitcheryItems.ALL.get(id).get()); }

    private static void require(boolean passed, String message) {
        if (!passed) throw new IllegalStateException(message);
    }

    @FunctionalInterface
    private interface Search {
        void verify(RecipeIngredientRole role, ItemStack stack, Stream<Recipe> expected);
    }
}
