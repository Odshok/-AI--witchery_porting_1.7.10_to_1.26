package com.witcheryport;

import com.witcheryport.book.GuideBookItem;
import com.witcheryport.client.screen.GuideBookScreen;
import com.witcheryport.registry.WitcheryComponents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import com.witcheryport.werewolf.WerewolfPlayer;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Isolated dev client only. The server supplies ingredients and an old offhand stack on first join. */
@EventBusSubscriber(modid = Witchery.MODID, value = Dist.CLIENT)
public final class AcceptanceReader {
    private static int stage, age, delay = 50;
    private static boolean reloaded;
    private static final int[] GRID = {3, 4, 5, 1, 7};

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        var player = mc.player;
        if (player == null || !player.getGameProfile().name().matches("Reader(RU|EN)")) return;
        if (++age > 2400) throw new IllegalStateException("Acceptance timeout at " + stage);
        if (delay-- > 0) return;
        boolean ru = player.getGameProfile().name().equals("ReaderRU");
        var table = new BlockPos(ru ? 420 : 425, 251, 421);
        var menu = player.containerMenu instanceof CraftingMenu m ? m : null;
        var screen = mc.gui.screen() instanceof GuideBookScreen s ? s : null;
        var main = player.getMainHandItem();
        var off = player.getOffhandItem();
        if (stage == 14 && (!reloaded || mc.gui.overlay() != null)) return;
        int choice = ru ? 0 : 1;
        switch (stage) {
            case 0 -> {
                if (main.getItem() instanceof GuideBookItem && off.getItem() instanceof GuideBookItem) {
                    stage = 13;
                    return;
                }
                if (!player.getInventory().getItem(4).is(Items.CHARCOAL) || !(off.getItem() instanceof GuideBookItem)
                        || player.distanceToSqr(Vec3.atCenterOf(table)) > 16) return;
                mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atCenterOf(table).add(0, .5, 0), Direction.UP, table, false));
            }
            case 1, 2, 3, 4, 5 -> {
                if (menu == null) return;
                int index = stage - 1;
                mc.gameMode.handleContainerInput(menu.containerId, menu.getInputGridSlots().get(GRID[index]).index,
                        index, ContainerInput.SWAP, player);
            }
            case 6 -> {
                if (!(menu.getSlot(0).getItem().getItem() instanceof GuideBookItem)) return;
                mc.gameMode.handleContainerInput(menu.containerId, 0, 0, ContainerInput.SWAP, player);
            }
            case 7 -> {
                if (!(main.getItem() instanceof GuideBookItem)) return;
                if (menu.getInputGridSlots().stream().anyMatch(slot -> !slot.getItem().isEmpty()))
                    throw new IllegalStateException("Unconsumed ingredients");
                mc.gui.screen().onClose();
            }
            case 8, 14 -> mc.gameMode.useItem(player, InteractionHand.MAIN_HAND);
            case 9 -> {
                if (screen == null) return;
                screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                        .skip(choice).findFirst().orElseThrow().onPress(null);
            }
            case 10, 15, 17 -> {
                if (screen == null) return;
                Screenshot.grab(mc.gameDirectory, "book-" + age + "-" + stage + ".png",
                        mc.gameRenderer.mainRenderTarget(), 1, result -> Witchery.LOGGER.info("{}", result.getString()));
            }
            case 11, 16, 18 -> {
                screen.onClose();
                if (stage == 16) mc.gameMode.useItem(player, InteractionHand.OFF_HAND);
            }
            case 12 -> player.connection.send(new ServerboundPlayerActionPacket(
                    ServerboundPlayerActionPacket.Action.SWAP_ITEM_WITH_OFFHAND, BlockPos.ZERO, Direction.DOWN));
            case 13 -> mc.reloadResourcePacks().thenRunAsync(() -> reloaded = true, mc);
            case 19 -> {
                var key = WitcheryComponents.GUIDE_BOOKMARK.get();
                var legacy = main.get(DataComponents.CUSTOM_DATA);
                if (legacy == null || legacy.copyTag().getIntOr("CurrentPage", -1) != 2 || main.has(key)
                        || !(ru ? "witchery:oven/heating" : "witchery:oven/jars").equals(String.valueOf(off.get(key))))
                    throw new IllegalStateException("Wrong bookmarks " + main.get(key) + " / " + off.get(key));
                int level = WerewolfPlayer.level(player);
                if (level != (ru ? 2 : 4) || player.experienceLevel != (ru ? 3 : 7))
                    throw new IllegalStateException("Progress changed " + level + "/" + player.experienceLevel);
                Witchery.LOGGER.info("Acceptance passed {} level={} legacy=2 {}", player.getGameProfile().name(), level, off.get(key));
                mc.stop();
            }
        }
        stage++;
        delay = stage == 15 || stage == 17 ? 40 : 15;
    }
}
