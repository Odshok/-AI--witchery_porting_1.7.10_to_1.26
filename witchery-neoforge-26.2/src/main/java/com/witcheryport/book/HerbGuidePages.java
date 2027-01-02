package com.witcheryport.book;

import java.util.ArrayList;
import java.util.List;

import com.witcheryport.block.BrambleBlock;
import com.witcheryport.registry.WitcheryItems;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BlockItemStateProperties;

/** Field notes describe the current game's obtainable items, not the crop block placeholders. */
final class HerbGuidePages {
    private HerbGuidePages() {}

    private static final List<String> LEGACY = List.of("belladonna", "embermoss", "glintweed", "mandrake",
            "snowbell", "spanishmoss", "wild_bramble", "teleport_bramble", "voidbramble", "artichoke",
            "grassper", "crittersnare", "bloodrose", "somniancotton", "wolfsbane", "garlic", "alder", "hawthorn", "rowan");

    static List<Identifier> legacyOrder() {
        return LEGACY.stream().map(id -> GuideBook.key("herbs/" + id)).toList();
    }

    static List<GuideBook.Page> pages(net.minecraft.server.level.ServerPlayer reader) {
        var pages = new ArrayList<GuideBook.Page>();
        pages.add(crop("belladonna", "seedsbelladonna", stack("ingredient_belladonna")));
        pages.add(plant("embermoss", stack("embermoss")));
        pages.add(plant("glintweed", stack("glintweed")));
        pages.add(crop("mandrake", "seedsmandrake", stack("ingredient_mandrakeroot")));
        pages.add(crop("snowbell", "seedssnowbell", new ItemStack(Items.SNOWBALL), stack("ingredient_icyneedle")));
        pages.add(plant("spanishmoss", stack("spanishmoss")));
        pages.add(plant("wild_bramble", bramble(true)));
        pages.add(plant("teleport_bramble", bramble(false)));
        var bramble = plant("voidbramble", stack("voidbramble"));
        boolean available = reader.level().getServer().getRecipeManager().byKey(com.witcheryport.registry.WitcheryRecipes.VOID_BRAMBLE).isPresent();
        pages.add(available ? bramble : new GuideBook.Page(bramble.key(), bramble.title(),
                Component.translatable("witchery.guide.herbs.voidbramble.disabled"), bramble.items(), bramble.results()));
        pages.add(crop("artichoke", "seedsartichoke", stack("ingredient_artichoke")));
        pages.add(plant("grassper", stack("grassper")));
        pages.add(plant("crittersnare", stack("crittersnare")));
        pages.add(plant("bloodrose", stack("bloodrose")));
        pages.add(page("somniancotton", List.of(stack("somniancotton")), List.of(stack("ingredient_disturbedcotton"))));
        pages.add(crop("wolfsbane", "seedswolfsbane", stack("ingredient_wolfsbane")));
        pages.add(crop("garlic", "garlic"));
        pages.add(tree("alder", "_alder", "reekofmisfortune"));
        pages.add(tree("hawthorn", "_hawthorn", "odourofpurity"));
        pages.add(tree("rowan", "", "whiffofmagic"));
        pages.add(crop("wormwood", "seedswormwood", stack("ingredient_wormwood")));
        pages.add(crop("mindrake", "seedsmindrake"));
        return pages;
    }

    private static GuideBook.Page crop(String id, String seed, ItemStack... harvest) {
        var results = new ArrayList<>(List.of(harvest));
        results.add(stack(seed));
        return page(id, List.of(stack(seed)), results);
    }

    private static GuideBook.Page plant(String id, ItemStack icon) {
        return page(id, List.of(icon), List.of());
    }

    private static GuideBook.Page tree(String id, String suffix, String fume) {
        var products = new ArrayList<>(List.of(stack("witchlog" + suffix), stack("ingredient_" + fume)));
        if (suffix.isEmpty()) products.add(stack("ingredient_berriesrowan"));
        return page(id, List.of(stack("witchsapling" + suffix)), products);
    }

    private static GuideBook.Page page(String id, List<ItemStack> icons, List<ItemStack> results) {
        String key = "witchery.guide.herbs." + id;
        return new GuideBook.Page(GuideBook.key("herbs/" + id), Component.translatable(key + ".title"),
                Component.translatable(key + ".text"), icons, results);
    }

    private static ItemStack bramble(boolean wild) {
        var stack = stack("bramble");
        stack.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY.with(BrambleBlock.WILD, wild));
        return stack;
    }

    private static ItemStack stack(String id) { return new ItemStack(WitcheryItems.ALL.get(id).get()); }
}
