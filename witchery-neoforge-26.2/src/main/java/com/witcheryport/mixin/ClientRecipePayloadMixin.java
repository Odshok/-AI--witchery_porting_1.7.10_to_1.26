package com.witcheryport.mixin;

import com.witcheryport.Witchery;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.payload.RecipeContentPayload;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.neoforged.neoforge.client.network.ClientPayloadHandler", remap = false)
public abstract class ClientRecipePayloadMixin {
    @Inject(method = "handle(Lnet/neoforged/neoforge/network/payload/RecipeContentPayload;Lnet/neoforged/neoforge/network/handling/IPayloadContext;)V",
            at = @At("HEAD"), cancellable = true)
    private static void witchery$discardOldRecipePayload(RecipeContentPayload payload, IPayloadContext context,
                                                         CallbackInfo callback) {
        // The event posted by this handler no longer carries the source packet listener.
        if (context.listener() != Minecraft.getInstance().getConnection()) {
            Witchery.LOGGER.debug("Discarded recipe data from an inactive connection");
            callback.cancel();
        }
    }
}
