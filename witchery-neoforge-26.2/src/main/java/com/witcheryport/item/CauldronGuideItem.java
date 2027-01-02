package com.witcheryport.item;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.WrittenBookItem;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.Level;

/** Read-only reference: symbolic links are resolved to vanilla book page numbers once all pages are known. */
public class CauldronGuideItem extends WrittenBookItem {
    private static final String KEY = "witchery.cauldron_guide.";
    /** The introductory example, in the order shown to the reader. */
    public static final List<String> EXAMPLE = List.of("witchery:ingredient_mandrakeroot", "minecraft:coal", "minecraft:gunpowder");
    record Page(String id, Component title, Component body, List<String> links, List<String> ingredients) {
        Page(String id, String... links) {
            this(id, tr(id + ".title"), id.equals("contents") ? Component.empty()
                    : id.equals("example") ? tr(id + ".text", EXAMPLE.stream().map(CauldronGuideItem::exampleItem).toArray())
                    : tr(id + ".text"), List.of(links), List.of());
        }
    }

    private static final List<Page> PAGES = List.of(
            new Page("contents", "cauldron", "brewing", "capacity", "modifiers", "dispersal", "crafting", "rituals", "example", "ingredients", "bottling", "errors"),
            new Page("cauldron", "heat"),
            new Page("heat", "brewing"),
            new Page("brewing", "sequence", "example"),
            new Page("sequence", "capacity", "errors"),
            new Page("capacity", "capacity2", "ingredients"),
            new Page("capacity2", "capacity3"),
            new Page("capacity3", "capacity4"),
            new Page("capacity4", "example", "modifiers"),
            new Page("modifiers", "strength", "duration", "catalog/modifiers/0"),
            new Page("strength", "duration"),
            new Page("duration", "inversion"),
            new Page("inversion", "targeting"),
            new Page("targeting", "extras"),
            new Page("extras", "dispersal"),
            new Page("dispersal", "clouds", "trigger"),
            new Page("clouds", "extent", "linger"),
            new Page("trigger", "extent"),
            new Page("extent", "linger"),
            new Page("linger", "bottling"),
            new Page("crafting", "craft_example", "rituals", "catalog/recipes/0"),
            new Page("craft_example", "rituals"),
            new Page("rituals", "ritual_power", "ritual_target"),
            new Page("ritual_power", "ritual_target"),
            new Page("ritual_target", "errors", "catalog/targeting/0", "catalog/summons/0"),
            new Page("example", "example_result", "errors"),
            new Page("example_result", "bottling", "ingredients"),
            new Page("ingredients", "capacity", "modifiers", "dispersal", "effects"),
            new Page("effects", "example", "capacity", "catalog/effects/0", "catalog/modifiers/0"),
            new Page("bottling", "skill", "errors"),
            new Page("skill", "yield"),
            new Page("yield", "bottling"),
            new Page("errors", "errors2", "sequence"),
            new Page("errors2", "rituals", "cauldron", "catalog"));
    private static final WrittenBookContent INTRODUCTION = content(false);

    public CauldronGuideItem(Properties properties) {
        super(properties.stacksTo(1).component(DataComponents.WRITTEN_BOOK_CONTENT, INTRODUCTION));
    }

    static Component tr(String id,Object... args) { return Component.translatable(KEY + id.replace('/', '.'), args); }

    private static Component exampleItem(String id) {
        var location = net.minecraft.resources.Identifier.parse(id);
        return Component.translatable(location.toLanguageKey("item"));
    }

    // The brewing registry contains item suppliers that can only be resolved after item registration.
    private static final class Contents {
        private static final WrittenBookContent CURRENT = content(true);
    }

    static boolean hasCatalogue(net.minecraft.world.item.ItemStack stack) {
        return stack.getItem() instanceof CauldronGuideItem
                && Contents.CURRENT.equals(stack.get(DataComponents.WRITTEN_BOOK_CONTENT));
    }

    private static WrittenBookContent content(boolean includeCatalogue) {
        List<Page> definitions = new ArrayList<>(PAGES);
        if (includeCatalogue) definitions.addAll(CauldronCatalogue.pages());
        Map<String, Integer> numbers = new LinkedHashMap<>();
        for (Page page : definitions) {
            if (numbers.putIfAbsent(page.id(), numbers.size() + 1) != null) {
                throw new IllegalStateException("Duplicate guide page " + page.id());
            }
        }
        var pages = new ArrayList<Filterable<Component>>();
        for (Page page : definitions) {
            MutableComponent text = Component.empty().append(page.title().copy().withStyle(ChatFormatting.BOLD));
            if (!page.body().equals(Component.empty())) text.append("\n").append(page.body());
            List<String> links = new ArrayList<>(page.links());
            if (page.id().equals("contents")) {
                if (includeCatalogue) links.add("catalog");
            }
            else links.add("contents");
            for (String target : links) {
                if (!includeCatalogue && target.startsWith("catalog")) continue;
                int number = numbers.get(target);
                text.append("\n").append(definitions.get(number - 1).title().copy().withStyle(style ->
                        style.withClickEvent(new ClickEvent.ChangePage(number)).withColor(ChatFormatting.DARK_BLUE).withUnderlined(true)));
            }
            if (page.id().equals("catalog")) text.append("\n").append(CauldronCatalogueLink.component());
            if (!page.ingredients().isEmpty()) {
                text.withStyle(style -> style.withInsertion(String.join(" ", page.ingredients())));
            }
            pages.add(Filterable.passThrough(text));
        }
        return new WrittenBookContent(Filterable.passThrough("Witches' Brews"), "Witchery", 0, pages, true);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        var book = player.getItemInHand(hand);
        if (player instanceof ServerPlayer serverPlayer && !hasCatalogue(book)) {
            // Old, missing or outdated guide contents are regenerated without touching the stack's name or other data.
            book.set(DataComponents.WRITTEN_BOOK_CONTENT, Contents.CURRENT);
            serverPlayer.containerMenu.broadcastChanges();
        }
        return super.use(level, player, hand);
    }
}
