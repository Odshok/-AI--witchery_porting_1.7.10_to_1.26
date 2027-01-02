package com.witcheryport.client.jei;

import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import com.witcheryport.Witchery;
import com.witcheryport.client.OvenCatalogue;
import com.witcheryport.registry.WitcheryItems;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.types.IRecipeType;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.ClientCommandHandler;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RecipesReceivedEvent;

@EventBusSubscriber(modid = Witchery.MODID, value = Dist.CLIENT)
public final class JeiReloadFixture {
    private record Stage(String sync, Item product, int count, int ovenBatches) {
        ItemStack result() {
            if (this == SAPLINGS) return new ItemStack(WitcheryItems.ALL.get("ingredient_ashwood").get());
            return count == 0 ? ItemStack.EMPTY : new ItemStack(product, count);
        }
    }

    private static final Stage NONE = new Stage("none", Items.AIR, 0, 0);
    private static final Stage A = new Stage("a", Items.CHARCOAL, 1, 1);
    private static final Stage B = new Stage("b", Items.BAKED_POTATO, 2, 2);
    private static final Stage C = new Stage("", Items.GLASS, 1, 0);
    private static final Stage SAPLINGS = new Stage("none", Items.AIR, 0, 1);
    private static final Identifier ASHWOOD_RECIPE = Identifier.fromNamespaceAndPath(Witchery.MODID, "smelting_ashwood_vanilla_saplings");
    private static final List<Stage> STAGES = List.of(NONE, A, A, A, A, B, C, NONE, A, A, NONE, SAPLINGS, NONE);
    private static final int FIRST_STAGE = Boolean.getBoolean("witchery.reloadSaplingsOnly") ? 10 : 0;
    private static Map<String, List<String>> baseline;
    private static int received;
    private static int stage = FIRST_STAGE;
    private static int ticks;
    private static CompletableFuture<Void> resourceReload;

