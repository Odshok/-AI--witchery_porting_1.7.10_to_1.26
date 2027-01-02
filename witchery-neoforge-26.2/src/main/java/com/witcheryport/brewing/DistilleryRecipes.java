package com.witcheryport.brewing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.stream.Stream;

import com.witcheryport.Witchery;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Distillery recipes: up to two ingredients and a number of empty clay jars become up to four products. Ported from
 * the legacy {@code DistilleryRecipes}.
 */
public final class DistilleryRecipes {
    public static final int OUTPUT_SLOTS = 4;

    /** An ingredient slot may be empty ({@code null} item) for recipes that use only one ingredient. */
    public record Recipe(Item input1, Item input2, int jars, List<ItemStack> outputs) {
        public Identifier key() {
            var inputs = Stream.of(input1, input2).filter(Objects::nonNull)
                    .map(BuiltInRegistries.ITEM::getKey).map(id -> id.toString().replace(':', '/'))
                    .sorted().toList();
            return Identifier.fromNamespaceAndPath(Witchery.MODID, "distilling/batch/" + String.join("/with/", inputs));
        }

        private static boolean matches(ItemStack stack, Item wanted) {
            return wanted == null ? stack.isEmpty() : stack.is(wanted);
        }

        /** The two ingredients may sit in either slot; the jar stack must hold enough jars. */
        public boolean isMatch(ItemStack a, ItemStack b, ItemStack jarStack) {
            boolean enoughJars = jars == 0 || (!jarStack.isEmpty() && jarStack.getCount() >= jars);
            return enoughJars && ((matches(a, input1) && matches(b, input2)) || (matches(a, input2) && matches(b, input1)));
        }

        public boolean uses(ItemStack stack) {
            return !stack.isEmpty() && ((input1 != null && stack.is(input1)) || (input2 != null && stack.is(input2)));
        }
    }

    private static List<Recipe> recipes;

    private DistilleryRecipes() {
    }

    public static synchronized List<Recipe> all() {
        if (recipes == null) {
            recipes = new ArrayList<>();
            registerAll();
        }
        return Collections.unmodifiableList(recipes);
    }

    public static Recipe getResult(ItemStack input1, ItemStack input2, ItemStack jars) {
        if (input1.isEmpty() && input2.isEmpty()) {
            return null;
        }
        for (Recipe recipe : all()) {
            if (recipe.isMatch(input1, input2, jars)) {
                return recipe;
            }
        }
        return null;
    }

    /** True if the item is an ingredient of some recipe (used by shift-click). */
    public static boolean isIngredient(ItemStack stack) {
        for (Recipe recipe : all()) {
            if (recipe.uses(stack)) {
                return true;
            }
        }
        return false;
    }

    private static void add(String in1, String in2, int jars, String... outputs) {
        List<ItemStack> products = new ArrayList<>();
        for (int i = 0; i < OUTPUT_SLOTS; i++) {
            products.add(i < outputs.length ? stack(outputs[i]) : ItemStack.EMPTY);
        }
        recipes.add(new Recipe(in1.isEmpty() ? null : item(in1), in2.isEmpty() ? null : item(in2), jars, List.copyOf(products)));
    }

    /** "id" or "id*count". An empty string is an empty output slot. */
    private static ItemStack stack(String spec) {
        if (spec.isEmpty()) {
            return ItemStack.EMPTY;
        }
        int star = spec.indexOf('*');
        return star < 0 ? new ItemStack(item(spec)) : new ItemStack(item(spec.substring(0, star)), Integer.parseInt(spec.substring(star + 1)));
    }

    private static Item item(String id) {
        Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
        if (item == Items.AIR) {
            Witchery.LOGGER.error("Distillery recipe references unknown item {}", id);
        }
        return item;
    }

    private static void registerAll() {
        add("witchery:ingredient_foulfume", "witchery:ingredient_quicklime", 1,
                "witchery:ingredient_gypsum", "witchery:ingredient_oilofvitriol", "minecraft:slime_ball", "");
        add("witchery:ingredient_breathofthegoddess", "minecraft:lapis_lazuli", 3,
                "witchery:ingredient_tearofthegoddess", "witchery:ingredient_whiffofmagic", "minecraft:slime_ball", "witchery:ingredient_foulfume");
        add("minecraft:diamond", "witchery:ingredient_oilofvitriol", 3,
                "witchery:ingredient_diamondvapour", "witchery:ingredient_diamondvapour", "witchery:ingredient_odourofpurity", "");
        add("witchery:ingredient_diamondvapour", "minecraft:ghast_tear", 3,
                "witchery:ingredient_odourofpurity", "witchery:ingredient_reekofmisfortune", "witchery:ingredient_foulfume", "witchery:ingredient_refinedevil");
        add("minecraft:ender_pearl", "", 6,
                "witchery:ingredient_enderdew*2", "witchery:ingredient_enderdew*2", "witchery:ingredient_enderdew", "witchery:ingredient_whiffofmagic");
        add("minecraft:blaze_powder", "minecraft:gunpowder", 1,
                "minecraft:glowstone_dust", "minecraft:glowstone_dust", "witchery:ingredient_reekofmisfortune", "");
        add("witchery:ingredient_demonheart", "witchery:ingredient_diamondvapour", 4,
                "witchery:ingredient_infernalblood*2", "witchery:ingredient_infernalblood*2", "witchery:ingredient_refinedevil", "");
        add("witchery:ingredient_demonheart", "minecraft:netherrack", 2,
                "minecraft:soul_sand", "witchery:ingredient_infernalblood", "witchery:ingredient_infernalblood", "");
        add("witchery:ingredient_brewflowingspirit", "witchery:ingredient_oilofvitriol", 2,
                "witchery:ingredient_focusedwill", "witchery:ingredient_condensedfear", "witchery:ingredient_brewhollowtears*4", "witchery:ingredient_brewhollowtears*4");
    }
}
