package com.witcheryport.client.jei;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import mezz.jei.api.runtime.IRecipesGui;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.client.ClientCommandHandler;

final class ScreenJeiProbe {
    private ScreenJeiProbe() {}

    static boolean ready() {
        return WitcheryJeiPlugin.activeRuntime() != null
                && ClientCommandHandler.getDispatcher().getRoot().getChild("witcheryjei") != null;
    }

    static void regressions() throws CommandSyntaxException {
        for (String check : List.of("oven", "distillery", "spinning", "kettle", "cauldron")) {
            MachineScreenClientFixture.require(ClientCommandHandler.getDispatcher().execute(
                    "witcheryjei check " + check, ClientCommandHandler.getSource()) == 1, "category " + check);
        }
    }

    static void checkArea(AbstractContainerScreen<?> screen, MachineScreens machine) {
        var runtime = WitcheryJeiPlugin.activeRuntime();
        var helper = runtime.getScreenHelper();
        var areas = helper.getGuiClickableArea(screen, machine.x + machine.width / 2, machine.y + machine.height / 2).toList();
        MachineScreenClientFixture.require(areas.size() == 1, machine + " has " + areas.size() + " recipe click areas at its indicator");
        var area = areas.getFirst();
        var rect = area.getArea();
        var bounds = new ScreenRectangle(rect.getX(), rect.getY(), rect.getWidth(), rect.getHeight());
        MachineScreenClientFixture.require(bounds.equals(new ScreenRectangle(machine.x, machine.y, machine.width, machine.height)),
                machine + " recipe area bounds " + bounds);
        MachineScreenClientFixture.require(area.isTooltipEnabled(), machine + " recipe tooltip enabled");
        var types = new ArrayList<>();
        area.onClick(runtime.getJeiHelpers().getFocusFactory(), (IRecipesGui) Proxy.newProxyInstance(IRecipesGui.class.getClassLoader(),
                new Class<?>[]{IRecipesGui.class}, (proxy, method, arguments) -> {
                    if (method.getName().equals("showTypes")) types.addAll((List<?>) arguments[0]);
                    return null;
                }));
        var expected = runtime.getRecipeManager().getRecipeType(Identifier.fromNamespaceAndPath("witchery", machine.category)).orElseThrow();
        MachineScreenClientFixture.require(types.equals(List.of(expected)), machine + " targets " + types);
        MachineScreenClientFixture.require(helper.getGuiClickableArea(screen, machine.x - 1, machine.y).findAny().isEmpty(),
                machine + " first pixel left is outside");
        MachineScreenClientFixture.require(helper.getGuiClickableArea(screen, machine.x + machine.width, machine.y).findAny().isEmpty(),
                machine + " first pixel right is outside");
        for (var slot : screen.getMenu().slots) {
            MachineScreenClientFixture.require(!bounds.overlaps(new ScreenRectangle(slot.x - 1, slot.y - 1, 18, 18)),
                    machine + " slot overlaps recipe area");
        }
    }

    static boolean isParent(AbstractContainerScreen<?> screen) {
        return WitcheryJeiPlugin.activeRuntime().getRecipesGui().getParentScreen().orElse(null) == screen;
    }
}
