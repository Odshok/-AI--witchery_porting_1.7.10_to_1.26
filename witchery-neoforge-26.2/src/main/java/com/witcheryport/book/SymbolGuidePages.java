package com.witcheryport.book;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeMap;
import com.witcheryport.infusion.BranchSymbols;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/** A reader-specific reference, generated directly from the branch's dispatch registry. */
final class SymbolGuidePages {
    private static final String LANG = "witchery.guide.symbols.";
    private SymbolGuidePages() {}

    private static TreeMap<Integer,List<BranchSymbols.Gesture>> catalogue() {
        var groups = new TreeMap<Integer,List<BranchSymbols.Gesture>>();
        for (var gesture : BranchSymbols.gestures()) if (gesture.glyph().visibleInBook())
            groups.computeIfAbsent(gesture.glyph().id(), id -> new ArrayList<>()).add(gesture);
        return groups;
    }
    static List<Identifier> legacyOrder() {
        var keys = new ArrayList<Identifier>();
        keys.add(key("intro"));
        catalogue().keySet().forEach(id -> keys.add(key(Integer.toString(id))));
        return keys;
    }
    static List<GuideBook.Page> pages(ServerPlayer reader) {
        var pages = new ArrayList<GuideBook.Page>();
        pages.add(new GuideBook.Page(key("intro"),tr("intro.title"),tr("intro.text"),List.of(),List.of()));
        for (var entry : catalogue().entrySet()) {
            int id = entry.getKey();
            var gestures = entry.getValue();
            var first = gestures.getFirst().glyph();
            MutableComponent body = Component.empty();
            line(body,tr("effect."+id));
            line(body,tr(first.effect() instanceof BranchSymbols.ProjectileEffect || id >= 43 && id <= 46 ? "projectile" : "direct"));
            line(body,tr(first.effect().infernalOnly() ? "requires_infernal" : "requires_infusion"));
            if (first.effect().knowledge() != null) {
                var quote = BranchSymbols.quote(reader, first);
                line(body,tr("knowledge."+first.effect().knowledge()));
                line(body,tr(quote.learned() ? "learned" : "not_learned"));
                if (quote.cooldownSeconds() > 0) line(body,tr("cooldown",quote.cooldownSeconds()));
            }
            var current = BranchSymbols.quote(reader,first);
            line(body,tr("access."+current.access().name().toLowerCase(Locale.ROOT)));
            if (!current.hasRequiredBrew()) line(body,tr("urn_empty"));
            int lastStrength = 0;
            for (var gesture : gestures) {
                var glyph = gesture.glyph();
                if (lastStrength != glyph.strength()) {
                    lastStrength = glyph.strength();
                    var quote = BranchSymbols.quote(reader,glyph);
                    line(body,tr("strength",glyph.strength(),quote.nominalCost(),quote.strength(),quote.cost()));
                    if (glyph.strength() > 1) line(body,tr("access."+quote.access().name().toLowerCase(Locale.ROOT)));
                }
                line(body,Component.literal(arrows(gesture.strokes())));
            }
            pages.add(new GuideBook.Page(key(Integer.toString(id)),tr("title",id,tr("name."+id)),tr("body",body),List.of(),List.of()));
        }
        return pages;
    }
    /** A linear, numbered diagram avoids ambiguity when strokes repeat or retrace a path. */
    private static String arrows(String strokes) {
        StringBuilder text = new StringBuilder();
        for (int i=0;i<strokes.length();i++) {
            if (i>0) text.append(' ');
            text.append(i+1).append(switch(strokes.charAt(i)) {
                case 'U' -> '↑'; case 'D' -> '↓'; case 'L' -> '←'; case 'R' -> '→';
                default -> throw new IllegalArgumentException(strokes);
            });
        }
        return text.toString();
    }
    private static void line(MutableComponent body, Component text) {
        if (!body.getSiblings().isEmpty()) body.append("\n");
        body.append(text);
    }
    private static Component tr(String id,Object... args) { return Component.translatable(LANG+id,args); }
    private static Identifier key(String path) { return GuideBook.key("symbols/"+path); }
}