package com.witcheryport.client.jei;

import java.nio.file.Files;
import java.util.List;
import java.util.Objects;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.witcheryport.Witchery;
import com.witcheryport.brewing.SpinningRecipes;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryItems;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.ClientCommandHandler;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

@EventBusSubscriber(modid = Witchery.MODID, value = Dist.CLIENT)
public final class JeiSpinningFixture {
    private static int ticks;
    private static boolean checked;
    private static String screenshot;
    private static IJeiRuntime waitingForBatch;

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        var client = Minecraft.getInstance();
        if (waitingForBatch != null) {
            if (++ticks > 1200) throw new IllegalStateException("Spinning server batches were not confirmed");
            if (!Files.isRegularFile(client.gameDirectory.toPath().resolve("spinning-batches-complete"))) return;
            if (waitingForBatch != WitcheryJeiPlugin.activeRuntime()) {
                throw new IllegalStateException("JEI runtime changed during the spinning batches");
            }
            checkCommands();
            showSpinningRecipes(waitingForBatch, RecipeIngredientRole.INPUT, new ItemStack(Items.STRING));
            screenshot = "spinning-string-after.png";
            waitingForBatch = null;
            Witchery.LOGGER.info("Spinning JEI search passed again after the server batches");
            return;
        }
        if (checked) return;
        if (++ticks > 1200) throw new IllegalStateException("Spinning JEI client did not reach a ready world");
        var runtime = WitcheryJeiPlugin.activeRuntime();
        var dispatcher = ClientCommandHandler.getDispatcher();
        if (client.player == null || runtime == null || dispatcher.getRoot().getChild("witcheryjei") == null) return;
        checked = true;
        checkCommands();
        var wheel = new ItemStack(WitcheryBlocks.ALL.get("spinningwheel").get());
        var focus = runtime.getJeiHelpers().getFocusFactory().createFocus(RecipeIngredientRole.CRAFTING_STATION,
                VanillaTypes.ITEM_STACK, wheel);
        runtime.getRecipesGui().show(List.of(focus));
        screenshot = "spinning.png";
    }

    private static void checkCommands() {
        var dispatcher = ClientCommandHandler.getDispatcher();
        try {
            if (dispatcher.execute("witcheryjei check spinning", ClientCommandHandler.getSource()) != 1
                    || dispatcher.execute("witcheryjei check base", ClientCommandHandler.getSource()) != 1) {
                throw new IllegalStateException("Spinning or base JEI check failed");
            }
        } catch (CommandSyntaxException failure) {
            throw new IllegalStateException("Cannot run the spinning JEI check", failure);
        }
    }

    private static void showSpinningRecipes(IJeiRuntime runtime, RecipeIngredientRole role, ItemStack stack) {
        var manager = runtime.getRecipeManager();
        var type = manager.getRecipeType(Identifier.fromNamespaceAndPath(Witchery.MODID, "spinning"),
                SpinningRecipes.Recipe.class).orElseThrow();
        var focus = runtime.getJeiHelpers().getFocusFactory().createFocus(role, VanillaTypes.ITEM_STACK, stack);
        var matches = manager.createRecipeLookup(type).limitFocus(List.of(focus)).get().toList();
        runtime.getRecipesGui().showRecipes(manager.getRecipeCategory(type), matches, List.of(focus));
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
                    if (file.equals("spinning.png") && Boolean.getBoolean("witchery.spinningModifierCheck")) {
                        var runtime = Objects.requireNonNull(WitcheryJeiPlugin.activeRuntime());
                        showSpinningRecipes(runtime, RecipeIngredientRole.INPUT, new ItemStack(Items.STRING));
                        screenshot = "spinning-string-before.png";
                    } else if (file.equals("spinning.png")) {
                        var runtime = Objects.requireNonNull(WitcheryJeiPlugin.activeRuntime());
                        showSpinningRecipes(runtime, RecipeIngredientRole.OUTPUT,
                                new ItemStack(WitcheryItems.ALL.get("ingredient_goldenthread").get()));
                        screenshot = "spinning-gold.png";
                    } else if (file.equals("spinning-string-before.png")) {
                        waitingForBatch = Objects.requireNonNull(WitcheryJeiPlugin.activeRuntime());
                        ticks = 0;
                        Witchery.LOGGER.info("Spinning JEI ready for the server batches");
                    } else if (file.equals("spinning-string-after.png")) {
                        var runtime = Objects.requireNonNull(WitcheryJeiPlugin.activeRuntime());
                        showSpinningRecipes(runtime, RecipeIngredientRole.OUTPUT,
                                new ItemStack(WitcheryItems.ALL.get("ingredient_tormentedtwine").get()));
                        screenshot = "spinning-tormented.png";
                    } else {
                        client.stop();
                    }
                }));
    }
}
