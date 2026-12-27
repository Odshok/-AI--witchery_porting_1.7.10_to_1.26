package com.witcheryport.registry;

import com.witcheryport.Witchery;
import com.witcheryport.item.LeonardsUrnItem;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class WitcheryCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Witchery.MODID);

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN = TABS.register("witchery", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.witchery"))
            .icon(() -> WitcheryItems.ALL.get("kettle").get().getDefaultInstance())
            // the dream catcher is only made by hanging a dream weaver (legacy registerWithCreateTab = false)
            .displayItems((parameters, output) -> WitcheryItems.ALL.forEach((name, item) -> {
                // legacy double slab items are not listed either: a double slab is two slabs placed on each other
                if (!name.equals("dreamcatcher") && !name.equals("spiritportal") && !name.equals("force")
                        && !name.equals("wallgen") && !name.equals("tormentstone") && !name.equals("clever") && !name.endsWith("doubleslab")) {
                    output.accept(item.get());
                }
                if (item.get() instanceof LeonardsUrnItem urn) {
                    for (int capacity = 2; capacity <= LeonardsUrnItem.MAX_SLOTS; capacity++) {
                        var stack = urn.getDefaultInstance();
                        stack.set(WitcheryComponents.URN_CAPACITY.get(), capacity);
                        output.accept(stack);
                    }
                }
            }))
            .build());

    private WitcheryCreativeTabs() {
    }
}
