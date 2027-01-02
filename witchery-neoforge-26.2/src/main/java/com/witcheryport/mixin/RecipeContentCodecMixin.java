package com.witcheryport.mixin;

import java.util.List;

import com.witcheryport.network.DeferredRecipeList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.network.payload.RecipeContentPayload;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(value = RecipeContentPayload.class, remap = false)
public abstract class RecipeContentCodecMixin {
    @ModifyArg(method = "<clinit>", index = 2,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/network/codec/StreamCodec;composite("
                    + "Lnet/minecraft/network/codec/StreamCodec;Ljava/util/function/Function;"
                    + "Lnet/minecraft/network/codec/StreamCodec;Ljava/util/function/Function;"
                    + "Ljava/util/function/BiFunction;)Lnet/minecraft/network/codec/StreamCodec;"))
    private static StreamCodec<RegistryFriendlyByteBuf, List<RecipeHolder<?>>> witchery$deferRecipes(
            StreamCodec<RegistryFriendlyByteBuf, List<RecipeHolder<?>>> codec) {
        return DeferredRecipeList.wrap(codec);
    }
}
