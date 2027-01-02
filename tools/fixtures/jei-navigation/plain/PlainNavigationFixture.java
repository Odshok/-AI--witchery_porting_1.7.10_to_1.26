package com.witcheryport;

import java.util.function.BooleanSupplier;

import com.witcheryport.client.screen.CauldronSearchScreen;
import com.witcheryport.client.screen.GuideBookScreen;
import com.witcheryport.item.CauldronGuideItem;
import com.witcheryport.registry.WitcheryItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.world.InteractionHand;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = Witchery.MODID, value = Dist.CLIENT)
public final class PlainNavigationFixture {
    private static int stage;
    private static int age;
    private static int ticks;
    private static CauldronSearchScreen search;
    private static BooleanSupplier ready = () -> true;

    static void startWhen(BooleanSupplier readyToOpenBooks) {
        ready = readyToOpenBooks;
    }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) throws ReflectiveOperationException {
        var client = Minecraft.getInstance();
        if (client.player == null || stage < 0 || !ready.getAsBoolean()) return;
        var main = client.player.getMainHandItem();
        if (stage == 0 && !(main.getItem() instanceof CauldronGuideItem)) return;
        if (ModList.get().isLoaded("jei") || ++age > 1200) throw new IllegalStateException("plain navigation at " + stage);
        if (++ticks < 10) return;
        ticks = 0;
        var screen = client.gui.screen();
        switch (stage) {
            case 0 -> {
                if (screen != null) return;
                client.gameMode.useItem(client.player, InteractionHand.MAIN_HAND);
            }
            case 1 -> {
                if (!(screen instanceof BookViewScreen book)) return;
                var access = BookViewScreen.BookAccess.fromItem(main);
                for (int page = 0; page < access.pages().size(); page++) {
                    for (var entry : access.getPage(page).getSiblings()) {
                        if (!(entry.getStyle().getClickEvent() instanceof ClickEvent.Custom link)
                                || !link.id().getPath().equals("cauldron_catalogue")) continue;
                        book.setPage(page);
                        var handle = BookViewScreen.class.getDeclaredMethod("handleClickEvent", ClickEvent.class);
                        handle.setAccessible(true);
                        handle.invoke(book, link);
                        stage++;
                        return;
                    }
                }
                throw new IllegalStateException("The Cauldron book has no search link");
            }
            case 2 -> {
                if (!(screen instanceof CauldronSearchScreen current)) return;
                search = current;
                var input = current.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast)
                        .findFirst().orElseThrow();
                input.setValue("minecraft:egg");
                current.keyPressed(new KeyEvent(GLFW.GLFW_KEY_ENTER, 0, 0));
                String mutandis = WitcheryItems.ALL.get("ingredient_mutandis").get().getDefaultInstance().getHoverName().getString();
                var result = current.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                        .filter(button -> button.getMessage().getString().contains(mutandis)).findFirst().orElseThrow();
                result.onPress(null);
            }
            case 3 -> {
                if (!(screen instanceof BookViewScreen book)) throw new IllegalStateException("No Mutandis result page");
                book.onClose();
                if (client.gui.screen() != search) throw new IllegalStateException("Search history was lost");
                search.onClose();
                client.gui.screen().onClose();
                client.gameMode.useItem(client.player, InteractionHand.OFF_HAND);
            }
            case 4 -> {
                if (!(screen instanceof GuideBookScreen guide)) return;
                if (guide.children().stream().noneMatch(Button.class::isInstance)) throw new IllegalStateException("Kettle book is empty");
                stage = -1;
                Witchery.LOGGER.info("Plain navigation passed: both books and the Cauldron search link and history");
                client.stop();
                return;
            }
            default -> throw new IllegalStateException("Unknown plain navigation step");
        }
        stage++;
    }
}
