package com.witcheryport.item;

import com.mojang.serialization.MapCodec;
import com.witcheryport.registry.WitcheryRecipes;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/** Consumes one book and one torn page, preserving the book's components in the result. */
public final class VampireBookRestoreRecipe extends CustomRecipe {
    private static final VampireBookRestoreRecipe INSTANCE = new VampireBookRestoreRecipe();
    public static final RecipeSerializer<VampireBookRestoreRecipe> SERIALIZER = new RecipeSerializer<>(MapCodec.unit(INSTANCE),
            StreamCodec.<RegistryFriendlyByteBuf, VampireBookRestoreRecipe>unit(INSTANCE));

    private static ItemStack sourceBook(CraftingInput input) {
        if (input.ingredientCount() != 2 || input.items().stream().noneMatch(VampireBookItem::isTornPage)) {
            return ItemStack.EMPTY;
        }
        return input.items().stream().filter(VampireBookItem::canRestore).findFirst().orElse(ItemStack.EMPTY);
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return !sourceBook(input).isEmpty();
    }

    @Override
    public ItemStack assemble(CraftingInput input) {
        ItemStack result = sourceBook(input).copyWithCount(1);
        return VampireBookItem.restorePage(result) ? result : ItemStack.EMPTY;
    }

    @Override
    public RecipeSerializer<VampireBookRestoreRecipe> getSerializer() {
        return WitcheryRecipes.VAMPIRE_BOOK_RESTORE.get();
    }
}
