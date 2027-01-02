package com.witcheryport.mixin;

import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.witcheryport.client.render.MagicalGlint;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemStackRenderState.LayerRenderState.class)
abstract class WitcheryItemGlintLayerMixin implements MagicalGlint.ItemLayer {
    @Shadow
    @Final
    private List<BakedQuad> quads;

    @Unique
    private MagicalGlint.Style witchery$glint;

    @Override
    public void witchery$setGlint(MagicalGlint.Style style) {
        witchery$glint = style;
    }

    @Inject(method = "clear", at = @At("HEAD"))
    private void witchery$clearGlint(CallbackInfo ci) {
        witchery$glint = null;
    }

    @Inject(method = "submit", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/SubmitNodeCollector;submitItem(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/world/item/ItemDisplayContext;III[ILjava/util/List;Lnet/minecraft/client/renderer/item/ItemStackRenderState$FoilType;)V", shift = At.Shift.AFTER))
    private void witchery$submitGlint(PoseStack pose, SubmitNodeCollector collector, int light, int overlay, int outline,
            CallbackInfo ci) {
        if (witchery$glint != null && !quads.isEmpty()) {
            witchery$glint.submitItem(pose, collector, quads);
        }
    }
}
