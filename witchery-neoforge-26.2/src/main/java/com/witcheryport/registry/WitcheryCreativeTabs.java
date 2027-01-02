package com.witcheryport.registry;

import java.util.Comparator;
import java.util.List;
import java.util.Set;

import com.witcheryport.Witchery;
import com.witcheryport.item.LeonardsUrnItem;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class WitcheryCreativeTabs {
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Witchery.MODID);

    // Independent browsing order: start with learning, then gathering and crafting; eggs are last.
    private static final List<String> BOOKS = List.of("ingredient_bookherbology", "ingredient_bookoven", "ingredient_bookdistilling",
            "ingredient_bookinfusions", "ingredient_bookburning", "ingredient_bookcirclemagic", "ingredient_bookwands",
            "ingredient_bookbiomes", "bookbiomes2", "cauldronbook", "vampirebook");
    private static final Set<String> HIDDEN = Set.of("dreamcatcher", "spiritportal", "tormentportal", "force", "wallgen", "tormentstone", "clever",
            "placeditem", "light", "mirrorblock2", "coffinblock", "shadedglass_active", "circle",
            "circleglyphritual", "circleglyphotherwhere", "circleglyphinfernal");
    private static final Set<String> MACHINES = Set.of("altar", "kettle", "cauldron", "witchesovenidle", "distilleryidle", "fumefunnel",
            "filteredfumefunnel", "spinningwheel", "brazier", "poppetshelf", "crystalball", "silvervat", "bloodcrucible", "daylightcollector", "wolfaltar");

    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MAIN = TABS.register("witchery", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.witchery"))
            // Keep the existing port's icon rather than copying the old game's presentation.
            .icon(() -> WitcheryItems.ALL.get("kettle").get().getDefaultInstance())
            .withTabsBefore(CreativeModeTabs.INGREDIENTS)
            .displayItems((parameters, output) -> WitcheryItems.ALL.keySet().stream()
                    .filter(name -> !HIDDEN.contains(name) && !name.endsWith("doubleslab"))
                    .sorted(Comparator.comparingInt(WitcheryCreativeTabs::group)
                            .thenComparingInt(name -> BOOKS.indexOf(name))
                            .thenComparing(Comparator.naturalOrder()))
                    .forEach(name -> {
                        var item = WitcheryItems.ALL.get(name).get();
                        output.accept(item);
                        if (item instanceof LeonardsUrnItem urn) {
                            for (int capacity = 2; capacity <= LeonardsUrnItem.MAX_SLOTS; capacity++) {
                                var stack = urn.getDefaultInstance();
                                stack.set(WitcheryComponents.URN_CAPACITY.get(), capacity);
                                output.accept(stack);
                            }
                        }
                    }))
            .build());

    private static int group(String name) {
        if (BOOKS.contains(name)) return 0;
        if (name.startsWith("seeds") || name.equals("garlic") || name.startsWith("witchsapling")) return 1;
        if (MACHINES.contains(name)) return 2;
        if (name.startsWith("ingredient_")) return 3;
        if (WitcheryItems.isClothing(name)) return 4;
        if (name.endsWith("_spawn_egg")) return 7;
        if (WitcheryBlocks.ALL.containsKey(name) || name.startsWith("witchwood") || name.startsWith("witchlog")
                || name.startsWith("witchleaves")) return 6;
        return 5;
    }

    private WitcheryCreativeTabs() {}
}
