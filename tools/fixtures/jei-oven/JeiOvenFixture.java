package com.witcheryport.client.jei;

import java.nio.file.Files;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.witcheryport.Config;
import com.witcheryport.Witchery;
import com.witcheryport.brewing.OvenRecipes;
import com.witcheryport.client.OvenCatalogue;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.ClientCommandHandler;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

@EventBusSubscriber(modid = Witchery.MODID, value = Dist.CLIENT)
public final class JeiOvenFixture {
    private static final String[] EXPECTED = {"none", "a", "b", "none", "none"};
    private static int stage;
    private static int ticks;
    private static String screenshot;
    private static boolean delayedTagApply;

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        Minecraft client = Minecraft.getInstance();
        if (++ticks > 4800) throw new IllegalStateException("Oven JEI fixture timed out at stage " + stage);
        if (ticks % 10 != 0 || client.player == null || screenshot != null || stage >= EXPECTED.length) return;
        if (stage == 1 && !delayedTagApply
                && Files.isRegularFile(client.gameDirectory.toPath().resolve("oven-hold-tags"))) {
            delayedTagApply = true;
            Witchery.LOGGER.info("Oven fixture delaying tag application for the first reload");
            LockSupport.parkNanos(TimeUnit.SECONDS.toNanos(4));
        }
        var runtime = WitcheryJeiPlugin.activeRuntime();
        var catalogue = OvenCatalogue.active();
        if (runtime == null || catalogue == null
                || !Files.isRegularFile(client.gameDirectory.toPath().resolve("oven-stage-" + stage))) return;
        var dispatcher = ClientCommandHandler.getDispatcher();
        var source = ClientCommandHandler.getSource();
        try {
            if (dispatcher.execute("witcheryjei check sync " + EXPECTED[stage], source) != 1
                    || dispatcher.execute("witcheryjei check oven", source) != 1
                    || dispatcher.execute("witcheryjei check base", source) != 1) {
                throw new IllegalStateException("JEI check failed at oven stage " + stage);
            }
        } catch (CommandSyntaxException failure) {
            throw new IllegalStateException("Could not run oven JEI commands", failure);
        }
        var expectedProbe = switch (stage) {
            case 1 -> List.of(new ItemStack(Items.AMETHYST_SHARD));
            case 2 -> List.of(new ItemStack(Items.AMETHYST_SHARD), new ItemStack(Items.ECHO_SHARD));
            default -> List.<ItemStack>of();
        };
        var found = runtime.getRecipeManager().createRecipeLookup(JeiOvenCategory.TYPE).get()
                .map(JeiOvenCategory.Recipe::batch)
                .filter(batch -> batch.sourceRecipe().equals(JeiSyncCheck.PROBE_ID)).toList();
        if (!ItemStack.listMatches(found.stream().map(batch -> batch.input()).toList(), expectedProbe)
                || found.stream().anyMatch(batch -> !ItemStack.matches(batch.product(), stage == 1
                        ? new ItemStack(Items.CHARCOAL) : new ItemStack(Items.BAKED_POTATO, 2)))) {
            throw new IllegalStateException("Incorrect oven probe batches at stage " + stage + ": " + found);
        }
        if (catalogue.enhancedFilter() != (stage == 4) || (stage == 0 && !Config.DOUBLE_FUME_FILTER_CHANCE.get())) {
            throw new IllegalStateException("Expected normal server / enhanced client initially, enhanced server after reconnect");
        }
        if (stage == 2) verifyOverlaps(runtime);
        Witchery.LOGGER.info("JEI oven fixture passed stage {} (probe={}, server filter={}, local filter={})",
                stage, EXPECTED[stage], catalogue.enhancedFilter(), Config.DOUBLE_FUME_FILTER_CHANCE.get());
        switch (stage++) {
            case 2 -> {
                var focus = runtime.getJeiHelpers().getFocusFactory().createFocus(
                        RecipeIngredientRole.CRAFTING_STATION, VanillaTypes.ITEM_STACK, JeiOvenCategory.station());
                runtime.getRecipesGui().show(List.of(focus));
                screenshot = "witches-oven-catalogue.png";
            }
            case 3 -> {
                var title = new TitleScreen();
                client.disconnect(title, false);
                if (OvenCatalogue.active() != null) throw new IllegalStateException("Oven catalogue survived logout");
                String address = "127.0.0.1:25583";
                var data = new ServerData("Enhanced oven filter", address, ServerData.Type.OTHER);
                ConnectScreen.startConnecting(title, client, ServerAddress.parseString(address), data, false, null);
            }
            case 4 -> {
                var fume = OvenRecipes.fume(new ItemStack(Items.OAK_SAPLING));
                var focus = runtime.getJeiHelpers().getFocusFactory().createFocus(
                        RecipeIngredientRole.OUTPUT, VanillaTypes.ITEM_STACK, new ItemStack(fume));
                runtime.getRecipesGui().show(List.of(focus));
                screenshot = "witches-oven-oak-fume.png";
            }
            default -> {}
        }
    }

    private static void verifyOverlaps(IJeiRuntime runtime) {
        var manager = runtime.getRecipeManager();
        var factories = runtime.getJeiHelpers().getFocusFactory();
        for (var item : List.of(Items.AMETHYST_SHARD, Items.FLINT)) {
            var focus = factories.createFocus(RecipeIngredientRole.INPUT, VanillaTypes.ITEM_STACK, new ItemStack(item));
            long standard = manager.createRecipeLookup(RecipeTypes.SMELTING).limitFocus(List.of(focus)).get().count();
            long witchery = manager.createRecipeLookup(JeiOvenCategory.TYPE).limitFocus(List.of(focus)).get().count();
            if (standard != 2 || witchery != (item == Items.AMETHYST_SHARD ? 1 : 0)) {
                throw new IllegalStateException("Overlapping recipes for " + item + ": smelting=" + standard + ", oven=" + witchery);
            }
            Witchery.LOGGER.info("JEI oven overlap {}: smelting={}, oven={}", item, standard, witchery);
        }
    }

    @SubscribeEvent
    static void frame(RenderFrameEvent.Post event) {
        if (screenshot == null) return;
        Minecraft client = Minecraft.getInstance();
        Screenshot.grab(client.gameDirectory, screenshot, client.gameRenderer.mainRenderTarget(), 1,
                message -> client.execute(() -> {
                    Witchery.LOGGER.info("{}", message.getString());
                    if (stage == EXPECTED.length) client.stop();
                }));
        screenshot = null;
    }
}
