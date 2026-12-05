package com.witcheryport.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.witcheryport.entity.SpellProjectile;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

/** The original tinted snowball sprite, drawn full-bright and facing the camera. */
public final class SpellProjectileRenderer extends EntityRenderer<SpellProjectile, SpellProjectileRenderer.State> {
    private static final Identifier TEXTURE = Identifier.withDefaultNamespace("textures/item/snowball.png");
    private static final int FULL_BRIGHT = 0xF000F0;

    public static final class State extends EntityRenderState {
        int argb;
        float scale;
    }

    public SpellProjectileRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(SpellProjectile projectile, State state, float partialTick) {
        super.extractRenderState(projectile, state, partialTick);
        state.argb = 0x8C000000 | projectile.color();
        state.scale = 0.65F * projectile.spriteSize();
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        int color = state.argb;
        poseStack.pushPose();
        poseStack.mulPose(camera.orientation);
        poseStack.scale(state.scale, state.scale, state.scale);
        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucent(TEXTURE), (pose, buffer) -> {
            vertex(pose, buffer, color, -0.5F, -0.25F, 0, 1);
            vertex(pose, buffer, color, 0.5F, -0.25F, 1, 1);
            vertex(pose, buffer, color, 0.5F, 0.75F, 1, 0);
            vertex(pose, buffer, color, -0.5F, 0.75F, 0, 0);
        });
        poseStack.popPose();
        super.submit(state, poseStack, collector, camera);
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, int color, float x, float y, float u, float v) {
        buffer.addVertex(pose, x, y, 0.0F).setColor(color).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(pose, 0, 0, 1);
    }
}
