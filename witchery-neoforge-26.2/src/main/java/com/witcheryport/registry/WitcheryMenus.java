package com.witcheryport.registry;

import com.witcheryport.Witchery;
import com.witcheryport.menu.DistilleryMenu;
import com.witcheryport.menu.LeonardsUrnMenu;
import com.witcheryport.menu.SpinningWheelMenu;
import com.witcheryport.menu.WitchesOvenMenu;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class WitcheryMenus {
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, Witchery.MODID);

    public static final DeferredHolder<MenuType<?>, MenuType<DistilleryMenu>> DISTILLERY = MENUS.register("distillery",
            () -> IMenuTypeExtension.create((id, inventory, buffer) -> new DistilleryMenu(id, inventory)));

    public static final DeferredHolder<MenuType<?>, MenuType<SpinningWheelMenu>> SPINNING_WHEEL = MENUS.register("spinning_wheel",
            () -> IMenuTypeExtension.create((id, inventory, buffer) -> new SpinningWheelMenu(id, inventory)));

    public static final DeferredHolder<MenuType<?>, MenuType<WitchesOvenMenu>> WITCHES_OVEN = MENUS.register("witches_oven",
            () -> IMenuTypeExtension.create((id, inventory, buffer) -> new WitchesOvenMenu(id, inventory)));

    public static final DeferredHolder<MenuType<?>, MenuType<com.witcheryport.menu.BrewBagMenu>> BREW_BAG = MENUS.register("brew_bag",
            () -> IMenuTypeExtension.create((id, inventory, buffer) -> new com.witcheryport.menu.BrewBagMenu(id, inventory)));

    public static final DeferredHolder<MenuType<?>, MenuType<LeonardsUrnMenu>> LEONARDS_URN = MENUS.register("leonards_urn",
            () -> IMenuTypeExtension.create(LeonardsUrnMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<com.witcheryport.menu.PoppetShelfMenu>> POPPET_SHELF = MENUS.register("poppetshelf",
            () -> IMenuTypeExtension.create((id, inventory, buffer) -> new com.witcheryport.menu.PoppetShelfMenu(id, inventory)));

    private WitcheryMenus() {
    }
}
