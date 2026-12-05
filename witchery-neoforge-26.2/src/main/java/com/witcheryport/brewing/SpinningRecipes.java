package com.witcheryport.brewing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.witcheryport.Witchery;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Spinning wheel recipes: some fibre plus up to three modifier items (in any of the three modifier slots) are spun,
 * using altar power, into a product. Ported from the legacy {@code SpinningRecipes}.
 */
public final class SpinningRecipes {

    /** {@code fibreCount} fibres are used up per spin, one of each modifier. */
    public record Recipe(ItemStack result, Item fibre, int fibreCount, List<Item> modifiers) {

        /** The fibre stack must be big enough and every modifier must be among the offered modifier stacks. */
        public boolean isMatch(ItemStack fibreStack, List<ItemStack> offered) {
            if (fibreStack.isEmpty() || !fibreStack.is(fibre) || fibreStack.getCount() < fibreCount) {
                return false;
            }
            List<ItemStack> available = new ArrayList<>();
            for (ItemStack stack : offered) {
                if (!stack.isEmpty()) {
                    available.add(stack);
                }
            }
            for (Item modifier : modifiers) {
                int index = -1;
                for (int i = 0; i < available.size(); i++) {
                    if (available.get(i).is(modifier)) {
                        index = i;
                        break;
                    }
                }
                if (index == -1) {
                    return false;
                }
                available.remove(index);
            }
            return true;
        }

        public boolean usesFibre(ItemStack stack) {
            return !stack.isEmpty() && stack.is(fibre);
        }

        public boolean usesModifier(ItemStack stack) {
            return !stack.isEmpty() && modifiers.stream().anyMatch(stack::is);
        }
    }

    private static List<Recipe> recipes;

    private SpinningRecipes() {
    }

    public static synchronized List<Recipe> all() {
        if (recipes == null) {
            recipes = new ArrayList<>();
            registerAll();
        }
        return Collections.unmodifiableList(recipes);
    }

    public static Recipe getRecipe(ItemStack fibre, List<ItemStack> modifiers) {
        for (Recipe recipe : all()) {
            if (recipe.isMatch(fibre, modifiers)) {
                return recipe;
            }
        }
        return null;
    }

    public static boolean isFibre(ItemStack stack) {
        return all().stream().anyMatch(recipe -> recipe.usesFibre(stack));
    }

    public static boolean isModifier(ItemStack stack) {
        return all().stream().anyMatch(recipe -> recipe.usesModifier(stack));
    }

    private static void add(String result, int resultCount, String fibre, int fibreCount, String... modifiers) {
        List<Item> mods = new ArrayList<>();
        for (String modifier : modifiers) {
            mods.add(item(modifier));
        }
        recipes.add(new Recipe(new ItemStack(item(result), resultCount), item(fibre), fibreCount, List.copyOf(mods)));
    }

    private static Item item(String id) {
        Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
        if (item == Items.AIR) {
            Witchery.LOGGER.error("Spinning recipe references unknown item {}", id);
        }
        return item;
    }

    private static void registerAll() {
        add("witchery:ingredient_fancifulthread", 1, "witchery:somniancotton", 4, "minecraft:string", "witchery:ingredient_odourofpurity");
        add("witchery:ingredient_tormentedtwine", 1, "witchery:ingredient_disturbedcotton", 4, "minecraft:string", "witchery:ingredient_reekofmisfortune");
        add("minecraft:cobweb", 1, "minecraft:string", 8);
        add("witchery:ingredient_goldenthread", 3, "minecraft:hay_block", 1, "witchery:ingredient_whiffofmagic");
    }
}
