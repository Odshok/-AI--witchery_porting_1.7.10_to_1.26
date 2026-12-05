package com.witcheryport.item;

import java.util.ArrayList;
import java.util.List;

import com.mojang.serialization.MapCodec;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.registry.WitcheryRecipes;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/** A belt holds the last two potions added to it, without losing its dye or wear. */
public final class BitingBeltRecipe extends CustomRecipe {
    private static final BitingBeltRecipe INSTANCE = new BitingBeltRecipe();
    public static final RecipeSerializer<BitingBeltRecipe> SERIALIZER =
            new RecipeSerializer<>(MapCodec.unit(INSTANCE), StreamCodec.unit(INSTANCE));

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return !assemble(input).isEmpty();
    }

    @Override
    public ItemStack assemble(CraftingInput input) {
        if (input.ingredientCount() != 2) {
            return ItemStack.EMPTY;
        }
        ItemStack belt = ItemStack.EMPTY;
        MobEffectInstance potion = null;
        for (int slot = 0; slot < input.size(); slot++) {
            ItemStack stack = input.getItem(slot);
            if (stack.is(WitcheryItems.ALL.get("bitingbelt").get())) {
                belt = stack;
            } else if (stack.is(Items.POTION)) {
                var contents = stack.getOrDefault(DataComponents.POTION_CONTENTS, PotionContents.EMPTY);
                var effects = new ArrayList<MobEffectInstance>();
                contents.forEachEffect(effects::add, stack.getOrDefault(DataComponents.POTION_DURATION_SCALE, 1.0F));
                if (effects.size() == 1) {
                    potion = effects.getFirst();
                }
            }
        }
        if (belt.isEmpty() || potion == null) {
            return ItemStack.EMPTY;
        }
        List<MobEffectInstance> stored = belt.getOrDefault(WitcheryComponents.BITING_POTIONS.get(), List.of());
        ItemStack result = belt.copyWithCount(1);
        result.set(WitcheryComponents.BITING_POTIONS.get(), stored.isEmpty() ? List.of(potion) : List.of(stored.getLast(), potion));
        return result;
    }

    @Override
    public RecipeSerializer<BitingBeltRecipe> getSerializer() {
        return WitcheryRecipes.BITING_BELT_POTION.get();
    }
}
