package com.witcheryport.client.jei;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.witcheryport.Witchery;
import mezz.jei.api.constants.RecipeTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.ClientCommandHandler;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RecipesReceivedEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.network.payload.RecipeContentPayload;

@EventBusSubscriber(modid = Witchery.MODID, value = Dist.CLIENT)
public final class JeiSyncFixture {
    private static final String[] EXPECTED = {"none", "a", "b", "none", "none"};
    private static int received;
    private static int stage;
    private static int ticks;
    private static RecipeContentPayload oldPayload;
    private static ClientPacketListener oldConnection;
    private static boolean capture;
    private static boolean captureQueued;

    @SubscribeEvent
    static void recipes(RecipesReceivedEvent event) {
        received++;
        if (!event.getRecipeTypes().contains(RecipeType.SMELTING)) {
            throw new IllegalStateException("Missing server smelting recipes");
        }
        if (stage == 2 && "sync".equals(System.getProperty("witchery.syncCheck"))) {
            oldPayload = new RecipeContentPayload(Set.of(RecipeType.SMELTING),
                    new ArrayList<>(event.getRecipeMap().byType(RecipeType.SMELTING)));
        }
    }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        Minecraft client = Minecraft.getInstance();
        if (++ticks > 4800) throw new IllegalStateException("JEI sync fixture timed out at stage " + stage);
        if (ticks % 10 != 0 || client.player == null || stage == EXPECTED.length || capture || captureQueued) return;
        var dispatcher = ClientCommandHandler.getDispatcher();
        var root = dispatcher.getRoot().getChild("witcheryjei");
        if (root == null || received < stage + 1) return;
        try {
            if ("baseline".equals(System.getProperty("witchery.syncCheck"))) {
                if (root.getChild("check").getChild("sync") != null) {
                    throw new IllegalStateException("Baseline already has the sync command");
                }
                Witchery.LOGGER.info("JEI sync baseline: recipes received, sync command is missing");
                client.stop();
                return;
            }
            var trigger = client.gameDirectory.toPath().resolve("sync-stage-" + stage);
            var runtime = WitcheryJeiPlugin.activeRuntime();
            if (!Files.isRegularFile(trigger) || runtime == null) return;
            var source = ClientCommandHandler.getSource();
            if (stage == 4) {
                if (oldConnection == null || oldPayload == null) throw new IllegalStateException("Missing old packet");
                int before = received;
                oldConnection.handleCustomPayload(new ClientboundCustomPayloadPacket(oldPayload));
                if (received != before) throw new IllegalStateException("The old connection delivered a recipe event");
            }
            if (dispatcher.execute("witcheryjei check sync " + EXPECTED[stage], source) != 1
                    || dispatcher.execute("witcheryjei check base", source) != 1) {
                throw new IllegalStateException("JEI sync or base check failed at stage " + stage);
            }
            Witchery.LOGGER.info("JEI sync fixture passed stage {} ({})", stage, EXPECTED[stage]);
            stage++;
            if (stage == 3) {
                var manager = runtime.getRecipeManager();
                var probe = manager.createRecipeLookup(RecipeTypes.SMELTING).get()
                        .filter(recipe -> recipe.id().identifier().equals(JeiSyncCheck.PROBE_ID)).findFirst().orElseThrow();
                runtime.getRecipesGui().showRecipes(manager.getRecipeCategory(RecipeTypes.SMELTING),
                        List.of(probe), List.of());
                capture = true;
            } else if (stage == 4) {
                oldConnection = client.getConnection();
                var title = new TitleScreen();
                client.disconnect(title, false);
                if (WitcheryJeiPlugin.activeSmeltingRecipes() != null || WitcheryJeiPlugin.activeRuntime() != null) {
                    throw new IllegalStateException("Recipes or JEI runtime survived logout");
                }
                String address = "127.0.0.1:25583";
                var data = new ServerData("JEI sync clean world", address, ServerData.Type.OTHER);
                ConnectScreen.startConnecting(title, client, ServerAddress.parseString(address), data, false, null);
            } else if (stage == EXPECTED.length) {
                var empty = new RecipeContentPayload(Set.of(RecipeType.SMELTING), List.of());
                client.getConnection().handleCustomPayload(new ClientboundCustomPayloadPacket(empty));
                var recipes = WitcheryJeiPlugin.activeSmeltingRecipes();
                if (recipes == null || !recipes.isEmpty()) throw new IllegalStateException("Empty snapshot did not replace recipes");
                Witchery.LOGGER.info("JEI sync fixture passed empty replacement and two-world handoff");
                client.stop();
            }
        } catch (CommandSyntaxException failure) {
            throw new IllegalStateException("Could not run the JEI sync fixture", failure);
        }
    }

    @SubscribeEvent
    static void frame(RenderFrameEvent.Post event) {
        if (!capture || captureQueued) return;
        captureQueued = true;
        Minecraft client = Minecraft.getInstance();
        Screenshot.grab(client.gameDirectory, "sync-probe-b.png", client.gameRenderer.mainRenderTarget(), 1,
                message -> client.execute(() -> {
                    Witchery.LOGGER.info("{}", message.getString());
                    capture = false;
                    captureQueued = false;
                }));
    }
}
