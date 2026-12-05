package com.witcheryport.item;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.witcheryport.registry.WitcheryRecipes;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * Binds an item to creatures with filled taglock kits, shapeless (legacy RecipeShapelessPoppet and RecipeAttachTaglock):
 * the base item plus {@code taglocks} bound kits gives a copy of the base, keeping its wear, with the kits' creatures
 * as taglocks 1 and 2 in grid order. Used for the poppets (the vampiric poppet takes two kits); the infernal contracts
 * and the player compass can use it later.
 */
public class AttachTaglockRecipe extends CustomRecipe {
    public static final MapCodec<AttachTaglockRecipe> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Ingredient.CODEC.fieldOf("base").forGetter(r -> r.base),
            Codec.intRange(1, 2).optionalFieldOf("taglocks", 1).forGetter(r -> r.taglocks)).apply(i, AttachTaglockRecipe::new));
    public static final StreamCodec<RegistryFriendlyByteBuf, AttachTaglockRecipe> STREAM_CODEC = StreamCodec.composite(
            Ingredient.CONTENTS_STREAM_CODEC, r -> r.base, ByteBufCodecs.VAR_INT, r -> r.taglocks, AttachTaglockRecipe::new);
    public static final RecipeSerializer<AttachTaglockRecipe> SERIALIZER = new RecipeSerializer<>(MAP_CODEC, STREAM_CODEC);

    private final Ingredient base;
    private final int taglocks;

    public AttachTaglockRecipe(Ingredient base, int taglocks) {
        this.base = base;
        this.taglocks = taglocks;
    }

    private static boolean isFilledKit(ItemStack stack) {
        return stack.getItem() instanceof TaglockKitItem && Taglocks.has(stack, 1);
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        int bases = 0;
        int kits = 0;
        for (int slot = 0; slot < input.size(); slot++) {
            ItemStack stack = input.getItem(slot);
            if (stack.isEmpty()) {
                continue;
            }
            if (isFilledKit(stack)) {
                kits++;
            } else if (base.test(stack)) {
                bases++;
            } else {
                return false;
            }
        }
        return bases == 1 && kits == taglocks;
    }

    @Override
    public ItemStack assemble(CraftingInput input) {
        ItemStack result = ItemStack.EMPTY;
        for (int slot = 0; slot < input.size(); slot++) {
            ItemStack stack = input.getItem(slot);
            if (!stack.isEmpty() && !isFilledKit(stack) && base.test(stack)) {
                result = stack.copyWithCount(1);
            }
        }
        if (result.isEmpty()) {
            return ItemStack.EMPTY;
        }
        int index = 1;
        for (int slot = 0; slot < input.size() && index <= taglocks; slot++) {
            ItemStack stack = input.getItem(slot);
            if (isFilledKit(stack)) {
                Taglocks.set(result, index++, Taglocks.get(stack, 1));
            }
        }
        return result;
    }

    @Override
    public RecipeSerializer<AttachTaglockRecipe> getSerializer() {
        return WitcheryRecipes.ATTACH_TAGLOCK.get();
    }
}
