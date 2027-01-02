package com.witcheryport.client.jei;

import java.util.List;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.witcheryport.Witchery;
import com.witcheryport.menu.DistilleryMenu;
import com.witcheryport.menu.SpinningWheelMenu;
import com.witcheryport.menu.WitchesOvenMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = Witchery.MODID, value = Dist.CLIENT)
public final class MachineScreenClientFixture {
    private static final MachineScreens[] MACHINES = MachineScreens.values();
    private static final boolean JEI = ModList.get().isLoaded("jei");
    private static int run;
    private static int step;
    private static int ticks;
    private static int totalTicks;
    private static int originalWidth;
    private static int openAttempts;
    private static int waitingForMenu;
    private static String screenshot;
    private static MachineScreens hoverTarget;
    private static boolean capturing;
    private static boolean finished;
    private static AbstractContainerScreen<?> machineScreen;
    private static List<ItemStack> contents;
    private static ItemStack carried;
    private static ItemStack input;
    private static int inventoryBeforeShift;
    private static int progressBefore;

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) throws CommandSyntaxException {
        var client = Minecraft.getInstance();
        if (client.player == null || finished || screenshot != null) return;
        require(++totalTicks < 1600, "test timed out at machine " + run + ", step " + step);
        if (JEI && !ScreenJeiProbe.ready()) return;
        if (++ticks < 5) return;
        ticks = 0;
        if (run == 2 * MACHINES.length) {
            if (JEI) ScreenJeiProbe.regressions();
            finished = true;
            Witchery.LOGGER.info("Machine screens check passed (JEI={}, 3 empty and 3 working, resized window, cursor and slot clicks)", JEI);
            client.stop();
            return;
        }
        var machine = MACHINES[run % MACHINES.length];
        boolean working = run >= MACHINES.length;
        var pos = machine.position(working);
        if (step == 0) {
            if (client.gui.screen() != null || client.player.distanceToSqr(Vec3.atCenterOf(pos)) > 20
                    || client.level.isEmptyBlock(pos)) return;
            if (run == 0) originalWidth = client.getWindow().getGuiScaledWidth();
            if (run == MACHINES.length) client.getWindow().setWindowed(1100, 800);
            client.gameMode.useItemOn(client.player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
            waitingForMenu = 0;
            require(++openAttempts <= 5, "server did not open the " + machine + " menu at " + pos);
            step++;
            return;
        }
        if (step == 1) {
            if (!(client.gui.screen() instanceof AbstractContainerScreen<?> screen)) {
                if (++waitingForMenu >= 4) step = 0;
                return;
            }
            var menu = screen.getMenu();
            if (working && (progress(menu) < 1 || menu.getSlot(0).getItem().isEmpty())) return;
            require(working == (progress(menu) > 0) && menu.slots.size() == machine.machineSlots + 36,
                    "expected machine and progress: " + machine);
            if (working) require(screen.width != originalWidth, "window resized before working screens");
            if (JEI) ScreenJeiProbe.checkArea(screen, machine);
            machineScreen = screen;
            slotClick(menu.slots.getLast(), false);
            step++;
            return;
        }
        var menu = machineScreen.getMenu();
        switch (step++) {
            case 2 -> {
                carried = menu.getCarried().copy();
                require(carried.is(Items.STICK) && carried.getCount() == 3, "pick up cursor stack from adjacent inventory");
                contents = contents(menu);
                mouse(machineScreen, machine.x + machine.width, machine.y + 2, false);
                verifyReturned(client, menu);
                // JEI's click areas deliberately leave normal container input alone while carrying a stack.
                mouse(machineScreen, machine.x + machine.width / 2, machine.y + machine.height / 2, false);
                verifyReturned(client, menu);
                slotClick(menu.slots.getLast(), false);
            }
            case 3 -> {
                require(menu.getCarried().isEmpty() && ItemStack.matches(menu.slots.getLast().getItem(), carried), "return the cursor stack");
                carried = menu.getCarried().copy();
                contents = contents(menu);
                progressBefore = progress(menu);
                if (JEI && working) {
                    hoverTarget = machine;
                    screenshot = machine.name().toLowerCase(java.util.Locale.ROOT) + "-hover.png";
                }
            }
            case 4 -> {
                mouse(machineScreen, machine.x + machine.width, machine.y + 2, false);
                verifyReturned(client, menu);
                mouse(machineScreen, machine.x + machine.width / 2, machine.y + machine.height / 2, false);
                verifyClick(client, machine, working, "center");
            }
            case 5 -> {
                closeRecipes(client);
                verifyReturned(client, menu);
                mouse(machineScreen, machine.x + machine.width - 1, machine.y + machine.height - 1, false);
                verifyClick(client, machine, false, "inner edge");
            }
            case 6 -> {
                closeRecipes(client);
                verifyReturned(client, menu);
                if (!working) {
                    next(machine, false);
                    return;
                }
                require(progress(menu) > progressBefore, machine + " keeps running during navigation");
                input = menu.getSlot(0).getItem().copy();
                require(!input.isEmpty(), machine + " working input");
                slotClick(menu.getSlot(0), false);
            }
            case 7 -> {
                require(menu.getSlot(0).getItem().isEmpty() && ItemStack.matches(menu.getCarried(), input), machine + " normal input click");
                slotClick(menu.getSlot(0), false);
            }
            case 8 -> {
                require(ItemStack.matches(menu.getSlot(0).getItem(), input) && menu.getCarried().isEmpty(), machine + " put input back");
                inventoryBeforeShift = inventoryCount(menu, machine);
                slotClick(menu.getSlot(0), true);
            }
            case 9 -> {
                require(menu.getSlot(0).getItem().isEmpty() && menu.getCarried().isEmpty()
                        && inventoryCount(menu, machine) == inventoryBeforeShift + input.getCount(), machine + " shift-click moves input to inventory");
                next(machine, true);
            }
            default -> throw new IllegalStateException("Unexpected screen fixture step");
        }
    }

    private static void verifyClick(Minecraft client, MachineScreens machine, boolean capture, String point) {
        if (JEI) {
            require(client.gui.screen() != machineScreen && ScreenJeiProbe.isParent(machineScreen), machine + " opens recipes at " + point);
            if (capture) screenshot = machine.name().toLowerCase(java.util.Locale.ROOT) + ".png";
        } else {
            verifyReturned(client, machineScreen.getMenu());
        }
    }

    private static void closeRecipes(Minecraft client) {
        if (JEI) client.gui.screen().onClose();
    }

    private static void verifyReturned(Minecraft client, AbstractContainerMenu menu) {
        require(client.gui.screen() == machineScreen && client.player.containerMenu == menu, "the same machine menu stays open");
        require(ItemStack.listMatches(contents, contents(menu)) && ItemStack.matches(carried, menu.getCarried()),
                "machine and player slots and cursor stay intact");
    }

    private static List<ItemStack> contents(AbstractContainerMenu menu) {
        return menu.slots.stream().map(slot -> slot.getItem().copy()).toList();
    }

    private static int inventoryCount(AbstractContainerMenu menu, MachineScreens machine) {
        return menu.slots.subList(machine.machineSlots, menu.slots.size()).stream().map(Slot::getItem)
                .filter(stack -> ItemStack.isSameItemSameComponents(stack, input)).mapToInt(ItemStack::getCount).sum();
    }

    private static void slotClick(Slot slot, boolean shift) {
        mouse(machineScreen, slot.x + 8, slot.y + 8, shift);
    }

    private static void mouse(AbstractContainerScreen<?> screen, int x, int y, boolean shift) {
        var click = new MouseButtonEvent(screen.getLeftPos() + x, screen.getTopPos() + y,
                new MouseButtonInfo(GLFW.GLFW_MOUSE_BUTTON_LEFT, shift ? GLFW.GLFW_MOD_SHIFT : 0));
        if (!NeoForge.EVENT_BUS.post(new ScreenEvent.MouseButtonPressed.Pre(screen, click, false)).isCanceled()) {
            screen.mouseClicked(click, false);
        }
        Screen current = Minecraft.getInstance().gui.screen();
        if (current != null && !NeoForge.EVENT_BUS.post(new ScreenEvent.MouseButtonReleased.Pre(current, click)).isCanceled()) {
            current.mouseReleased(click);
        }
    }

    private static void next(MachineScreens machine, boolean working) {
        Witchery.LOGGER.info("Machine screen {} passed (working={}, JEI={})", machine, working, JEI);
        machineScreen.onClose();
        machineScreen = null;
        openAttempts = 0;
        run++;
        step = 0;
    }

    private static int progress(AbstractContainerMenu menu) {
        return switch (menu) {
            case WitchesOvenMenu oven -> oven.getCookTime();
            case DistilleryMenu distillery -> distillery.getCookTime();
            case SpinningWheelMenu wheel -> wheel.getCookTime();
            default -> throw new IllegalStateException("Unexpected menu " + menu);
        };
    }

    @SubscribeEvent
    static void hover(ScreenEvent.Render.Foreground event) {
        var target = hoverTarget;
        if (target == null || event.getScreen() != machineScreen) return;
        hoverTarget = null;
        int x = machineScreen.getLeftPos() + target.x + target.width / 2;
        int y = machineScreen.getTopPos() + target.y + target.height / 2;
        // Feed JEI's normal foreground listener the test coordinates without moving the system pointer.
        NeoForge.EVENT_BUS.post(new ScreenEvent.Render.Foreground(machineScreen, event.getGuiGraphics(), x, y, event.getPartialTick()));
    }

    @SubscribeEvent
    static void frame(RenderFrameEvent.Post event) {
        if (screenshot == null || capturing || hoverTarget != null) return;
        capturing = true;
        var client = Minecraft.getInstance();
        Screenshot.grab(client.gameDirectory, screenshot, client.gameRenderer.mainRenderTarget(), 1,
                message -> client.execute(() -> {
                    Witchery.LOGGER.info("{}", message.getString());
                    screenshot = null;
                    capturing = false;
                }));
    }

    static void require(boolean passed, String message) {
        if (!passed) throw new IllegalStateException(message);
    }
}
