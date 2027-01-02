package com.witcheryport.brewing;

import java.util.List;
import java.util.Optional;

import com.witcheryport.Config;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.level.block.entity.FuelValues;

/** The oven's smelting filter, fume products and funnel rules. */
public final class OvenRecipes {
    public static final int BASE_COOK_TIME = 180;
    public static final int FUNNEL_SPEEDUP = 20;
    public static final double BASE_FUME_CHANCE = 0.30;

    private OvenRecipes() {}

    public static ItemStack bakeResult(ServerLevel level, ItemStack input) {
        if (input.isEmpty()) {
            return ItemStack.EMPTY;
        }
        var single = new SingleRecipeInput(input);
        return smeltingRecipe(level, single)
                .map(recipe -> recipe.value().assemble(single))
                .filter(OvenRecipes::acceptsResult)
                .orElse(ItemStack.EMPTY);
    }

    public static Optional<RecipeHolder<SmeltingRecipe>> smeltingRecipe(ServerLevel level, SingleRecipeInput input) {
        return level.recipeAccess().getRecipeFor(RecipeType.SMELTING, input, level);
    }

    public static int burnDuration(FuelValues fuels, ItemStack stack) {
        return stack.isEmpty() ? 0 : stack.getBurnTime(RecipeType.SMELTING, fuels);
    }

    public static boolean acceptsResult(ItemStack result) {
        return result.is(Items.COAL) || result.is(Items.CHARCOAL) || result.get(DataComponents.FOOD) != null
                || result.is(item("ingredient_ashwood"));
    }

    public record Fume(Item input, Item product) {}

    private static final class Fumes {
        private static final List<Fume> SPECIAL = List.of(
                new Fume(Items.OAK_SAPLING, item("ingredient_exhaleofthehornedone")),
                new Fume(Items.SPRUCE_SAPLING, item("ingredient_hintofrebirth")),
                new Fume(Items.BIRCH_SAPLING, item("ingredient_breathofthegoddess")),
                new Fume(item("witchsapling"), item("ingredient_whiffofmagic")),
                new Fume(item("witchsapling_alder"), item("ingredient_reekofmisfortune")),
                new Fume(item("witchsapling_hawthorn"), item("ingredient_odourofpurity")));
        private static final Item DEFAULT = item("ingredient_foulfume");
    }

    public static List<Fume> specialFumes() {
        return Fumes.SPECIAL;
    }

    public static Item fume(ItemStack input) {
        for (Fume fume : specialFumes()) {
            if (input.is(fume.input())) {
                return fume.product();
            }
        }
        return Fumes.DEFAULT;
    }

    public enum Funnel {
        NONE(0), PLAIN(0.25), FILTERED(0.30);

        private final double sideBonus;

        Funnel(double sideBonus) {
            this.sideBonus = sideBonus;
        }

        public double sideBonus() {
            return sideBonus(Config.DOUBLE_FUME_FILTER_CHANCE.get());
        }

        public double sideBonus(boolean enhancedFilter) {
            return this == FILTERED && enhancedFilter ? 0.80 : sideBonus;
        }
    }

    public static int cookTime(Funnel left, Funnel right, Funnel top) {
        int count = (left == Funnel.NONE ? 0 : 1) + (right == Funnel.NONE ? 0 : 1) + (top == Funnel.NONE ? 0 : 1);
        return Math.max(20, BASE_COOK_TIME - FUNNEL_SPEEDUP * count);
    }

    public static double fumeChance(Funnel left, Funnel right) {
        return fumeChance(left, right, Config.DOUBLE_FUME_FILTER_CHANCE.get());
    }

    public static double fumeChance(Funnel left, Funnel right, boolean enhancedFilter) {
        return Math.min(BASE_FUME_CHANCE + (left.sideBonus(enhancedFilter) + right.sideBonus(enhancedFilter)), 1.0);
    }

    private static Item item(String id) {
        return WitcheryItems.ALL.get(id).get();
    }
}
