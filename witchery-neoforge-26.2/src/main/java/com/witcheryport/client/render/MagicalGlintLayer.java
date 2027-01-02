package com.witcheryport.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.witcheryport.client.ClientConfig;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;

/** Draws the glint against the depth of the already-rendered mob model. */
final class MagicalGlintLayer<S extends LivingEntityRenderState, M extends EntityModel<? super S>> extends RenderLayer<S, M> {
    private final MagicalGlint.Style style;

    MagicalGlintLayer(RenderLayerParent<S, M> renderer, MagicalGlint.Style style) {
        super(renderer);
        this.style = style;
    }

    @Override
    public void submit(PoseStack pose, SubmitNodeCollector collector, int light, S state, float yaw, float pitch) {
        if (ClientConfig.RENDER_HUNTSMAN_GLINT_EFFECT.get() && !state.isInvisible) {
            for (var pass : style.passes) {
                collector.order(1).submitModel(getParentModel(), state, pose, pass,
                        light, OverlayTexture.NO_OVERLAY, -1, null, 0, null);
            }
        }
    }
}
