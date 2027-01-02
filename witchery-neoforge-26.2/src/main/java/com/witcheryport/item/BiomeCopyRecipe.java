package com.witcheryport.item;

import com.mojang.serialization.MapCodec;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.registry.WitcheryRecipes;

import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * Book of biomes plus paper gives a biome note of the book's open page; the book stays in the grid
 * (legacy RecipeShapelessBiomeCopy with ItemBook.getContainerItem).
 */
public class BiomeCopyRecipe extends CustomRecipe {
    public static final BiomeCopyRecipe INSTANCE = new BiomeCopyRecipe();
    public static final MapCodec<BiomeCopyRecipe> MAP_CODEC = MapCodec.unit(INSTANCE);
    public static final StreamCodec<RegistryFriendlyByteBuf, BiomeCopyRecipe> STREAM_CODEC = StreamCodec.unit(INSTANCE);
    public static final RecipeSerializer<BiomeCopyRecipe> SERIALIZER = new RecipeSerializer<>(MAP_CODEC, STREAM_CODEC);

    private static boolean isBook(ItemStack stack) {
        return stack.getItem() instanceof BiomeBookItem;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        int books = 0;
        int paper = 0;
        for (int slot = 0; slot < input.size(); slot++) {
            ItemStack stack = input.getItem(slot);
            if (stack.isEmpty()) {
                continue;
            }
            if (isBook(stack)) {
                if (level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BIOME).get(BiomeBookItem.selected(stack)).isEmpty()) return false;
                books++;
            } else if (stack.is(Items.PAPER)) {
                paper++;
            } else {
                return false;
            }
        }
        return books == 1 && paper == 1;
    }

    @Override
    public ItemStack assemble(CraftingInput input) {
        for (int slot = 0; slot < input.size(); slot++) {
            ItemStack stack = input.getItem(slot);
            if (isBook(stack)) {
                ItemStack note = new ItemStack(WitcheryItems.ALL.get("biomenote").get());
                note.set(WitcheryComponents.BIOME.get(), BiomeBookItem.selected(stack));
                return note;
            }
        }
        return ItemStack.EMPTY;
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput input) {
        NonNullList<ItemStack> remaining = NonNullList.withSize(input.size(), ItemStack.EMPTY);
        for (int slot = 0; slot < input.size(); slot++) {
            ItemStack stack = input.getItem(slot);
            if (isBook(stack)) {
                remaining.set(slot, stack.copyWithCount(1));
            }
        }
        return remaining;
    }

    @Override
    public RecipeSerializer<BiomeCopyRecipe> getSerializer() {
        return WitcheryRecipes.BIOME_COPY.get();
    }
}
