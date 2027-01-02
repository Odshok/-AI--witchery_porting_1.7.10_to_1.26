package com.witcheryport.registry;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.witcheryport.item.LeonardsUrnItem;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;

/** Tests the actual Minecraft tab output, not the ordering helper. */
public final class CreativeTabSelfTest {
    private CreativeTabSelfTest() {}

    public static int run(CommandSourceStack source) {
        try {
            var level = source.getLevel();
            var tab = WitcheryCreativeTabs.MAIN.get();
            CreativeModeTabs.tryRebuildTabContents(level.enabledFeatures(), false, level.registryAccess());
            var items = List.copyOf(tab.getDisplayItems());
            var search = List.copyOf(CreativeModeTabs.searchTab().getDisplayItems());
            var ids = items.stream().map(CreativeTabSelfTest::id).toList();
            var books = List.of("ingredient_bookherbology", "ingredient_bookoven", "ingredient_bookdistilling",
                    "ingredient_bookinfusions", "ingredient_bookburning", "ingredient_bookcirclemagic", "ingredient_bookwands",
                    "ingredient_bookbiomes", "bookbiomes2", "cauldronbook", "vampirebook");
            require(ids.size() >= books.size() && ids.subList(0, books.size()).equals(books), "guide books must form the first group");
            var hidden = Set.of("dreamcatcher", "spiritportal", "tormentportal", "force", "wallgen", "tormentstone", "clever",
                    "placeditem", "light", "mirrorblock2", "coffinblock", "shadedglass_active", "circle",
                    "circleglyphritual", "circleglyphotherwhere", "circleglyphinfernal", "witchwooddoubleslab", "icedoubleslab", "snowdoubleslab");
            for (String name : hidden) {
                require(!ids.contains(name) && search.stream().noneMatch(s -> isWitchery(s) && id(s).equals(name)), "technical item exposed: " + name);
            }
            for (var entry : WitcheryItems.ALL.entrySet()) {
                long count = items.stream().filter(s -> s.is(entry.getValue().get())).count();
                int expected = hidden.contains(entry.getKey()) ? 0 : entry.getKey().equals("leonardsurn") ? 4 : 1;
                require(count == expected, "wrong number of variants: " + entry.getKey() + " = " + count);
            }
            var urns = items.stream().filter(s -> s.getItem() instanceof LeonardsUrnItem).toList();
            require(urns.stream().map(LeonardsUrnItem::capacity).toList().equals(List.of(1, 2, 3, 4)), "urn capacities/order");
            for (var urn : urns) require(LeonardsUrnItem.contents(urn).size() == LeonardsUrnItem.capacity(urn), "urn slot count");
            for (int i = 0; i < items.size(); i++) {
                var stack = items.get(i);
                require(stack.getCount() == 1, "not a single creative stack: " + id(stack));
                for (int k = 0; k < i; k++) require(!ItemStack.isSameItemSameComponents(stack, items.get(k)), "duplicate stack: " + id(stack));
                require(search.stream().anyMatch(s -> ItemStack.isSameItemSameComponents(stack, s)), "missing in global search: " + id(stack));
            }
            var eggs = items.stream().filter(s -> s.getItem() instanceof SpawnEggItem).toList();
            require(eggs.size() == 32 && items.subList(items.size() - eggs.size(), items.size()).equals(eggs), "eggs must form the last group");
            for (String base : List.of("witchwood", "witchlog", "witchleaves", "witchsapling", "witchwoodslab")) {
                int start = ids.indexOf(base);
                require(start >= 0 && ids.subList(start, start + 3).equals(List.of(base, base + "_alder", base + "_hawthorn")), "wood family split: " + base);
            }
            CreativeModeTabs.tryRebuildTabContents(level.enabledFeatures(), true, level.registryAccess());
            var rebuilt = new ArrayList<>(tab.getDisplayItems());
            require(items.size() == rebuilt.size(), "size changed after rebuild");
            for (int i = 0; i < items.size(); i++) require(ItemStack.isSameItemSameComponents(items.get(i), rebuilt.get(i)), "order/components changed after rebuild: " + i);
            source.sendSuccess(() -> Component.literal("Creative tab selftest PASS: " + items.size() + " stacks, 11 books, 32 eggs, 4 urns, global search and rebuild"), false);
            return 1;
        } catch (RuntimeException | AssertionError failure) {
            source.sendFailure(Component.literal("Creative tab selftest FAIL: " + failure.getMessage()));
            return 0;
        }
    }

    private static String id(ItemStack stack) { return BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath(); }
    private static boolean isWitchery(ItemStack stack) { return BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace().equals("witchery"); }
    private static void require(boolean condition, String message) { if (!condition) throw new IllegalStateException(message); }
}
