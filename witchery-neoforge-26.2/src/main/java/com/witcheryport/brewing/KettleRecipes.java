package com.witcheryport.brewing;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import com.witcheryport.Witchery;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.BlockItemStateProperties;
import com.witcheryport.block.BrambleBlock;
import net.minecraft.world.level.Level;

/**
 * The kettle's recipes: six ingredients (in any order) become a stack of brews. Ported from the legacy
 * {@code KettleRecipes}; recipe data lives in {@link #registerAll()}.
 */
public final class KettleRecipes {
    public static final int INGREDIENT_SLOTS = 6;

    /** familiarType: 0 = anyone, 1 = cat, 2 = toad, 3 = owl (legacy ids). dimension: "" = anywhere. */
    public record Recipe(Item output, int outputCount, int hatBonus, int familiarType, float power, int color, String dimension,
            boolean inBook, List<Input> inputs) {

        public ItemStack createOutput() {
            return new ItemStack(output, outputCount);
        }

        /**
         * Whether the current slot contents match this recipe. With {@code partial}, a prefix of the ingredients is
         * enough (used while the kettle is still being filled).
         */
        boolean isMatch(List<ItemStack> current, boolean partial, Level level) {
            if (!dimension.isEmpty() && !level.dimension().identifier().toString().equals(dimension)) {
                return false;
            }
            if (!partial && INGREDIENT_SLOTS != inputs.size()) {
                return false;
            }
            List<Input> toFind = new ArrayList<>(inputs);
            for (int j = 0; j < INGREDIENT_SLOTS; j++) {
                ItemStack stack = current.get(j);
                boolean found = false;
                for (int i = 0; i < toFind.size(); i++) {
                    if (!stack.isEmpty() && toFind.get(i).matches(stack)) {
                        toFind.remove(i);
                        found = true;
                        break;
                    }
                }
                if (!found) {
                    if (!stack.isEmpty()) {
                        return false;
                    }
                    break;
                }
            }
            return toFind.isEmpty() || (partial && toFind.size() < inputs.size());
        }
    }

