package com.witcheryport.client.jei;

import java.nio.file.Files;
import java.util.List;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryItems;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.ClientCommandHandler;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

@EventBusSubscriber(modid = Witchery.MODID, value = Dist.CLIENT)
public final class JeiDistilleryFixture {
    private static int ticks;
    private static boolean checked;
    private static String screenshot;
    private static IJeiRuntime waitingForBatch;

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        if (waitingForBatch != null) {
            if (++ticks > 1200) throw new IllegalStateException("Distillery server batch was not confirmed");
            var client = Minecraft.getInstance();
            if (!Files.isRegularFile(client.gameDirectory.toPath().resolve("distillery-batch-complete"))) return;
            if (waitingForBatch != WitcheryJeiPlugin.activeRuntime()) {
                throw new IllegalStateException("JEI runtime changed during the distillery batch");
            }
            checkCommands();
            Witchery.LOGGER.info("Distillery JEI search passed again after the server batch");
            showOutput(waitingForBatch, "ingredient_enderdew");
            screenshot = "distillery-dew.png";
            waitingForBatch = null;
            return;
        }
        if (checked) return;
        if (++ticks > 1200) throw new IllegalStateException("Distillery JEI client did not reach a ready world");
        var client = Minecraft.getInstance();
        var runtime = WitcheryJeiPlugin.activeRuntime();
        var dispatcher = ClientCommandHandler.getDispatcher();
        if (client.player == null || runtime == null || dispatcher.getRoot().getChild("witcheryjei") == null) return;
        checked = true;
        checkCommands();
        var machine = new ItemStack(WitcheryBlocks.ALL.get("distilleryidle").get());
        var focus = runtime.getJeiHelpers().getFocusFactory().createFocus(RecipeIngredientRole.CRAFTING_STATION,
                VanillaTypes.ITEM_STACK, machine);
        runtime.getRecipesGui().show(List.of(focus));
        screenshot = "distillery.png";
    }

    private static void checkCommands() {
        var dispatcher = ClientCommandHandler.getDispatcher();
        try {
            if (dispatcher.execute("witcheryjei check distillery", ClientCommandHandler.getSource()) != 1
                    || dispatcher.execute("witcheryjei check base", ClientCommandHandler.getSource()) != 1) {
                throw new IllegalStateException("Distillery or base JEI check failed");
            }
        } catch (CommandSyntaxException failure) {
            throw new IllegalStateException("Cannot run the distillery JEI check", failure);
        }
    }

    private static void showOutput(IJeiRuntime runtime, String id) {
        var product = new ItemStack(WitcheryItems.ALL.get(id).get());
        var focus = runtime.getJeiHelpers().getFocusFactory().createFocus(RecipeIngredientRole.OUTPUT,
                VanillaTypes.ITEM_STACK, product);
        var manager = runtime.getRecipeManager();
        var matches = manager.createRecipeLookup(JeiDistilleryCategory.TYPE).limitFocus(List.of(focus)).get().toList();
        runtime.getRecipesGui().showRecipes(manager.getRecipeCategory(JeiDistilleryCategory.TYPE), matches, List.of(focus));
    }

    @SubscribeEvent
    static void frame(RenderFrameEvent.Post event) {
        if (screenshot == null) return;
        String file = screenshot;
        screenshot = null;
        var client = Minecraft.getInstance();
        Screenshot.grab(client.gameDirectory, file, client.gameRenderer.mainRenderTarget(), 1,
                message -> client.execute(() -> {
                    Witchery.LOGGER.info("{}", message.getString());
                    if (file.equals("distillery.png")) {
                        var runtime = WitcheryJeiPlugin.activeRuntime();
                        if (runtime == null) throw new IllegalStateException("JEI runtime vanished before pearl screenshot");
                        var focus = runtime.getJeiHelpers().getFocusFactory().createFocus(RecipeIngredientRole.INPUT,
                                VanillaTypes.ITEM_STACK, new ItemStack(Items.ENDER_PEARL));
                        var manager = runtime.getRecipeManager();
                        var pearl = manager.createRecipeLookup(JeiDistilleryCategory.TYPE).limitFocus(List.of(focus)).get().toList();
                        runtime.getRecipesGui().showRecipes(manager.getRecipeCategory(JeiDistilleryCategory.TYPE), pearl, List.of(focus));
                        screenshot = "distillery-pearl.png";
                    } else if (file.equals("distillery-pearl.png") && Boolean.getBoolean("witchery.distilleryOutputCheck")) {
                        waitingForBatch = java.util.Objects.requireNonNull(WitcheryJeiPlugin.activeRuntime());
                        ticks = 0;
                        Witchery.LOGGER.info("Distillery JEI ready for the server batch");
                    } else if (file.equals("distillery-dew.png")) {
                        var runtime = java.util.Objects.requireNonNull(WitcheryJeiPlugin.activeRuntime());
                        showOutput(runtime, "ingredient_whiffofmagic");
                        screenshot = "distillery-whiff.png";
                    } else {
                        client.stop();
                    }
                }));
    }
}