    @SubscribeEvent
    static void recipes(RecipesReceivedEvent event) {
        received++;
    }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) throws Exception {
        var client = Minecraft.getInstance();
        if (++ticks > 12000) throw new IllegalStateException("JEI reload timed out at stage " + stage);
        if (Files.isRegularFile(client.gameDirectory.toPath().resolve("reload-finished"))) {
            client.stop();
            return;
        }
        if (stage == STAGES.size() || ticks % 10 != 0 || received <= stage - FIRST_STAGE || client.player == null
                || !Files.isRegularFile(client.gameDirectory.toPath().resolve("reload-stage-" + stage))) return;
        if (stage == STAGES.size() - 1) {
            if (resourceReload == null) {
                resourceReload = client.reloadResourcePacks();
                return;
            }
            if (!resourceReload.isDone()) return;
            resourceReload.join();
        }
        var runtime = WitcheryJeiPlugin.activeRuntime();
        if (runtime == null || OvenCatalogue.active() == null) return;
        var expected = STAGES.get(stage);
        var dispatcher = ClientCommandHandler.getDispatcher();
        var source = ClientCommandHandler.getSource();
        if (!expected.sync().isEmpty()) {
            require(dispatcher.execute("witcheryjei check sync " + expected.sync(), source) == 1, "sync");
        }
        for (String check : List.of("base", "oven", "distillery", "spinning", "kettle", "cauldron", "navigation")) {
            require(dispatcher.execute("witcheryjei check " + check, source) == 1, check);
        }
        verify(runtime, expected);
        if (expected == A && stage == 4) {
            var manager = runtime.getRecipeManager();
            var selected = manager.createRecipeLookup(JeiOvenCategory.TYPE).get().filter(JeiReloadFixture::probe).toList();
            runtime.getRecipesGui().showRecipes(manager.getRecipeCategory(JeiOvenCategory.TYPE), selected, List.of());
        }
        Witchery.LOGGER.info("JEI reload stage {} passed ({} oven batches, result {})",
                stage, expected.ovenBatches(), expected.result());
        stage++;
        if (stage == 9 || stage == 10) {
            var title = new TitleScreen();
            client.disconnect(title, false);
            require(WitcheryJeiPlugin.activeRuntime() == null && OvenCatalogue.active() == null, "logout clears state");
            String address = "127.0.0.1:" + (stage == 9 ? "25881" : "25883");
            ConnectScreen.startConnecting(title, client, ServerAddress.parseString(address),
                    new ServerData("Witchery reload", address, ServerData.Type.OTHER), false, null);
        }
    }

    private static void verify(IJeiRuntime runtime, Stage expected) {
        var manager = runtime.getRecipeManager();
        var probeRecipes = manager.createRecipeLookup(JeiOvenCategory.TYPE).get()
                .filter(recipe -> probe(recipe, expected)).toList();
        require(probeRecipes.size() == expected.ovenBatches(), "oven probe count " + probeRecipes.size());
        var clean = Map.of(
                "oven", manager.createRecipeLookup(JeiOvenCategory.TYPE).get().filter(recipe -> !probe(recipe, expected))
                        .map(recipe -> recipe.batch().key().toString()).sorted().toList(),
                "distillery", keys(runtime, JeiDistilleryCategory.TYPE),
                "spinning", keys(runtime, JeiSpinningCategory.TYPE),
                "kettle", keys(runtime, JeiKettleCategory.TYPE),
                "cauldron", keys(runtime, JeiCauldronCategory.TYPE));
        if (baseline == null) baseline = clean;
        require(baseline.equals(clean), "unrelated recipes changed or duplicated");
        for (var recipe : probeRecipes) {
            require(ItemStack.matches(expected.result(), recipe.batch().product()), "oven product");
        }
        var focus = runtime.getJeiHelpers().getFocusFactory();
        var input = focus.createFocus(RecipeIngredientRole.INPUT, VanillaTypes.ITEM_STACK, new ItemStack(Items.AMETHYST_SHARD));
        var sourceId = expected == SAPLINGS ? ASHWOOD_RECIPE : JeiSyncCheck.PROBE_ID;
        var smelting = manager.createRecipeLookup(RecipeTypes.SMELTING).limitFocus(List.of(input)).get()
                .filter(recipe -> recipe.id().identifier().equals(sourceId)).toList();
        require(smelting.size() == (expected.result().isEmpty() ? 0 : 1), "ordinary smelting search");
        int uses = (int) manager.createRecipeLookup(JeiOvenCategory.TYPE).limitFocus(List.of(input)).get()
                .filter(recipe -> probe(recipe, expected) && recipe.batch().input().is(Items.AMETHYST_SHARD)).count();
        require(uses == (expected.ovenBatches() == 0 ? 0 : 1), "oven uses of amethyst");
        for (var item : List.of(Items.CHARCOAL, Items.BAKED_POTATO, Items.GLASS,
                WitcheryItems.ALL.get("ingredient_ashwood").get(), WitcheryItems.ALL.get("ingredient_foulfume").get())) {
            var output = focus.createFocus(RecipeIngredientRole.OUTPUT, VanillaTypes.ITEM_STACK, new ItemStack(item));
            long found = manager.createRecipeLookup(JeiOvenCategory.TYPE).limitFocus(List.of(output)).get()
                    .filter(recipe -> probe(recipe, expected)).count();
            long wanted = expected.result().is(item) || probeRecipes.stream().anyMatch(recipe -> recipe.batch().fume().is(item))
                    ? expected.ovenBatches() : 0;
            require(found == wanted, "oven output search for " + item + " returned " + found);
        }
    }

    private static boolean probe(JeiOvenCategory.Recipe recipe) {
        return recipe.batch().sourceRecipe().equals(JeiSyncCheck.PROBE_ID);
    }

    private static boolean probe(JeiOvenCategory.Recipe recipe, Stage expected) {
        return probe(recipe) || expected == SAPLINGS && recipe.batch().sourceRecipe().equals(ASHWOOD_RECIPE)
                && recipe.batch().input().is(Items.AMETHYST_SHARD);
    }

    private static <R> List<String> keys(IJeiRuntime runtime, IRecipeType<R> type) {
        var manager = runtime.getRecipeManager();
        var category = manager.getRecipeCategory(type);
        return manager.createRecipeLookup(type).get().map(recipe -> category.getIdentifier(recipe).toString())
                .sorted().toList();
    }

    private static void require(boolean passed, String message) {
        if (!passed) throw new IllegalStateException("JEI reload stage " + stage + ": " + message);
    }
}
