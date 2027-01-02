package com.witcheryport;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterPictureInPictureRenderersEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Frames a resolved hand or ground model without altering its item transforms. */
@EventBusSubscriber(modid = Witchery.MODID, value = Dist.CLIENT)
final class AuditItemPreview extends PictureInPictureRenderer<AuditItemPreview.State> {
    record State(ItemStackRenderState item, int x0, int y0, int x1, int y1, float scale)
            implements PictureInPictureRenderState {
        @Override public ScreenRectangle scissorArea() { return null; }
        @Override public ScreenRectangle bounds() { return new ScreenRectangle(x0, y0, x1 - x0, y1 - y0); }
    }

    @SubscribeEvent
    static void register(RegisterPictureInPictureRenderersEvent event) {
        event.register(State.class, AuditItemPreview::new);
    }

    @Override public Class<State> getRenderStateClass() { return State.class; }
    @Override protected String getTextureLabel() { return "witchery-audit-item"; }
    @Override protected float getTranslateY(int height, int guiScale) { return height / 2F; }

    @Override
    protected void renderToTexture(State state, PoseStack pose, SubmitNodeCollector output) {
        var client = Minecraft.getInstance();
        client.gameRenderer.lighting().setupFor(state.item().usesBlockLight() ? Lighting.Entry.ITEMS_3D : Lighting.Entry.ITEMS_FLAT);
        Quaternionf view = new Quaternionf().rotateZ((float) Math.PI).rotateX(-0.40F).rotateY(0.35F);
        Bounds bounds = new Bounds(state.item(), view);
        for (float yaw : new float[]{1.3F, 2.2F}) {
            var candidateView = new Quaternionf().rotateZ((float) Math.PI).rotateX(-0.40F).rotateY(yaw);
            var candidate = new Bounds(state.item(), candidateView);
            if (candidate.projectedArea() > bounds.projectedArea()) {
                view = candidateView;
                bounds = candidate;
            }
        }
        if (bounds.low.isFinite()) {
            var center = bounds.low.lerp(bounds.high, 0.5F, new Vector3f());
            float span = Math.max(bounds.high.x - bounds.low.x, bounds.high.y - bounds.low.y);
            float zoom = 24F / Math.max(0.05F, span);
            pose.scale(zoom, zoom, zoom);
            pose.translate(-center.x, -center.y, -center.z);
        } else {
            pose.scale(18, 18, 18);
        }
        pose.mulPose(view);
        state.item().submit(pose, output, 15728880, OverlayTexture.NO_OVERLAY, 0);
    }

    private static final class Bounds {
        private final Vector3f low = new Vector3f(Float.POSITIVE_INFINITY);
        private final Vector3f high = new Vector3f(Float.NEGATIVE_INFINITY);

        Bounds(ItemStackRenderState item, Quaternionf view) {
            var rotated = new Vector3f();
            item.visitExtents(vertex -> {
                view.transform(rotated.set(vertex));
                low.min(rotated);
                high.max(rotated);
            });
        }

        float projectedArea() {
            return low.isFinite() ? (high.x - low.x) * (high.y - low.y) : 0;
        }
    }
}
