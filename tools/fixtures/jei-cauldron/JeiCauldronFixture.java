package com.witcheryport.client.jei;

import java.util.List;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.witcheryport.Witchery;
import com.witcheryport.item.BrewFuelItem;
import com.witcheryport.registry.WitcheryItems;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.RecipeIngredientRole;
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
public final class JeiCauldronFixture {
    private static int stage;
    private static int ticks;
    private static String pendingScreenshot;
    private static boolean capturing;

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        var client = Minecraft.getInstance();
        var runtime = WitcheryJeiPlugin.activeRuntime();
        if (client.player == null || runtime == null || pendingScreenshot != null) return;
        if (++ticks < (stage == 0 ? 100 : 15)) return;
        ticks = 0;
        var factory = runtime.getJeiHelpers().getFocusFactory();
        if (stage == 0) {
            Witchery.LOGGER.info("Cauldron fixture language: {}", client.getLanguageManager().getSelected());
            try {
                if (ClientCommandHandler.getDispatcher().execute("witcheryjei check cauldron", ClientCommandHandler.getSource()) != 1) {
                    throw new IllegalStateException("Cauldron JEI command failed");
                }
            } catch (CommandSyntaxException failure) {
                throw new IllegalStateException("Cannot check cauldron recipes", failure);
            }
        }
        var water = item("brew.water");
        water.setDamageValue(95);
        var focus = switch (stage) {
            case 0 -> factory.createFocus(RecipeIngredientRole.OUTPUT, VanillaTypes.ITEM_STACK, item("ingredient_mutandis"));
            case 1 -> factory.createFocus(RecipeIngredientRole.INPUT, VanillaTypes.ITEM_STACK, new ItemStack(Items.SNOW_BLOCK));
            case 2 -> factory.createFocus(RecipeIngredientRole.OUTPUT, VanillaTypes.ITEM_STACK, water);
            case 3 -> factory.createFocus(RecipeIngredientRole.OUTPUT, VanillaTypes.ITEM_STACK, BrewFuelItem.create(3));
            case 4 -> factory.createFocus(RecipeIngredientRole.INPUT, VanillaTypes.ITEM_STACK, item("witchhat"));
            case 5, 6 -> factory.createFocus(RecipeIngredientRole.OUTPUT, VanillaTypes.ITEM_STACK, new ItemStack(Items.COOKED_PORKCHOP));
            case 7 -> factory.createFocus(RecipeIngredientRole.CRAFTING_STATION, VanillaTypes.ITEM_STACK, JeiCauldronCategory.station());
            default -> null;
        };
        if (focus == null) {
            client.stop();
            return;
        }
        if (stage == 5 || stage == 7) {
            runtime.getRecipesGui().show(List.of(focus));
        } else {
            var manager = runtime.getRecipeManager();
            var type = JeiCauldronCategory.TYPE;
            var matches = manager.createRecipeLookup(type).limitFocus(List.of(focus)).get().toList();
            runtime.getRecipesGui().showRecipes(manager.getRecipeCategory(type), matches, List.of(focus));
        }
        pendingScreenshot = List.of("mutandis", "water-variants", "water-five", "fuel-four", "leonard", "pork",
                "pork-cauldron", "station").get(stage) + ".png";
    }

    @SubscribeEvent
    static void frame(RenderFrameEvent.Post event) {
        if (pendingScreenshot == null || capturing) return;
        capturing = true;
        var client = Minecraft.getInstance();
        Screenshot.grab(client.gameDirectory, pendingScreenshot, client.gameRenderer.mainRenderTarget(), 1,
                message -> client.execute(() -> {
                    Witchery.LOGGER.info("{}", message.getString());
                    stage++;
                    pendingScreenshot = null;
                    capturing = false;
                }));
    }

    private static ItemStack item(String id) {
        return new ItemStack(WitcheryItems.ALL.get(id).get());
    }
}
