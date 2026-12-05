package com.witcheryport.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.witcheryport.Witchery;
import com.witcheryport.block.entity.KettleBlockEntity;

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

/** Draws the surface of the liquid in a kettle, coloured by what is brewing (as the legacy kettle renderer did). */
public class KettleRenderer implements BlockEntityRenderer<KettleBlockEntity, KettleRenderer.State> {
    private static final Identifier LIQUID = Identifier.fromNamespaceAndPath(Witchery.MODID, "textures/block/kettle_liquid.png");
    /** legacy colours, ARGB: spoiled batch, and water with nothing recognisable brewing */
    private static final int RUINED_COLOR = -8429824;
    private static final int WATER_COLOR = -13148989;
    /** the surface sits four pixels above the pot's floor, between x/z 4 and 12 */
    private static final float SURFACE_Y = 4.0F / 16.0F;
    private static final float MIN = 4.0F / 16.0F;
    private static final float MAX = 12.0F / 16.0F;

    public static class State extends BlockEntityRenderState {
        public boolean filled;
        public int argb;
    }

    public KettleRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(KettleBlockEntity kettle, State state, float partialTick, Vec3 cameraPos, ModelFeatureRenderer.CrumblingOverlay crumbling) {
        BlockEntityRenderer.super.extractRenderState(kettle, state, partialTick, cameraPos, crumbling);
        state.filled = kettle.isFilled();
        state.argb = liquidColor(kettle);
    }

    /** Ruined batches look murky, ready brews show their colour, brews in progress a dimmed version of it. */
    static int liquidColor(KettleBlockEntity kettle) {
        int color = 0;
        float factor = 1.0F;
        if (kettle.isRuined()) {
            color = RUINED_COLOR;
        } else if (kettle.isReady()) {
            color = kettle.getColor();
        } else if (kettle.isBrewing()) {
            color = kettle.getColor();
            factor = 0.5F;
        }
        if (color == 0) {
            color = WATER_COLOR;
            factor = 1.0F;
        }
        int red = (int) (((color >>> 16) & 255) * factor);
        int green = (int) (((color >>> 8) & 255) * factor);
        int blue = (int) ((color & 255) * factor);
        return 0xFF000000 | (red << 16) | (green << 8) | blue;
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        if (!state.filled) {
            return;
        }
        int argb = state.argb;
        int light = state.lightCoords;
        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucent(LIQUID), (pose, consumer) -> {
            quad(pose, consumer, argb, light);
        });
    }

    private static void quad(com.mojang.blaze3d.vertex.PoseStack.Pose pose, VertexConsumer consumer, int argb, int light) {
        // one quad: the translucent entity render type does not cull, so it is visible from below too, and a second coincident quad would z-fight (flicker)
        vertex(pose, consumer, MIN, MAX, 0.0F, 0.0F, argb, light);
        vertex(pose, consumer, MAX, MAX, 1.0F, 0.0F, argb, light);
        vertex(pose, consumer, MAX, MIN, 1.0F, 1.0F, argb, light);
        vertex(pose, consumer, MIN, MIN, 0.0F, 1.0F, argb, light);
    }

    private static void vertex(com.mojang.blaze3d.vertex.PoseStack.Pose pose, VertexConsumer consumer, float x, float z, float u, float v, int argb,
            int light) {
        consumer.addVertex(pose, x, SURFACE_Y, z).setColor(argb).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                .setNormal(pose, 0.0F, 1.0F, 0.0F);
    }
}
