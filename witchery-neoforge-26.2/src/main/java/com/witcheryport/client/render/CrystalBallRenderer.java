package com.witcheryport.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.witcheryport.Witchery;
import com.witcheryport.block.entity.CrystalBallBlockEntity;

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

/**
 * The glass of a crystal ball (legacy ModelCrystalBall): three nested see-through cubes over the stand of the block
 * model, the two outer ones tinted pale blue and the core slowly brightening and dimming.
 */
public class CrystalBallRenderer implements BlockEntityRenderer<CrystalBallBlockEntity, CrystalBallRenderer.State> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(Witchery.MODID, "textures/block/crystalball.png");
    /** legacy glColor3f(0.8, 0.8, 1.0) of the middle and outer globes */
    private static final int GLASS = 0xFFCCCCFF;

    public static class State extends BlockEntityRenderState {
        /** core brightness 0.2 to 1.0 */
        public float pulse;
    }

    public CrystalBallRenderer(BlockEntityRendererProvider.Context context) {
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(CrystalBallBlockEntity ball, State state, float partialTick, Vec3 cameraPos, ModelFeatureRenderer.CrumblingOverlay crumbling) {
        BlockEntityRenderer.super.extractRenderState(ball, state, partialTick, cameraPos, crumbling);
        long time = ball.getLevel() == null ? 0L : ball.getLevel().getGameTime();
        // legacy: 100 - |time % 160 - 80| percent, a 160-tick triangle wave between 20 and 100
        state.pulse = 0.01F * (100L - Math.abs(time % 160L - 80L));
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        int grey = Math.round(state.pulse * 255.0F);
        int core = 0xFF000000 | (grey << 16) | (grey << 8) | grey;
        int light = state.lightCoords;
        collector.submitCustomGeometry(poseStack, RenderTypes.entityTranslucent(TEXTURE), (pose, consumer) -> {
            // inner to outer, the order of the legacy model
            box(pose, consumer, 7, 5, 7, 2, 2, 2, 4, 0, core, light);
            box(pose, consumer, 6, 4, 6, 4, 4, 4, 12, 0, GLASS, light);
            box(pose, consumer, 5, 3, 5, 6, 6, 6, 8, 8, GLASS, light);
        });
    }

    /**
     * A cube {@code w x h x d} pixels from ({@code x}, {@code y}, {@code z}) with the usual box unwrapping of a 32x32
     * texture from ({@code u}, {@code v}).
     */
    private static void box(PoseStack.Pose pose, VertexConsumer consumer, float x, float y, float z, int w, int h, int d, int u, int v,
            int argb, int light) {
        float x0 = x / 16.0F;
        float y0 = y / 16.0F;
        float z0 = z / 16.0F;
        float x1 = (x + w) / 16.0F;
        float y1 = (y + h) / 16.0F;
        float z1 = (z + d) / 16.0F;
        // north (-z)
        face(pose, consumer, argb, light, 0, 0, -1, u + d, v + d, w, h,
                x1, y1, z0, x0, y1, z0, x0, y0, z0, x1, y0, z0);
        // south (+z)
        face(pose, consumer, argb, light, 0, 0, 1, u + 2 * d + w, v + d, w, h,
                x0, y1, z1, x1, y1, z1, x1, y0, z1, x0, y0, z1);
        // west (-x)
        face(pose, consumer, argb, light, -1, 0, 0, u, v + d, d, h,
                x0, y1, z0, x0, y1, z1, x0, y0, z1, x0, y0, z0);
        // east (+x)
        face(pose, consumer, argb, light, 1, 0, 0, u + d + w, v + d, d, h,
                x1, y1, z1, x1, y1, z0, x1, y0, z0, x1, y0, z1);
        // up
        face(pose, consumer, argb, light, 0, 1, 0, u + d, v, w, d,
                x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1);
        // down
        face(pose, consumer, argb, light, 0, -1, 0, u + d + w, v, w, d,
                x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0);
    }

    /** One quad: corners top-left, top-right, bottom-right, bottom-left of the texture rectangle at (u, v) sized tw x th. */
    private static void face(PoseStack.Pose pose, VertexConsumer consumer, int argb, int light, float nx, float ny, float nz,
            int u, int v, int tw, int th, float... corners) {
        float u0 = u / 32.0F;
        float v0 = v / 32.0F;
        float u1 = (u + tw) / 32.0F;
        float v1 = (v + th) / 32.0F;
        float[][] uv = {{u0, v0}, {u1, v0}, {u1, v1}, {u0, v1}};
        for (int i = 0; i < 4; i++) {
            consumer.addVertex(pose, corners[i * 3], corners[i * 3 + 1], corners[i * 3 + 2]).setColor(argb).setUv(uv[i][0], uv[i][1])
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
        }
    }
}
