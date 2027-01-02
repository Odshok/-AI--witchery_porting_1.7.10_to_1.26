package com.witcheryport.client.jei;

import java.util.List;

import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.IFocus;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.types.IRecipeType;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

final class JeiNavigationCheck {
    private JeiNavigationCheck() {}

    static String run(IJeiRuntime runtime) {
        station(runtime, JeiOvenCategory.TYPE, JeiOvenCategory.station(), "craft_witchesovenidle_1");
        station(runtime, JeiDistilleryCategory.TYPE, JeiDistilleryCategory.station(), "craft_distilleryidle_1");
        station(runtime, JeiSpinningCategory.TYPE, JeiSpinningCategory.station(), null);
        station(runtime, JeiKettleCategory.TYPE, JeiKettleCategory.station(), "craft_kettle_1");
        station(runtime, JeiCauldronCategory.TYPE, JeiCauldronCategory.station(), null);

        link(runtime, JeiOvenCategory.TYPE, stack("witchery:ingredient_breathofthegoddess"),
                stack("minecraft:birch_sapling"), stack("witchery:ingredient_clayjar"));
        link(runtime, JeiDistilleryCategory.TYPE, stack("witchery:ingredient_tearofthegoddess"),
                stack("witchery:ingredient_breathofthegoddess"), stack("minecraft:lapis_lazuli"), stack("witchery:ingredient_clayjar", 3));
        link(runtime, JeiCauldronCategory.TYPE, stack("witchery:chalkotherwhere"),
                stack("witchery:ingredient_tearofthegoddess"), stack("witchery:chalkritual"));
        link(runtime, JeiSpinningCategory.TYPE, stack("witchery:ingredient_fancifulthread"),
                stack("witchery:somniancotton", 4), stack("minecraft:string"), stack("witchery:ingredient_odourofpurity"));
        link(runtime, JeiKettleCategory.TYPE, stack("witchery:ingredient_brewflowingspirit", 3),
                stack("witchery:ingredient_fancifulthread"));
        link(runtime, JeiKettleCategory.TYPE, stack("witchery:ingredient_brewdepths", 3),
                stack("witchery:ingredient_tearofthegoddess"));
        link(runtime, JeiDistilleryCategory.TYPE, stack("witchery:ingredient_focusedwill"),
                stack("witchery:ingredient_brewflowingspirit"));
        birchUses(runtime);
        return "JEI check navigation passed (five stations, three crafting recipes, and both recipe chains)";
    }

    private static void birchUses(IJeiRuntime runtime) {
        var manager = runtime.getRecipeManager();
        var birch = stack("minecraft:birch_sapling");
        var category = manager.getRecipeCategory(JeiOvenCategory.TYPE);
        var expected = manager.createRecipeLookup(JeiOvenCategory.TYPE).get()
                .filter(recipe -> ItemStack.isSameItemSameComponents(recipe.batch().input(), birch)
                        || recipe.fuels().stream().anyMatch(fuel -> ItemStack.isSameItemSameComponents(fuel.stack(), birch)))
                .map(category::getIdentifier).sorted().toList();
        var actual = manager.createRecipeLookup(JeiOvenCategory.TYPE)
                .limitFocus(List.of(focus(runtime, RecipeIngredientRole.INPUT, birch))).get()
                .map(category::getIdentifier).sorted().toList();
        require(actual.equals(expected), "all uses of birch sapling as input and fuel");
    }

    private static <R> void station(IJeiRuntime runtime, IRecipeType<R> type, ItemStack stack, String craft) {
        var manager = runtime.getRecipeManager();
        require(ItemStack.listMatches(manager.createCraftingStationLookup(type).getItemStack().toList(), List.of(stack)),
                "one station for " + type.getUid());
        var focus = focus(runtime, RecipeIngredientRole.CRAFTING_STATION, stack);
        var category = manager.getRecipeCategory(type);
        var all = manager.createRecipeLookup(type).get().map(category::getIdentifier).sorted().toList();
        var focused = manager.createRecipeLookup(type).limitFocus(List.of(focus)).get().map(category::getIdentifier).sorted().toList();
        require(!all.isEmpty() && all.equals(focused) && all.stream().distinct().count() == all.size(),
                "station opens every unique recipe for " + type.getUid());
        var categories = manager.createRecipeCategoryLookup().limitFocus(List.of(focus)).get()
                .map(entry -> entry.getRecipeType().getUid()).filter(id -> id.getNamespace().equals("witchery")).toList();
        require(categories.equals(List.of(type.getUid())), "station categories for " + stack + ": " + categories);
        if (craft != null) {
            var output = focus(runtime, RecipeIngredientRole.OUTPUT, stack);
            require(manager.createRecipeLookup(RecipeTypes.CRAFTING).limitFocus(List.of(output)).get()
                    .filter(recipe -> recipe.id().identifier().equals(Identifier.fromNamespaceAndPath("witchery", craft))).count() == 1,
                    "crafting recipe " + craft);
        }
    }

    private static <R> void link(IJeiRuntime runtime, IRecipeType<R> type, ItemStack output, ItemStack... inputs) {
        var manager = runtime.getRecipeManager();
        var category = manager.getRecipeCategory(type);
        var focuses = runtime.getJeiHelpers().getFocusFactory();
        var resultFocus = focus(runtime, RecipeIngredientRole.OUTPUT, output);
        var matches = manager.createRecipeLookup(type).limitFocus(List.of(resultFocus)).get().filter(recipe -> {
            var slots = manager.createRecipeLayoutDrawable(category, recipe, focuses.createFocusGroup(List.of(resultFocus)))
                    .orElseThrow().getRecipeSlotsView();
            return slots.getSlotViews(RecipeIngredientRole.OUTPUT).stream().flatMap(slot -> slot.getItemStacks())
                    .anyMatch(stack -> ItemStack.matches(stack, output))
                    && List.of(inputs).stream().allMatch(input -> slots.getSlotViews(RecipeIngredientRole.INPUT).stream()
                            .flatMap(slot -> slot.getItemStacks()).anyMatch(stack -> ItemStack.matches(stack, input)));
        }).map(category::getIdentifier).toList();
        require(matches.size() == 1, "one linked layout for " + output + " in " + type.getUid() + ": " + matches);
        for (var input : inputs) {
            var focus = focus(runtime, RecipeIngredientRole.INPUT, input);
            var reverse = manager.createRecipeLookup(type).limitFocus(List.of(focus)).get().map(category::getIdentifier).toList();
            require(reverse.stream().filter(matches.getFirst()::equals).count() == 1,
                    "one reverse match for " + input + " -> " + output);
        }
    }

    private static IFocus<ItemStack> focus(IJeiRuntime runtime, RecipeIngredientRole role, ItemStack stack) {
        return runtime.getJeiHelpers().getFocusFactory().createFocus(role, VanillaTypes.ITEM_STACK, stack);
    }

    private static ItemStack stack(String id) { return stack(id, 1); }

    private static ItemStack stack(String id, int count) {
        return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(id)), count);
    }

    private static void require(boolean passed, String message) {
        if (!passed) throw new IllegalStateException(message);
    }
}
