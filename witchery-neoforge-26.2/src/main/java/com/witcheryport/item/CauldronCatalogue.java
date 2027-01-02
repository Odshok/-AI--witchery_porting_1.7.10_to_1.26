package com.witcheryport.item;

import static com.witcheryport.item.CauldronGuideItem.tr;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.IntStream;

import com.witcheryport.brew.BrewAction;
import com.witcheryport.brew.BrewRitual;
import com.witcheryport.brew.Brewing;
import com.witcheryport.brew.EffectLevels;
import com.witcheryport.brew.EffectModifiers;
import com.witcheryport.brew.ImpactModifiers;
import com.witcheryport.item.CauldronGuideItem.Page;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** Presentation of the effective brewing actions and ritual variants. */
public final class CauldronCatalogue {
    private static final List<String> SECTIONS = List.of("effects", "modifiers", "recipes", "summons", "targeting");
    private static final int INDEX_ROWS = 4;

    private CauldronCatalogue() {}

    static List<Page> pages() {
        Map<String, List<Page>> sections = new LinkedHashMap<>();
        SECTIONS.forEach(section -> sections.put(section, new ArrayList<>()));
        for (BrewAction action : Brewing.allActions()) {
            switch (action) {
                case BrewRitual.Action ritual when !ritual.recipes().isEmpty() -> {
                    var entries = sections.get(ritual.kind == BrewRitual.Kind.SUMMON ? "summons" : "recipes");
                    for (var recipe : ritual.recipes()) entries.addAll(recipePages(ritual, recipe));
                }
                case BrewRitual.Action ritual -> sections.get("targeting").add(ingredient(ritual));
                default -> sections.get(action.isEffect() ? "effects" : "modifiers").add(ingredient(action));
            }
        }
        List<String> links = new ArrayList<>(SECTIONS.stream().map(section -> "catalog/" + section + "/0").toList());
        links.add("catalog/setup");
        links.add("catalog/references");
        List<Page> result = new ArrayList<>();
        result.add(new Page("catalog", tr("catalog.title"), Component.empty(), links, List.of()));
        result.add(new Page("catalog/setup", "ritual_power"));
        result.add(new Page("catalog/references", "catalog/compass", "catalog/divination", "ingredient/witchery:biomenote"));
        result.add(new Page("catalog/compass", "catalog/references"));
        result.add(new Page("catalog/seasons", "catalog/references"));
        result.add(new Page("catalog/divination", "catalog/references"));

        sections.forEach((section, entries) -> {
            List<String> targets = entries.stream().filter(page -> !page.ingredients().isEmpty()).map(Page::id).toList();
            String prefix = "catalog/" + section + "/";
            for (int start = 0; start < targets.size(); start += INDEX_ROWS) {
                int index = start / INDEX_ROWS;
                var indexLinks = new ArrayList<>(targets.subList(start, Math.min(start + INDEX_ROWS, targets.size())));
                if (start + INDEX_ROWS < targets.size()) indexLinks.add(prefix + (index + 1));
                indexLinks.add("catalog");
                Component heading = index == 0 ? tr("catalog." + section) : tr("catalog.more", index + 1);
                result.add(new Page(prefix + index, heading, Component.empty(), indexLinks, List.of()));
            }
            result.addAll(entries);
        });
        return result;
    }

    /** Page indices stay in book order. An exact registry ID matches every use as an input or catalyst. */
    public static List<Integer> findPages(List<Component> pages, String query) {
        String term = query.strip().toLowerCase(Locale.ROOT);
        if (term.isEmpty()) return List.of();
        boolean qualified = term.contains(":");
        return IntStream.range(0, pages.size()).filter(index -> {
            String ingredients = pages.get(index).getStyle().getInsertion();
            if (ingredients == null) return false;
            for (String id : ingredients.split(" ")) {
                if (qualified ? id.equals(term) : id.substring(id.indexOf(':') + 1).contains(term)) return true;
            }
            return false;
        }).boxed().toList();
    }

