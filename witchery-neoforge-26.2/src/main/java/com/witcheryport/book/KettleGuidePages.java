package com.witcheryport.book;

import java.util.ArrayList;
import java.util.List;

import com.witcheryport.brewing.KettleRecipes;
import com.witcheryport.registry.WitcheryItems;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** A public catalog generated from the same recipe entries the kettle actually uses. */
final class KettleGuidePages {
    private KettleGuidePages() {}

    static List<GuideBook.Page> pages() {
        var pages = new ArrayList<GuideBook.Page>();
        pages.add(intro("brewing", new ItemStack(Items.WATER_BUCKET)));
        pages.add(intro("bonuses", stack("witchhat")));
        pages.add(intro("infusing", stack("ingredient_ghostofthelight")));
        for (var recipe : KettleRecipes.all()) {
            if (!recipe.inBook()) continue;
            var output = recipe.createOutput();
            var effective = KettleRecipes.findRecipeFor(output);
            Component title = output.getHoverName();
            if (isExpansion(recipe)) title = Component.translatable("witchery.guide.kettle.expansion", title);
            Component text = Component.translatable("witchery.guide.kettle.batch",
                    (int) recipe.power(),
                    recipe.dimension().isEmpty() ? Component.translatable("witchery.guide.kettle.anywhere")
                            : Component.translatable("witchery.guide.kettle.spiritworld"),
                    familiar(effective.familiarType()),
                    effective.hatBonus() == 0 ? Component.translatable("witchery.guide.kettle.no_bonus")
                            : Component.translatable("witchery.guide.kettle.bonus", effective.hatBonus()));
            if (isExpansion(recipe)) text = text.copy().append(" ").append(Component.translatable("witchery.guide.kettle.wild_bramble"));
            pages.add(new GuideBook.Page(key(recipe), title, text,
                    recipe.inputs().stream().map(KettleRecipes.Input::displayStack).toList(), List.of(output)));
        }
        return pages;
    }

    static List<Identifier> legacyOrder() {
        // The old first page was the brewing introduction, followed by public recipes only.
        var keys = new ArrayList<Identifier>();
        keys.add(GuideBook.key("kettle/brewing"));
        KettleRecipes.all().stream().filter(KettleRecipes.Recipe::inBook).map(KettleGuidePages::key).forEach(keys::add);
        return keys;
    }

    private static boolean isExpansion(KettleRecipes.Recipe recipe) {
        return recipe.inputs().getFirst().item() == recipe.output();
    }

    private static Identifier key(KettleRecipes.Recipe recipe) {
        return GuideBook.key("kettle/recipe/" + BuiltInRegistries.ITEM.getKey(recipe.output()).toString().replace(':', '/')
                + (isExpansion(recipe) ? "/expand" : ""));
    }

    private static Component familiar(int type) {
        return switch (type) {
            case 1 -> Component.translatable("witchery.guide.kettle.cat");
            case 2 -> Component.translatable("witchery.guide.kettle.toad");
            case 3 -> Component.translatable("witchery.guide.kettle.owl");
            default -> Component.translatable("witchery.guide.kettle.none");
        };
    }

    private static GuideBook.Page intro(String id, ItemStack icon) {
        String key = "witchery.guide.kettle." + id;
        return new GuideBook.Page(GuideBook.key("kettle/" + id), Component.translatable(key + ".title"),
                Component.translatable(key + ".text"), List.of(icon), List.of());
    }

    private static ItemStack stack(String id) { return new ItemStack(WitcheryItems.ALL.get(id).get()); }
}
