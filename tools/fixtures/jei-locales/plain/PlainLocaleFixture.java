package com.witcheryport;

import java.util.concurrent.CompletableFuture;

import com.witcheryport.client.screen.WitchesOvenScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = Witchery.MODID, value = Dist.CLIENT)
public final class PlainLocaleFixture {
    private static final BlockPos OVEN = new BlockPos(10, 200, 8);
    private static CompletableFuture<Void> reload;
    private static int stage;
    private static int ticks;
    private static int attempts;

    static {
        PlainNavigationFixture.startWhen(() -> stage == 4);
    }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        var client = Minecraft.getInstance();
        if (client.player == null || stage >= 3 || ++ticks <= 10) return;
        ticks = 0;
        if (ModList.get().isLoaded("jei")) throw new IllegalStateException("JEI in plain locale profile");
        if (stage == 0) {
            if (client.gui.screen() != null || client.level.isEmptyBlock(OVEN)
                    || client.player.distanceToSqr(Vec3.atCenterOf(OVEN)) > 12) return;
            client.getWindow().setWindowed(1280, 960);
            client.getLanguageManager().setSelected("ru_ru");
            client.options.languageCode = "ru_ru";
            reload = client.reloadResourcePacks();
            stage++;
            return;
        }
        if (!reload.isDone() || client.gui.overlay() != null) return;
        reload.join();
        if (!(client.gui.screen() instanceof WitchesOvenScreen oven)) {
            if (++attempts > 10) throw new IllegalStateException("Plain oven did not open");
            client.options.guiScale().set(4);
            client.gameMode.useItemOn(client.player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(OVEN), Direction.UP, OVEN, false));
            return;
        }
        if (client.getWindow().getGuiScale() != 4 || oven.getTitle().getString().codePoints()
                .noneMatch(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.CYRILLIC)) {
            throw new IllegalStateException("Plain oven didn't use Russian at scale 4");
        }
        var area = WitchesOvenScreen.PROGRESS_AREA;
        var click = new MouseButtonEvent(oven.getLeftPos() + area.left() + 4, oven.getTopPos() + area.top() + 4,
                new MouseButtonInfo(GLFW.GLFW_MOUSE_BUTTON_LEFT, 0));
        oven.mouseClicked(click, false);
        oven.mouseReleased(click);
        if (client.gui.screen() != oven) throw new IllegalStateException("Plain oven indicator changed screens");
        client.gui.toastManager().clear();
        stage++;
    }

    @SubscribeEvent
    static void frame(RenderFrameEvent.Post event) {
        if (stage != 2) return;
        stage++;
        var client = Minecraft.getInstance();
        Screenshot.grab(client.gameDirectory, "ru_ru-x4-oven-plain.png", client.gameRenderer.mainRenderTarget(), 1,
                message -> client.execute(() -> {
                    Witchery.LOGGER.info("{}", message.getString());
                    client.gui.screen().onClose();
                    stage = 4;
                    Witchery.LOGGER.info("Plain locale oven passed after resize and resource reload");
                }));
    }
}
