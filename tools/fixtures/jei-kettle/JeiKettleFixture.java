package com.witcheryport.client.jei;

import java.util.List;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.witcheryport.Witchery;
import com.witcheryport.block.BrambleBlock;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryDimensions;
import com.witcheryport.registry.WitcheryItems;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.recipe.RecipeIngredientRole;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.ClientCommandHandler;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = Witchery.MODID, value = Dist.CLIENT)
public final class JeiKettleFixture {
    private static int stage;
    private static int ticks;
    private static String screenshot;
    private static boolean capturing;

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        var client = Minecraft.getInstance();
        var runtime = WitcheryJeiPlugin.activeRuntime();
        if (stage < 0 || client.player == null || runtime == null || screenshot != null) return;
        if (++ticks < (stage == 0 ? 100 : 15)) return;
        ticks = 0;
        var focus = runtime.getJeiHelpers().getFocusFactory();
        switch (stage) {
            case 0 -> {
                if (!client.level.dimension().equals(Level.OVERWORLD)) return;
                var dispatcher = ClientCommandHandler.getDispatcher();
                if (dispatcher.getRoot().getChild("witcheryjei") == null) return;
                try {
                    if (dispatcher.execute("witcheryjei check kettle", ClientCommandHandler.getSource()) != 1
                            || dispatcher.execute("witcheryjei check base", ClientCommandHandler.getSource()) != 1) {
                        stage = -1;
                        client.stop();
                        return;
                    }
                } catch (CommandSyntaxException failure) {
                    throw new IllegalStateException("Cannot run kettle JEI check", failure);
                }
                runtime.getRecipesGui().show(List.of(focus.createFocus(RecipeIngredientRole.CRAFTING_STATION,
                        VanillaTypes.ITEM_STACK, new ItemStack(WitcheryBlocks.ALL.get("kettle").get()))));
                screenshot = "kettle.png";
            }
            case 1 -> {
                runtime.getRecipesGui().show(List.of(focus.createFocus(RecipeIngredientRole.OUTPUT, VanillaTypes.ITEM_STACK,
                        new ItemStack(WitcheryItems.ALL.get("ingredient_infusionbase").get()))));
                screenshot = "kettle-base.png";
            }
            case 2 -> {
                var bramble = new ItemStack(WitcheryItems.ALL.get("bramble").get());
                bramble.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY.with(BrambleBlock.WILD, true));
                runtime.getRecipesGui().show(List.of(focus.createFocus(RecipeIngredientRole.INPUT, VanillaTypes.ITEM_STACK,
                        bramble)));
                screenshot = "kettle-wild-bramble.png";
            }
            case 3 -> {
                var back = new ScreenEvent.KeyPressed.Pre(client.gui.screen(), new KeyEvent(GLFW.GLFW_KEY_BACKSPACE, 0, 0));
                if (!NeoForge.EVENT_BUS.post(back).isCanceled()) {
                    throw new IllegalStateException("JEI did not handle the recipe back key");
                }
                screenshot = "kettle-base-after-back.png";
            }
            case 4 -> {
                runtime.getRecipesGui().show(List.of(focus.createFocus(RecipeIngredientRole.INPUT, VanillaTypes.ITEM_STACK,
                        PotionContents.createItemStack(Items.POTION, Potions.NIGHT_VISION))));
                screenshot = "kettle-night-vision.png";
            }
            case 5, 7 -> {
                if (stage == 7 && !client.level.dimension().equals(WitcheryDimensions.SPIRIT_WORLD)) return;
                if (stage == 7) {
                    try {
                        if (ClientCommandHandler.getDispatcher().execute("witcheryjei check kettle", ClientCommandHandler.getSource()) != 1) {
                            stage = -1;
                            client.stop();
                            return;
                        }
                    } catch (CommandSyntaxException failure) {
                        throw new IllegalStateException("Cannot check kettle search in the Spirit World", failure);
                    }
                }
                runtime.getRecipesGui().show(List.of(focus.createFocus(RecipeIngredientRole.OUTPUT, VanillaTypes.ITEM_STACK,
                        new ItemStack(WitcheryItems.ALL.get("ingredient_brewflowingspirit").get()))));
                screenshot = stage == 5 ? "kettle-spirit-overworld.png" : "kettle-spirit.png";
            }
            case 6 -> {
                if (client.gui.screen() != null) client.gui.screen().onClose();
                Witchery.LOGGER.info("Kettle JEI ready for Spirit World teleport");
                stage++;
            }
            default -> {
                stage = -1;
                client.stop();
            }
        }
    }

    @SubscribeEvent
    static void frame(RenderFrameEvent.Post event) {
        if (screenshot == null || capturing) return;
        capturing = true;
        String file = screenshot;
        var client = Minecraft.getInstance();
        Screenshot.grab(client.gameDirectory, file, client.gameRenderer.mainRenderTarget(), 1,
                message -> client.execute(() -> {
                    Witchery.LOGGER.info("{}", message.getString());
                    stage++;
                    screenshot = null;
                    capturing = false;
                }));
    }
}
