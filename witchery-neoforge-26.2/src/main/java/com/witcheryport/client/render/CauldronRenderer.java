package com.witcheryport.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.witcheryport.Witchery;
import com.witcheryport.block.entity.CauldronBlockEntity;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

/** Draws the surface of the liquid in the Witch's Cauldron: water blue, or the colour of the brew, rising with the amount. */
public class CauldronRenderer implements BlockEntityRenderer<CauldronBlockEntity, CauldronRenderer.State> {
    private static final Identifier LIQUID = Identifier.fromNamespaceAndPath(Witchery.MODID, "textures/block/kettle_liquid.png");
    private static final float MIN = 2.0F / 16.0F;
    private static final float MAX = 14.0F / 16.0F;

    public static class State extends BlockEntityRenderState {
        public boolean filled;
        public int argb;
        public float surface;
    }

    public CauldronRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(CauldronBlockEntity cauldron, State state, float partialTick, Vec3 cameraPos, ModelFeatureRenderer.CrumblingOverlay crumbling) {
        BlockEntityRenderer.super.extractRenderState(cauldron, state, partialTick, cameraPos, crumbling);
        state.filled = cauldron.isFilled();
        state.argb = cauldron.getColor();
        state.surface = 0.2F + 0.55F * cauldron.fillFraction();
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        if (!state.filled) {
            return;
        }
        int argb = state.argb;
        int light = state.lightCoords;
        float y = state.surface;
        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucent(LIQUID), (pose, consumer) -> {
            vertex(pose, consumer, MIN, y, MAX, 0.0F, 0.0F, argb, light);
            vertex(pose, consumer, MAX, y, MAX, 1.0F, 0.0F, argb, light);
            vertex(pose, consumer, MAX, y, MIN, 1.0F, 1.0F, argb, light);
            vertex(pose, consumer, MIN, y, MIN, 0.0F, 1.0F, argb, light);
        });
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer consumer, float x, float y, float z, float u, float v, int argb, int light) {
        consumer.addVertex(pose, x, y, z).setColor(argb).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0.0F, 1.0F, 0.0F);
    }
}
