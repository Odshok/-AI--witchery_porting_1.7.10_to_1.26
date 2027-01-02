package com.witcheryport.book;

import java.util.ArrayList;
import java.util.List;

import com.witcheryport.brewing.BrazierRecipes;
import com.witcheryport.infusion.FetishEffect;
import com.witcheryport.registry.WitcheryItems;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** Both sections are filtered from the live registries, not a second list of ingredients. */
final class BurningGuidePages {
    private static final String LANG = "witchery.guide.burning.";
    private BurningGuidePages() {}

    static List<GuideBook.Page> pages() {
        var pages = new ArrayList<GuideBook.Page>();
        pages.add(intro("brazier", List.of(stack("brazier"))));
        for (var recipe : BrazierRecipes.all()) {
            if (!recipe.inBook()) continue;
            pages.add(new GuideBook.Page(key("brazier/" + recipe.name), Component.translatable(recipe.translationKey()),
                    Component.translatable(LANG + "mixture", recipe.burnTicks / 20,
                            Component.translatable(LANG + (recipe.needsPower() ? "powered" : "unpowered")),
                            Component.translatable(LANG + "recipe." + recipe.name)),
                    recipe.items().stream().map(ItemStack::new).toList(), List.of()));
        }
        pages.add(intro("fetishes", List.of(stack("scarecrow"), stack("trent"), stack("witchsladder"),
                stack("ingredient_attunedstone"), stack("ingredient_necrostone"), stack("boline"))));
        for (var effect : FetishEffect.values()) {
            if (!effect.isInBook()) continue;
            var detail = switch (effect) {
                case POPPET_ENHANCEMENT -> Component.translatable(LANG + "effect.1");
                case SENTINEL -> Component.translatable(LANG + "effect.2", effect.radius, effect.cooldown / 20);
                case SCREAMER -> Component.translatable(LANG + "effect.3", effect.radius);
                case TWISTER -> Component.translatable(LANG + "effect.4", effect.radius);
                case GHOST_WALKER -> Component.translatable(LANG + "effect.5", effect.radius);
                case DEATH -> throw new IllegalStateException("Hidden effect");
            };
            pages.add(new GuideBook.Page(key("fetish/" + effect.id), effect.displayName(),
                    Component.translatable(LANG + "binding", effect.spirits, effect.spectres, effect.banshees, effect.poltergeists, detail),
                    List.of(stack("scarecrow"), stack("trent"), stack("witchsladder")), List.of()));
        }
        return pages;
    }

    static List<Identifier> legacyOrder() {
        var keys = new ArrayList<Identifier>();
        keys.add(key("brazier"));
        BrazierRecipes.all().stream().filter(BrazierRecipes.Recipe::inBook)
                .map(recipe -> key("brazier/" + recipe.name)).forEach(keys::add);
        keys.add(key("fetishes"));
        for (var effect : FetishEffect.values()) if (effect.isInBook()) keys.add(key("fetish/" + effect.id));
        return keys;
    }

    private static GuideBook.Page intro(String id, List<ItemStack> icons) {
        return new GuideBook.Page(key(id), Component.translatable(LANG + id + ".title"),
                Component.translatable(LANG + id + ".text"), icons, List.of());
    }
    private static Identifier key(String path) { return GuideBook.key("burning/" + path); }
    private static ItemStack stack(String id) { return new ItemStack(WitcheryItems.ALL.get(id).get()); }
}
