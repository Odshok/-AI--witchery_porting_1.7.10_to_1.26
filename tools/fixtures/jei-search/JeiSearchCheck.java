package com.witcheryport.client.jei;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.witcheryport.Witchery;
import mezz.jei.api.constants.RecipeTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.ClientCommandHandler;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RecipesReceivedEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

/** Runs the same command a developer can type and reconnects in the same client. */
@EventBusSubscriber(modid = Witchery.MODID, value = Dist.CLIENT)
public final class JeiSearchCheck {
    private static final String COMMAND = "witcheryjei check base";
    private static final String ADDRESS = "127.0.0.1:25581";
    private static int joins;
    private static int age;
    private static boolean capturing;
    private static boolean screenshotQueued;
    private static boolean reconnect;
    private static boolean receivedOvenRecipe;

    @SubscribeEvent
    static void recipes(RecipesReceivedEvent event) {
        if (enabled()) {
            receivedOvenRecipe = event.getRecipeTypes().contains(RecipeType.CRAFTING)
                    && event.getRecipeMap().byType(RecipeType.CRAFTING).stream()
                            .anyMatch(recipe -> recipe.id().identifier().equals(JeiBaseCheck.OVEN_RECIPE));
            Witchery.LOGGER.info("JEI search fixture received server recipe types: {}, oven={}",
                    event.getRecipeTypes(), receivedOvenRecipe);
        }
    }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        if (!enabled()) return;
        if (++age > 2400) throw new IllegalStateException("JEI search fixture timed out at join " + joins);

        Minecraft client = Minecraft.getInstance();
        if (reconnect) {
            if (client.getConnection() != null || WitcheryJeiPlugin.activeRuntime() != null) return;
            reconnect = false;
            var title = new TitleScreen();
            var data = new ServerData("Witchery test server", ADDRESS, ServerData.Type.OTHER);
            ConnectScreen.startConnecting(title, client, ServerAddress.parseString(ADDRESS), data, false, null);
            return;
        }

        if (capturing || client.player == null || !client.player.getGameProfile().name().equals("JeiSearch")) return;
        var runtime = WitcheryJeiPlugin.activeRuntime();
        var dispatcher = ClientCommandHandler.getDispatcher();
        if (runtime == null || dispatcher.getRoot().getChild("witcheryjei") == null) return;
        if (!receivedOvenRecipe) throw new IllegalStateException("The server did not send the oven crafting recipe");

        try {
            if (dispatcher.execute(COMMAND, ClientCommandHandler.getSource()) != 1) {
                throw new IllegalStateException("JEI check base failed on join " + (joins + 1));
            }
        } catch (CommandSyntaxException failure) {
            throw new IllegalStateException("Could not run " + COMMAND, failure);
        }
        var potato = Identifier.withDefaultNamespace("baked_potato");
        long smeltingMatches = runtime.getRecipeManager().createRecipeLookup(RecipeTypes.SMELTING).get()
                .filter(recipe -> recipe.id().identifier().equals(potato)).count();
        if (smeltingMatches != 1) {
            throw new IllegalStateException("Expected one baked potato smelting recipe, received " + smeltingMatches);
        }
        Witchery.LOGGER.info("JEI search fixture found vanilla smelting recipe {}", potato);
        joins++;
        capturing = true;
        runtime.getRecipesGui().show(JeiBaseCheck.ovenFocus(runtime));
    }

    @SubscribeEvent
    static void frame(RenderFrameEvent.Post event) {
        if (!enabled() || !capturing || screenshotQueued) return;
        screenshotQueued = true;
        Minecraft client = Minecraft.getInstance();
        Screenshot.grab(client.gameDirectory, "crafting-join-" + joins + ".png",
                client.gameRenderer.mainRenderTarget(), 1, message -> client.execute(() -> {
                    Witchery.LOGGER.info("{}", message.getString());
                    if (joins == 2) {
                        Witchery.LOGGER.info("JEI search fixture passed two joins");
                        client.stop();
                    } else {
                        client.disconnect(new TitleScreen(), false);
                        receivedOvenRecipe = false;
                        capturing = false;
                        screenshotQueued = false;
                        reconnect = true;
                    }
                }));
    }

    private static boolean enabled() {
        return "search".equals(System.getProperty("witchery.profileCheck"));
    }
}
