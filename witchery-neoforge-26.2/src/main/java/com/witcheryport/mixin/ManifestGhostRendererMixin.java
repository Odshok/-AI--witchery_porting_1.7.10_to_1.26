package com.witcheryport.mixin;

import com.witcheryport.Witchery;
import com.witcheryport.ritual.RiteState;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntityRenderer.class)
abstract class ManifestGhostRendererMixin {
    @Unique
    private static final ContextKey<Boolean> WITCHERY_GHOST =
            new ContextKey<>(Identifier.fromNamespaceAndPath(Witchery.MODID, "manifest_ghost"));

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V",
            at = @At("TAIL"))
    private void witchery$extractGhost(LivingEntity entity, LivingEntityRenderState state, float partialTick, CallbackInfo ci) {
        if (entity instanceof Player) {
            state.setRenderData(WITCHERY_GHOST, entity.hasData(RiteState.MANIFEST_GHOST) && entity.getData(RiteState.MANIFEST_GHOST));
        }
    }

    // PlayerModel already uses a translucent render type. Legacy ClientEvents applied alpha 0.51.
    @Inject(method = "getModelTint", at = @At("RETURN"), cancellable = true)
    private void witchery$ghostTint(LivingEntityRenderState state, CallbackInfoReturnable<Integer> result) {
        if (Boolean.TRUE.equals(state.getRenderData(WITCHERY_GHOST))) {
            result.setReturnValue(net.minecraft.util.ARGB.multiply(result.getReturnValue(), 0x82ffffff));
        }
    }
}
