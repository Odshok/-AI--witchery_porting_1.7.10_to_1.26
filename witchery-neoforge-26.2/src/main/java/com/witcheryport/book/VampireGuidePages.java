package com.witcheryport.book;

import java.util.ArrayList;
import java.util.List;

import com.witcheryport.item.VampireBookItem;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

final class VampireGuidePages {
    private static final String LANG = "witchery.guide.vampire.";
    private static final List<Entry> ENTRIES = List.of(
            new Entry("ritual1", 0), new Entry("ritual2", 0), new Entry("ritual3", 0),
            new Entry("ritual4", 0), new Entry("ritual5", 0),
            new Entry("transfix", 1), new Entry("knockback", 2), new Entry("speed", 3),
            new Entry("resistsun", 4), new Entry("smashstone", 5), new Entry("bats", 6),
            new Entry("mesmerize", 7), new Entry("maker", 8), new Entry("maker2", 8),
            new Entry("finalpowers", 9));

    private VampireGuidePages() {}

    static List<GuideBook.Page> pages(ItemStack stack) {
        int restored = VampireBookItem.pages(stack);
        List<GuideBook.Page> result = new ArrayList<>();
        for (Entry entry : ENTRIES) {
            if (entry.required() > restored) break;
            String name = LANG + entry.id();
            Component text = entry.id().equals("ritual1")
                    ? Component.translatable(name + ".text", restored, VampireBookItem.MAX_PAGES)
                    : Component.translatable(name + ".text");
            result.add(new GuideBook.Page(GuideBook.key("vampire/" + entry.id()), Component.translatable(name + ".title"),
                    text, List.of(), List.of()));
        }
        return result;
    }

    private record Entry(String id, int required) {}
}
