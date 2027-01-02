package com.witcheryport.client.jei;

import java.util.List;

import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryBlocks;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.ingredient.IRecipeSlotView;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class JeiBaseCheck {
    static final Identifier OVEN_RECIPE =
            Identifier.fromNamespaceAndPath(Witchery.MODID, "craft_witchesovenidle_1");
    private static final List<List<String>> OVEN_INPUTS = List.of(
            List.of("minecraft:iron_bars x1"),
            List.of("minecraft:iron_ingot x1"),
            List.of("minecraft:iron_ingot x1"),
            List.of("minecraft:iron_ingot x1"),
            List.of("minecraft:iron_ingot x1"),
            List.of("minecraft:iron_bars x1"),
            List.of("minecraft:iron_ingot x1"));
    private static final List<List<String>> OVEN_OUTPUT = List.of(List.of("witchery:witchesovenidle x1"));

    private JeiBaseCheck() {}

    static void run(IJeiRuntime runtime) {
        verify(runtime, ovenFocus(runtime), 1);
        verify(runtime, focus(runtime, RecipeIngredientRole.INPUT, new ItemStack(Items.IRON_BARS)), 1);
        verify(runtime, focus(runtime, RecipeIngredientRole.INPUT, new ItemStack(Items.IRON_NUGGET)), 0);
    }

    static IFocus<ItemStack> ovenFocus(IJeiRuntime runtime) {
        return focus(runtime, RecipeIngredientRole.OUTPUT, new ItemStack(WitcheryBlocks.ALL.get("witchesovenidle").get()));
    }

    private static IFocus<ItemStack> focus(IJeiRuntime runtime, RecipeIngredientRole role, ItemStack stack) {
        return runtime.getJeiHelpers().getFocusFactory().createFocus(role, VanillaTypes.ITEM_STACK, stack);
    }

    private static void verify(IJeiRuntime runtime, IFocus<ItemStack> focus, int expectedCount) {
        var manager = runtime.getRecipeManager();
        var category = manager.getRecipeCategory(RecipeTypes.CRAFTING);
        if (!category.getRecipeType().equals(RecipeTypes.CRAFTING)) {
            throw new IllegalStateException("Expected crafting category, received " + category.getRecipeType());
        }

        var matches = manager.createRecipeLookup(RecipeTypes.CRAFTING).limitFocus(List.of(focus)).get().toList();
        var ovenMatches = matches.stream().filter(recipe -> recipe.id().identifier().equals(OVEN_RECIPE)).toList();
        String query = focus.getRole() + " " + describe(focus.getTypedValue().getIngredient());
        var keys = matches.stream().map(recipe -> recipe.id().identifier()).sorted().toList();
        if (ovenMatches.size() != expectedCount) {
            throw new IllegalStateException(query + " expected " + expectedCount + " x " + OVEN_RECIPE
                    + " in crafting, received " + keys);
        }

        for (var recipe : ovenMatches) {
            var group = runtime.getJeiHelpers().getFocusFactory().createFocusGroup(List.of(focus));
            var layout = manager.createRecipeLayoutDrawable(category, recipe, group)
                    .orElseThrow(() -> new IllegalStateException(query + " returned no layout for " + OVEN_RECIPE));
            var slots = layout.getRecipeSlotsView();
            verifySlots(query, RecipeIngredientRole.INPUT, OVEN_INPUTS, slots.getSlotViews(RecipeIngredientRole.INPUT));
            verifySlots(query, RecipeIngredientRole.OUTPUT, OVEN_OUTPUT, slots.getSlotViews(RecipeIngredientRole.OUTPUT));
        }
        Witchery.LOGGER.info("JEI check base {}: {} matches for {} in crafting, keys={}",
                query, ovenMatches.size(), OVEN_RECIPE, keys);
    }

    private static void verifySlots(String query, RecipeIngredientRole role, List<List<String>> expected,
                                    List<IRecipeSlotView> slots) {
        var actual = slots.stream().filter(slot -> !slot.isEmpty())
                .map(slot -> slot.getItemStacks().map(JeiBaseCheck::describe).toList()).toList();
        if (!actual.equals(expected)) {
            throw new IllegalStateException(query + " expected " + role + " slots " + expected + ", received " + actual);
        }
    }

    private static String describe(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()) + " x" + stack.getCount();
    }
}
