package com.witcheryport.mixin;

import com.witcheryport.client.render.WolfFormRenderers;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderDispatcher.class)
abstract class WolfFormRendererMixin {
    @Inject(method = "extractEntity", at = @At("HEAD"), cancellable = true)
    private void witchery$extractWolfForm(Entity entity, float partialTick, CallbackInfoReturnable<EntityRenderState> callback) {
        if (entity instanceof AbstractClientPlayer player) {
            EntityRenderState state = WolfFormRenderers.extract(player, partialTick);
            if (state != null) {
                callback.setReturnValue(state);
            }
        }
    }

    @Inject(method = "getRenderer(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;)Lnet/minecraft/client/renderer/entity/EntityRenderer;",
            at = @At("HEAD"), cancellable = true)
    private void witchery$renderWolfForm(EntityRenderState state, CallbackInfoReturnable<EntityRenderer<?, ?>> callback) {
        EntityRenderer<?, ?> renderer = WolfFormRenderers.forState(state);
        if (renderer != null) {
            callback.setReturnValue(renderer);
        }
    }
}
