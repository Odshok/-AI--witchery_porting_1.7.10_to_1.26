package com.witcheryport.book;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Comparator;

import com.witcheryport.ritual.Circle;
import com.witcheryport.ritual.RiteRegistry;
import com.witcheryport.ritual.RiteState;
import com.witcheryport.ritual.Ritual;
import com.witcheryport.ritual.Sacrifice;


import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** An independent reference assembled from the executable ritual definitions. */
final class RiteGuidePages {
    private static final String LANG = "witchery.guide.rites.";
    // Historical catalogue groups; equal groups retain ascending ritual ID order.
    private static final int[] GROUP = {0,0,1,3,4,5,6,7,8,9,10,11,12,13,14,15,16,17,18,19,20,23,24,25,26,27,28,31,32,33,34,35,36,30,2,21,22,37,38,39,29,1,2,22,36,0,20,20,48,49,35,20,48,49,1,30,50,35,20,48,49,35,48,49,22,12,38,4,7,7,22,22,22,22,22,22,22,13,48,49,35,35,36,1,1,1,1,26,1,1,1,5,48,49,49,35,28};
    private static final Map<Integer, Integer> COVEN = Map.of(65, 2, 64, 4, 68, 3, 66, 1, 87, 1, 92, 6, 93, 6, 94, 6);
    private RiteGuidePages() {}

    static boolean visible(int id) { return !(id >= 71 && id <= 76) && id != 85 && id != 86; }
    static List<Ritual> publicRites() {
        return RiteRegistry.all().stream().filter(r -> visible(r.id()))
                .sorted(Comparator.comparingInt((Ritual r) -> r.id() < GROUP.length ? GROUP[r.id()] : Integer.MAX_VALUE)
                        .thenComparingInt(Ritual::id)).toList();
    }
    static List<Identifier> legacyOrder() {
        var keys = new ArrayList<Identifier>();
        keys.add(key("intro"));
        publicRites().forEach(r -> keys.add(key(Integer.toString(r.id()))));
        return keys;
    }
    static List<GuideBook.Page> pages(ServerPlayer reader) {
        var pages = new ArrayList<GuideBook.Page>();
        pages.add(new GuideBook.Page(key("intro"), tr("intro.title"), tr("intro.text"), List.of(), List.of(), 0));
        pages.add(new GuideBook.Page(key("wolf"), tr("wolf.title"), tr("wolf.text", com.witcheryport.werewolf.WolfTrials.required(5), com.witcheryport.werewolf.WolfTrials.required(6), com.witcheryport.werewolf.WolfTrials.required(7), com.witcheryport.werewolf.WolfTrials.required(8)), List.of(), List.of(), 0));
        for (var rite : publicRites()) pages.add(page(rite, reader));
        return pages;
    }
    static GuideBook.Page page(Ritual rite, ServerPlayer reader) {
        var body = Component.empty();
        if (rite.circles().isEmpty()) line(body, tr("any_ring"));
        for (Circle ring : rite.circles()) {
            var colour = ring.white() == ring.size() ? tr("white") : ring.blue() == ring.size() ? tr("blue") : ring.red() == ring.size() ? tr("red") : tr("mixed", ring.white(), ring.blue(), ring.red());
            line(body, tr("ring", ring.size(), colour));
        }
        var icons = new ArrayList<ItemStack>();
        describe(rite.sacrifice(), body, icons);
        for (var trait : rite.traits()) line(body, tr("trait." + trait.name().toLowerCase(java.util.Locale.ROOT)));
        if (COVEN.containsKey(rite.id())) line(body, tr("coven", COVEN.get(rite.id())));
        if (rite.id() == 92 || rite.id() == 93) line(body, tr("moon_cat"));
        if (rite.id() == 94) line(body, tr("cat"));
        if (rite.id() == 93) line(body, tr("cure_limit"));
        if (rite.id() == 64) line(body, tr("trait.only_overworld"));
        if (rite.id() == 44 && reader != null && !RiteState.recoveryAllowed(reader.level())) line(body, tr("disabled"));
        if (rite.id() == 70 || rite.id() == 84) {
            // Hidden equivalents are described with their actual replacement ingredients.
            for (var variant : RiteRegistry.all()) {
                if (rite.id() == 70 && variant.id() >= 71 && variant.id() <= 76 || rite.id() == 84 && (variant.id() == 85 || variant.id() == 86)) {
                    var replacement = firstItem(variant.sacrifice());
                    if (replacement != null) line(body, tr("variant", variant.id(), replacement.getHoverName()));
                }
            }
        }
        return new GuideBook.Page(key(Integer.toString(rite.id())), tr("title", Component.translatable(rite.name()), rite.id()),
                tr("body", body), icons, List.of(), layout(rite));
    }
    static int layout(Ritual rite) {
        int result = 0;
        for (var ring : rite.circles()) {
            int index = switch (ring.size()) { case 16 -> 0; case 28 -> 1; case 40 -> 2; default -> throw new IllegalStateException("Unsupported ring size"); };
            int kind = ring.white() == ring.size() ? 1 : ring.blue() == ring.size() ? 2 : ring.red() == ring.size() ? 3 : 4;
            result |= kind << (index * 3);
        }
        return result;
    }
    private static ItemStack firstItem(Sacrifice sacrifice) {
        if (sacrifice instanceof Sacrifice.Items i && !i.items().isEmpty()) return new ItemStack(i.items().getFirst());
        if (sacrifice instanceof Sacrifice.All a) for (var part : a.parts()) { var item = firstItem(part); if (item != null) return item; }
        return null;
    }
    private static void describe(Sacrifice sacrifice, MutableComponent body, List<ItemStack> icons) {
        switch (sacrifice) {
            case Sacrifice.Items required -> {
                for (var item : required.items()) {
                    var stack = new ItemStack(item);
                    icons.add(stack);
                    line(body, tr("offering", stack.getHoverName()));
                    if (item instanceof com.witcheryport.item.TaglockKitItem) line(body, tr("taglock"));
                }
            }
            case Sacrifice.OptionalItem optional -> line(body, tr("optional", new ItemStack(optional.item()).getHoverName()));
            case Sacrifice.Living living -> line(body, tr("living", living.type().getDescription()));
            case Sacrifice.Power power -> line(body, tr("power", (int) power.amount()));
            case Sacrifice.All all -> all.parts().forEach(part -> describe(part, body, icons));
            default -> throw new IllegalStateException("Unknown offering: " + sacrifice.getClass());
        }
    }
    private static void line(MutableComponent body, Component line) {
        if (!body.getSiblings().isEmpty()) body.append("\n");
        body.append(line);
    }
    private static Component tr(String id, Object... args) { return Component.translatable(LANG + id, args); }
    private static Identifier key(String path) { return GuideBook.key("rites/" + path); }
}