    /** One ingredient: an item, optionally restricted to a particular potion (for the vanilla potion item). */
    public record Input(Item item, Holder<Potion> potion, boolean wildBramble) {
        public ItemStack displayStack() {
            if (potion != null) return PotionContents.createItemStack(item, potion);
            var stack = new ItemStack(item);
            if (wildBramble) stack.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY.with(BrambleBlock.WILD, true));
            return stack;
        }
        public boolean matches(ItemStack stack) {
            if (!stack.is(item)) {
                return false;
            }
            if (wildBramble && Boolean.FALSE.equals(stack.getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY).get(BrambleBlock.WILD))) {
                return false;
            }
            if (potion == null) {
                return true;
            }
            PotionContents contents = stack.get(DataComponents.POTION_CONTENTS);
            return contents != null && contents.is(potion);
        }
    }

    private static final Map<String, Holder<Potion>> POTIONS = Map.of(
            "night_vision", Potions.NIGHT_VISION,
            "strong_harming", Potions.STRONG_HARMING,
            "long_regeneration", Potions.LONG_REGENERATION,
            "long_swiftness", Potions.LONG_SWIFTNESS,
            "long_fire_resistance", Potions.LONG_FIRE_RESISTANCE,
            "long_night_vision", Potions.LONG_NIGHT_VISION,
            "long_strength", Potions.LONG_STRENGTH,
            "long_invisibility", Potions.LONG_INVISIBILITY);

    private static List<Recipe> recipes;

    private KettleRecipes() {
    }

    public static synchronized List<Recipe> all() {
        if (recipes == null) {
            recipes = new ArrayList<>();
            registerAll();
        }
        return Collections.unmodifiableList(recipes);
    }

    public static Recipe getResult(List<ItemStack> slots, boolean partial, Level level) {
        for (Recipe recipe : all()) {
            if (recipe.isMatch(slots, partial, level)) {
                return recipe;
            }
        }
        return null;
    }

    public static Recipe findRecipeFor(ItemStack result) {
        for (Recipe recipe : all()) {
            if (result.is(recipe.output())) {
                return recipe;
            }
        }
        return null;
    }

    private static void add(String output, int count, int hatBonus, int familiarType, float power, int color, String dimension, boolean inBook,
            String... inputIds) {
        List<Input> inputs = new ArrayList<>();
        for (String id : inputIds) {
            int hash = id.indexOf('#');
            if (hash < 0) {
                inputs.add(new Input(item(id), null, id.equals("witchery:bramble")));
            } else {
                // "minecraft:potion#long_swiftness": the item plus which potion it must contain
                inputs.add(new Input(item(id.substring(0, hash)), POTIONS.get(id.substring(hash + 1)), false));
            }
        }
        recipes.add(new Recipe(item(output), count, hatBonus, familiarType, power, color, dimension, inBook, List.copyOf(inputs)));
    }

    private static Item item(String id) {
        Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
        if (item == net.minecraft.world.item.Items.AIR) {
            Witchery.LOGGER.error("Kettle recipe references unknown item {}", id);
        }
        return item;
    }

    private static void registerAll() {
        add("witchery:ingredient_brewvines", 3, 1, 0, 0.0F, -16753913, "", true, "minecraft:vine", "minecraft:red_mushroom", "minecraft:brown_mushroom", "witchery:ingredient_dogtongue", "minecraft:wheat", "witchery:ingredient_reekofmisfortune");
        add("witchery:ingredient_brewweb", 3, 1, 0, 0.0F, -1, "", true, "witchery:ingredient_web", "minecraft:red_mushroom", "witchery:ingredient_batwool", "minecraft:dandelion", "witchery:ingredient_whiffofmagic", "witchery:ingredient_belladonna");
        add("witchery:ingredient_brewthorns", 3, 1, 0, 0.0F, -10027232, "", true, "minecraft:green_dye", "minecraft:brown_mushroom", "witchery:ingredient_oilofvitriol", "witchery:ingredient_odourofpurity", "minecraft:poppy", "witchery:ingredient_mandrakeroot");
        add("witchery:ingredient_brewink", 3, 1, 0, 0.0F, -13421773, "", true, "minecraft:ink_sac", "witchery:ingredient_quicklime", "witchery:ingredient_oilofvitriol", "minecraft:slime_ball", "witchery:ingredient_belladonna", "witchery:ingredient_berriesrowan");
        add("witchery:ingredient_brewsprouting", 3, 1, 0, 0.0F, -11258073, "", true, "witchery:witchsapling", "witchery:witchsapling_alder", "witchery:witchsapling_hawthorn", "witchery:ingredient_dogtongue", "witchery:ingredient_mandrakeroot", "minecraft:poppy");
        add("witchery:ingredient_brewerosion", 3, 1, 0, 0.0F, -4456656, "", true, "witchery:ingredient_oilofvitriol", "witchery:ingredient_oilofvitriol", "witchery:ingredient_quicklime", "witchery:ingredient_belladonna", "minecraft:dandelion", "minecraft:magma_cream");
        add("witchery:ingredient_brewraising", 3, 1, 0, 500.0F, -12120505, "", true, "witchery:ingredient_batwool", "witchery:ingredient_mutandis", "minecraft:redstone", "witchery:ingredient_oilofvitriol", "minecraft:bone", "minecraft:rotten_flesh");
        add("witchery:ingredient_brewgrotesque", 3, 1, 0, 500.0F, -13491946, "", true, "witchery:ingredient_mutandisextremis", "witchery:ingredient_mandrakeroot", "witchery:ingredient_artichoke", "witchery:ingredient_dogtongue", "minecraft:golden_apple", "minecraft:poisonous_potato");
        add("witchery:ingredient_brewlove", 3, 1, 0, 0.0F, -23044, "", true, "minecraft:poppy", "witchery:ingredient_whiffofmagic", "witchery:ingredient_artichoke", "minecraft:golden_carrot", "minecraft:lily_pad", "minecraft:cocoa_beans");
        add("witchery:ingredient_brewice", 3, 1, 0, 1000.0F, -13565953, "", true, "witchery:ingredient_icyneedle", "minecraft:snowball", "witchery:ingredient_artichoke", "minecraft:glistering_melon_slice", "minecraft:red_mushroom", "witchery:ingredient_odourofpurity");
        add("witchery:ingredient_brewdepths", 3, 1, 0, 0.0F, -15260093, "", true, "witchery:ingredient_mandrakeroot", "witchery:ingredient_artichoke", "witchery:ingredient_odourofpurity", "witchery:ingredient_tearofthegoddess", "minecraft:lily_pad", "minecraft:ink_sac");
        add("witchery:ingredient_brewinfection", 3, 0, 0, 0.0F, -11112850, "", true, "witchery:ingredient_toeoffrog", "witchery:ingredient_creeperheart", "witchery:ingredient_applewormy", "witchery:ingredient_belladonna", "minecraft:rotten_flesh", "witchery:ingredient_mutandis");
        add("witchery:ingredient_brewsleep", 3, 1, 0, 0.0F, -7710856, "", true, "witchery:ingredient_purifiedmilk", "minecraft:cookie", "witchery:ingredient_brewlove", "witchery:ingredient_whiffofmagic", "witchery:ingredient_icyneedle", "witchery:ingredient_artichoke");
        add("witchery:ingredient_brewflowingspirit", 3, 0, 0, 0.0F, -16711834, com.witcheryport.registry.WitcheryDimensions.SPIRIT_WORLD.identifier().toString(), true, "witchery:ingredient_fancifulthread", "witchery:ingredient_artichoke", "witchery:ingredient_mandrakeroot", "witchery:spanishmoss", "witchery:glintweed", "witchery:ingredient_batwool");
        add("witchery:ingredient_brewwasting", 3, 1, 0, 0.0F, -12440546, "", true, "witchery:ingredient_mellifluoushunger", "minecraft:rotten_flesh", "witchery:ingredient_belladonna", "witchery:embermoss", "minecraft:poisonous_potato", "minecraft:spider_eye");
        add("witchery:ingredient_brewbats", 3, 1, 0, 0.0F, -9809858, "", true, "witchery:ingredient_batball", "witchery:ingredient_batwool", "minecraft:apple", "minecraft:sugar", "minecraft:fermented_spider_eye", "minecraft:gunpowder");
        add("witchery:ingredient_brewsubstitution", 3, 1, 0, 0.0F, -7010720, "", true, "witchery:ingredient_enderdew", "witchery:ingredient_enderdew", "witchery:ingredient_mutandisextremis", "minecraft:egg", "minecraft:magma_cream", "witchery:ingredient_entbranch");
        add("witchery:ingredient_brewrevealing", 3, 1, 0, 0.0F, -4079167, "", true, "minecraft:carrot", "minecraft:spider_eye", "minecraft:spider_eye", "minecraft:potion#night_vision", "minecraft:brown_mushroom", "witchery:ingredient_odourofpurity");
        add("witchery:ingredient_brewsoliddirt", 3, 1, 0, 2000.0F, -11720688, "", true, "minecraft:dirt", "witchery:ingredient_foulfume", "witchery:ingredient_odourofpurity", "witchery:ingredient_mutandis", "witchery:ingredient_ashwood", "witchery:spanishmoss");
        add("witchery:ingredient_brewsolidstone", 3, 1, 0, 2000.0F, -8355712, "", false, "minecraft:stone", "witchery:ingredient_foulfume", "witchery:ingredient_odourofpurity", "witchery:ingredient_mutandis", "witchery:ingredient_ashwood", "witchery:spanishmoss");
        add("witchery:ingredient_brewsolidsand", 3, 1, 0, 2000.0F, -3495323, "", false, "minecraft:sand", "witchery:ingredient_foulfume", "witchery:ingredient_odourofpurity", "witchery:ingredient_mutandis", "witchery:ingredient_ashwood", "witchery:spanishmoss");
        add("witchery:ingredient_brewsolidsandstone", 3, 1, 0, 2000.0F, -8427008, "", false, "minecraft:sandstone", "witchery:ingredient_foulfume", "witchery:ingredient_odourofpurity", "witchery:ingredient_mutandis", "witchery:ingredient_ashwood", "witchery:spanishmoss");
        add("witchery:ingredient_brewsoliderosion", 3, 1, 0, 2000.0F, -3300, "", false, "witchery:ingredient_brewerosion", "witchery:ingredient_foulfume", "witchery:ingredient_odourofpurity", "witchery:ingredient_mutandis", "witchery:ingredient_ashwood", "witchery:spanishmoss");
        add("witchery:ingredient_brewcursedleaping", 3, 1, 1, 0.0F, -16758145, "", true, "minecraft:bone", "minecraft:apple", "witchery:ingredient_brewsprouting", "witchery:ingredient_belladonna", "minecraft:feather", "minecraft:cod");
        add("witchery:ingredient_brewfrogstongue", 3, 1, 2, 0.0F, -12938226, "", true, "minecraft:red_mushroom", "minecraft:wheat", "witchery:ingredient_brewweb", "witchery:ingredient_artichoke", "minecraft:slime_ball", "witchery:ingredient_toeoffrog");
        add("witchery:ingredient_brewhitchcock", 3, 1, 3, 0.0F, -3908582, "", true, "minecraft:brown_mushroom", "minecraft:wheat_seeds", "witchery:ingredient_brewthorns", "witchery:ingredient_batwool", "minecraft:feather", "witchery:ingredient_owletswing");
        add("witchery:ingredient_brewcongealedspirit", 1, 0, 0, 2000.0F, -3096310, "", true, "witchery:ingredient_brewhollowtears", "witchery:ingredient_subduedspirit", "witchery:ingredient_subduedspirit", "witchery:ingredient_subduedspirit", "witchery:ingredient_subduedspirit", "witchery:ingredient_subduedspirit");
        add("witchery:ingredient_redstonesoup", 1, 0, 0, 1000.0F, -59882, "", true, "minecraft:redstone", "witchery:ingredient_dropofluck", "witchery:ingredient_batwool", "witchery:ingredient_dogtongue", "witchery:ingredient_belladonna", "witchery:ingredient_mandrakeroot");
        add("witchery:ingredient_flyingointment", 1, 0, 0, 3000.0F, -17620, "", true, "witchery:ingredient_redstonesoup", "minecraft:potion#long_swiftness", "minecraft:diamond", "minecraft:feather", "witchery:ingredient_batwool", "witchery:ingredient_belladonna");
        add("witchery:ingredient_mysticunguent", 1, 0, 0, 3000.0F, -14333109, "", true, "witchery:ingredient_redstonesoup", "minecraft:potion#long_strength", "minecraft:diamond", "witchery:witchsapling", "witchery:ingredient_creeperheart", "witchery:ingredient_infernalblood");
        add("witchery:ingredient_happenstanceoil", 1, 0, 0, 2000.0F, 8534058, "", true, "witchery:ingredient_redstonesoup", "minecraft:potion#long_night_vision", "minecraft:ender_eye", "minecraft:golden_carrot", "minecraft:spider_eye", "witchery:ingredient_mandrakeroot");
        add("witchery:ingredient_ghostofthelight", 2, 0, 0, 4000.0F, -5584658, "", true, "witchery:ingredient_redstonesoup", "minecraft:potion#long_invisibility", "minecraft:potion#long_fire_resistance", "witchery:poppet_protectfire", "minecraft:torch", "witchery:ingredient_dogtongue");
        add("witchery:ingredient_souloftheworld", 2, 0, 0, 4000.0F, -16003328, "", true, "witchery:ingredient_redstonesoup", "minecraft:potion#long_regeneration", "minecraft:enchanted_golden_apple", "witchery:ingredient_attunedstone", "witchery:ingredient_mandrakeroot", "witchery:witchsapling");
        add("witchery:ingredient_spiritofotherwhere", 2, 0, 0, 4000.0F, -7128833, "", true, "witchery:ingredient_redstonesoup", "minecraft:potion#long_swiftness", "minecraft:ender_eye", "minecraft:ender_eye", "witchery:ingredient_dropofluck", "witchery:ingredient_batwool");
        add("witchery:ingredient_infernalanimus", 2, 0, 0, 4000.0F, -7598080, "", true, "witchery:ingredient_redstonesoup", "minecraft:potion#strong_harming", "witchery:poppet_voodoo", "witchery:ingredient_demonheart", "witchery:ingredient_refinedevil", "minecraft:blaze_rod");
        add("witchery:ingredient_infusionbase", 1, 1, 0, 3000.0F, -10520657, "", true, "witchery:ingredient_redstonesoup", "witchery:ingredient_brewflowingspirit", "witchery:ingredient_creeperheart", "witchery:ingredient_toeoffrog", "witchery:ingredient_owletswing", "witchery:ingredient_dogtongue");
        add("witchery:ingredient_infusionbase", 2, 0, 0, 3000.0F, -10520657, "", true, "witchery:ingredient_infusionbase", "witchery:ingredient_brewflowingspirit", "witchery:ingredient_hintofrebirth", "witchery:ingredient_mandrakeroot", "witchery:ingredient_batwool", "witchery:bramble");
        // The legacy second recipes of spirit of otherwhere and infernal animus asked for potions 16210 and 16172: the same
        // long swiftness (0x52) and strong harming (0x2C) with leftover brewing bits 8-12 set, which 26.2 potions do not
        // have, so the recipes above already cover them.
    }
}
