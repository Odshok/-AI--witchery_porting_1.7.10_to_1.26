package com.witcheryport.item;

import com.mojang.serialization.MapCodec;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryRecipes;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/** A base urn adds one slot to another urn, keeping any brew in the donor. */
public final class LeonardsUrnUpgradeRecipe extends CustomRecipe {
    private static final LeonardsUrnUpgradeRecipe INSTANCE = new LeonardsUrnUpgradeRecipe();
    public static final RecipeSerializer<LeonardsUrnUpgradeRecipe> SERIALIZER = new RecipeSerializer<>(MapCodec.unit(INSTANCE),
            StreamCodec.<RegistryFriendlyByteBuf, LeonardsUrnUpgradeRecipe>unit(INSTANCE));

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return input.ingredientCount() == 2 && input.items().stream().filter(stack -> !stack.isEmpty())
                .allMatch(stack -> stack.getItem() instanceof LeonardsUrnItem && LeonardsUrnItem.capacity(stack) < LeonardsUrnItem.MAX_SLOTS)
                && input.items().stream().anyMatch(stack -> stack.getItem() instanceof LeonardsUrnItem && LeonardsUrnItem.capacity(stack) == 1);
    }

    @Override
    public ItemStack assemble(CraftingInput input) {
        var urns = input.items().stream().filter(stack -> !stack.isEmpty()).toList();
        ItemStack base = urns.get(0);
        ItemStack donor = urns.get(1);
        if (LeonardsUrnItem.capacity(base) < LeonardsUrnItem.capacity(donor)) {
            base = urns.get(1);
            donor = urns.get(0);
        }
        ItemStack result = base.copyWithCount(1);
        int addedSlot = LeonardsUrnItem.capacity(base);
        result.set(WitcheryComponents.URN_CAPACITY.get(), addedSlot + 1);
        var contents = LeonardsUrnItem.contents(result);
        contents.set(addedSlot, LeonardsUrnItem.contents(donor).getFirst());
        LeonardsUrnItem.store(result, contents);
        return result;
    }

    @Override
    public RecipeSerializer<LeonardsUrnUpgradeRecipe> getSerializer() {
        return WitcheryRecipes.LEONARDS_URN_UPGRADE.get();
    }
}
