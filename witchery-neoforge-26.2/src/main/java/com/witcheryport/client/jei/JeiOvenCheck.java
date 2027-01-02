package com.witcheryport.client.jei;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import com.witcheryport.brewing.OvenRecipes;
import com.witcheryport.item.BrewFuelItem;
import com.witcheryport.network.OvenCataloguePayload;
import com.witcheryport.network.OvenCataloguePayload.Batch;
import com.witcheryport.network.OvenCataloguePayload.Fuel;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryItems;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class JeiOvenCheck {
    private JeiOvenCheck() {}

    static String run(IJeiRuntime runtime, OvenCataloguePayload catalogue) {
        var manager = runtime.getRecipeManager();
        var category = manager.getRecipeCategory(JeiOvenCategory.TYPE);
        var factories = runtime.getJeiHelpers().getFocusFactory();
        var recipes = manager.createRecipeLookup(JeiOvenCategory.TYPE).get().toList();
        List<Identifier> all = catalogue.batches().stream().map(Batch::key).sorted().toList();
        require(!all.isEmpty() && all.stream().distinct().count() == all.size(), "unique server batches");
        require(keys(recipes.stream()).equals(all), "full category");
        var stations = manager.createCraftingStationLookup(JeiOvenCategory.TYPE).getItemStack().toList();
        require(stations.size() == 1 && ItemStack.matches(stations.getFirst(), JeiOvenCategory.station()), "oven station");

        var fuelStacks = catalogue.fuels().stream().map(Fuel::stack).toList();
        Map<Item, List<Identifier>> inputs = new HashMap<>();
        Map<Item, List<Identifier>> outputs = new HashMap<>();
        var emptyFocus = factories.createFocusGroup(List.of());
        for (var recipe : recipes) {
            Batch batch = catalogue.batches().stream().filter(entry -> entry.key().equals(recipe.batch().key()))
                    .findFirst().orElseThrow();
            var slots = manager.createRecipeLayoutDrawable(category, recipe, emptyFocus)
                    .orElseThrow(() -> new IllegalStateException("could not display " + batch.key())).getRecipeSlotsView();
            verifySlot(slots, "ingredient", RecipeIngredientRole.INPUT, List.of(batch.input()));
            verifySlot(slots, JeiOvenCategory.FUEL_SLOT, RecipeIngredientRole.INPUT, fuelStacks);
            verifySlot(slots, "jar", RecipeIngredientRole.INPUT, List.of(JeiOvenCategory.jar()));
            verifySlot(slots, "product", RecipeIngredientRole.OUTPUT, List.of(batch.product()));
            verifySlot(slots, "fume", RecipeIngredientRole.OUTPUT, List.of(batch.fume()));
            inputs.computeIfAbsent(batch.input().getItem(), ignored -> new ArrayList<>()).add(batch.key());
            outputs.computeIfAbsent(batch.product().getItem(), ignored -> new ArrayList<>()).add(batch.key());
            if (!batch.fume().is(batch.product().getItem())) {
                outputs.computeIfAbsent(batch.fume().getItem(), ignored -> new ArrayList<>()).add(batch.key());
            }
        }
        for (ItemStack fuel : fuelStacks) verifySearch(runtime, RecipeIngredientRole.INPUT, fuel, all);
        verifySearch(runtime, RecipeIngredientRole.INPUT, JeiOvenCategory.jar(), all);
        for (var entry : inputs.entrySet()) {
            var item = new ItemStack(entry.getKey());
            var expected = fuelStacks.stream().anyMatch(fuel -> fuel.is(entry.getKey())) ? all : entry.getValue();
            verifySearch(runtime, RecipeIngredientRole.INPUT, item, expected);
        }
        for (var entry : outputs.entrySet()) {
            verifySearch(runtime, RecipeIngredientRole.OUTPUT, new ItemStack(entry.getKey()), entry.getValue());
        }

        verifyBatch(catalogue, Items.OAK_LOG, Items.CHARCOAL, item("ingredient_foulfume"));
        verifyBatch(catalogue, Items.POTATO, Items.BAKED_POTATO, item("ingredient_foulfume"));
        for (var fume : OvenRecipes.specialFumes()) verifyBatch(catalogue, fume.input(), item("ingredient_ashwood"), fume.product());
        verifyRejected(runtime, catalogue, item("ingredient_clayjarsoft"), "smelting_clayjar");
        verifyRejected(runtime, catalogue, WitcheryBlocks.ALL.get("bloodedwool").get().asItem(), "smelting_darkcloth");
        verifyRejected(runtime, catalogue, item("ingredient_goldenthread"), "smelting_goldennugget");
        verifyFuel(catalogue, new ItemStack(Items.COAL), 1600, ItemStack.EMPTY);
        verifyFuel(catalogue, new ItemStack(Items.LAVA_BUCKET), 20000, new ItemStack(Items.BUCKET));
        require(fuelStacks.stream().noneMatch(fuel -> fuel.is(Items.COBBLESTONE)), "ineligible fuel");
        int[] burnTimes = {2400, 5000, 10000, 50000};
        for (int tier = 0; tier < burnTimes.length; tier++) {
            verifyFuel(catalogue, BrewFuelItem.create(tier), burnTimes[tier], ItemStack.EMPTY);
        }
        String rules = JeiOvenCategory.funnelRules(catalogue.enhancedFilter()).get(5).getString();
        require(rules.contains("160") && rules.contains(catalogue.enhancedFilter() ? "100%" : "60%"), "side filter tooltip");
        long probeBatches = catalogue.batches().stream().filter(batch -> batch.sourceRecipe().equals(JeiSyncCheck.PROBE_ID)).count();
        return "JEI check oven passed: " + all.size() + " batches, " + fuelStacks.size() + " fuels, "
                + outputs.size() + " output queries, probe=" + probeBatches + ", " + rules;
    }

    private static void verifyRejected(IJeiRuntime runtime, OvenCataloguePayload catalogue, Item item, String recipe) {
        require(catalogue.batches().stream().noneMatch(batch -> batch.input().is(item)), "no oven batch for " + item);
        verifySearch(runtime, RecipeIngredientRole.INPUT, new ItemStack(item), List.of());
        var focus = runtime.getJeiHelpers().getFocusFactory().createFocus(RecipeIngredientRole.INPUT,
                VanillaTypes.ITEM_STACK, new ItemStack(item));
        long count = runtime.getRecipeManager().createRecipeLookup(RecipeTypes.SMELTING).limitFocus(List.of(focus)).get()
                .filter(holder -> holder.id().identifier().equals(Identifier.fromNamespaceAndPath("witchery", recipe))).count();
        require(count == 1, "ordinary smelting for " + item);
    }

    private static void verifyFuel(OvenCataloguePayload catalogue, ItemStack stack, int time, ItemStack remainder) {
        var matches = catalogue.fuels().stream().filter(fuel -> ItemStack.matches(fuel.stack(), stack)).toList();
        require(matches.size() == 1 && matches.getFirst().ticks() == time
                && ItemStack.matches(matches.getFirst().remainder(), remainder), "fuel timing and remainder for " + stack);
    }

    private static void verifyBatch(OvenCataloguePayload catalogue, Item input, Item product, Item fume) {
        var matches = catalogue.batches().stream().filter(batch -> batch.input().is(input)).toList();
        require(matches.size() == 1 && matches.getFirst().product().is(product) && matches.getFirst().fume().is(fume),
                "product and fume for " + input);
    }

    private static void verifySlot(IRecipeSlotsView slots, String name, RecipeIngredientRole role, List<ItemStack> expected) {
        var slot = slots.findSlotByName(name).orElseThrow(() -> new IllegalStateException("missing slot: " + name));
        var stacks = slot.getItemStacks().toList();
        require(slot.getRole() == role && ItemStack.listMatches(stacks, expected), "slot " + name);
    }

    private static void verifySearch(IJeiRuntime runtime, RecipeIngredientRole role, ItemStack stack, List<Identifier> expected) {
        var focus = runtime.getJeiHelpers().getFocusFactory().createFocus(role, VanillaTypes.ITEM_STACK, stack);
        var found = keys(runtime.getRecipeManager().createRecipeLookup(JeiOvenCategory.TYPE).limitFocus(List.of(focus)).get());
        require(found.equals(expected.stream().sorted().toList()), role + " lookup for " + stack + " returned " + found);
    }

    private static List<Identifier> keys(Stream<JeiOvenCategory.Recipe> recipes) {
        return recipes.map(recipe -> recipe.batch().key()).sorted().toList();
    }

    private static Item item(String id) {
        return WitcheryItems.ALL.get(id).get();
    }

    private static void require(boolean passed, String message) {
        if (!passed) throw new IllegalStateException(message);
    }
}