    private static Page ingredient(BrewAction action) {
        Component title = item(action.key).getHoverName();
        MutableComponent info = Component.empty();
        String guide = "modifiers";
        if (action.isEffect()) {
            guide = "effects";
            if (action.name instanceof BrewAction.Part name) {
                info.append(Component.translatable(name.key())).append("\n");
                if (!name.key().equals(name.invertedKey())) {
                    info.append(tr("catalog.inverted", Component.translatable(name.invertedKey()))).append("\n");
                }
            }
            var capacity = new EffectLevels();
            capacity.increaseIf(Integer.MAX_VALUE, Integer.MAX_VALUE);
            action.augmentLevels(capacity);
            info.append(tr("catalog.slots", capacity.used()));
            if (action.key.equals("witchery:biomenote")) {
                info.append("\n").append(tr("catalog.seasons_short"));
                guide = "catalog/seasons";
            }
        } else if (action instanceof BrewRitual.Action ritual) {
            guide = "ritual_target";
            info.append(tr(ritual.kind == BrewRitual.Kind.TRIGGER ? "catalog.trigger" : "catalog.taglock"));
        } else {
            info.append(modifier(action));
            if (action.createsSplash() || action instanceof BrewAction.Impact) guide = "dispersal";
        }
        info.append("\n").append(tr("catalog.power", action.power));
        return new Page("ingredient/" + action.key, title, info, List.of(guide, "catalog"), List.of(action.key));
    }

    private static Component modifier(BrewAction action) {
        if (action.key.equals("witchery:ingredient_waystonebound")) return tr("catalog.waystone");
        if (action.removeWhenAdded()) return tr("catalog.dye");
        var impact = new ImpactModifiers(null);
        action.prepareImpact(impact);
        if (action.createsSplash()) {
            String kind = impact.gas ? "gas" : impact.liquid ? "rain" : impact.triggered ? "trap" : "splash";
            return tr("catalog." + kind);
        }
        if (impact.extent > 0) return tr("catalog.extent", impact.extent);
        if (impact.lifetime > 0) return tr("catalog.linger", impact.lifetime);

        var capacity = new EffectLevels();
        action.augmentLevels(capacity);
        if (capacity.max() > 0) return tr("catalog.capacity", capacity.max());
        var effect = new EffectModifiers(1, 1, false, null, null);
        action.augmentModifiers(effect);
        if (effect.strength != 0) return tr("catalog.strength", effect.strength);
        if (effect.duration != 0) return tr("catalog.duration", effect.duration);
        if (effect.inverted) return tr("catalog.invert");
        if (effect.noParticles) return tr("catalog.no_particles");
        if (effect.disableBlockTarget) return tr("catalog.no_blocks");
        if (effect.disableEntityTarget) return tr("catalog.no_entities");
        if (effect.strengthCeilingDisabled) return tr("catalog.no_ceiling");
        if (action.drinkSpeed() != 0) return tr("catalog.drink", -action.drinkSpeed());
        throw new IllegalStateException("Undocumented cauldron modifier " + action.key);
    }

    private static List<Page> recipePages(BrewRitual.Action action, BrewRitual.Recipe recipe) {
        List<String> inputs = new ArrayList<>(recipe.needed());
        inputs.add(action.key);
        String id = "ritual/" + action.key + "/" + String.join("/", recipe.needed());
        MutableComponent makeup = Component.empty();
        for (String ingredient : recipe.needed()) {
            if (!makeup.getSiblings().isEmpty()) makeup.append(", ");
            makeup.append(item(ingredient).getHoverName());
        }
        Component catalyst = item(action.key).getHoverName();
        ItemStack result = recipe.result() == null ? ItemStack.EMPTY : recipe.result().get();
        Component title = result.isEmpty()
                ? tr("catalog.summon", recipe.creature().get().getDescription())
                : tr("catalog.result", result.getCount(), result.getHoverName());
        MutableComponent details = Component.empty().append(tr("catalog.last", catalyst));
        int power = Brewing.power(inputs);
        details.append("\n").append(tr("catalog.power_pair", power, BrewRitual.powerCost(power, 0, 0)));
        if (result.getItem() instanceof BrewFuelItem) {
            int tier = BrewFuelItem.tier(result);
            title = tr("catalog.fuel_variant", result.getHoverName(), tier + 1);
            details.append("\n").append(Component.translatable("item.witchery.brew.fuel." + tier));
        } else if (result.isDamageableItem()) {
            int uses = result.getMaxDamage() - result.getDamageValue();
            title = tr("catalog.water_variant", result.getHoverName(), uses);
            details.append("\n").append(tr("catalog.uses", uses));
        }
        List<String> detailLinks = !result.isEmpty() && Brewing.keyOf(result).equals("witchery:playercompass") ? List.of("catalog/setup", "catalog/compass") : List.of("catalog/setup");
        return List.of(
                new Page(id, title, recipe.needed().isEmpty() ? tr("catalog.only_last", catalyst)
                        : tr("catalog.sequence", makeup), List.of(id + "/details"), inputs),
                new Page(id + "/details", tr("catalog.ritual_details"), details, detailLinks, List.of()));
    }

    private static ItemStack item(String id) {
        return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(id)));
    }

}
