package com.witcheryport;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.pip.PictureInPictureRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.MovingBlockRenderState;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.state.gui.pip.PictureInPictureRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.level.block.RenderShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterPictureInPictureRenderersEvent;
import org.joml.Quaternionf;

/** Renders a terrain model and its actual block-entity renderer into a gallery cell. */
@EventBusSubscriber(modid = Witchery.MODID, value = Dist.CLIENT)
final class AuditBlockPreview extends PictureInPictureRenderer<AuditBlockPreview.State> {
    record State(MovingBlockRenderState terrain, BlockEntityRenderState dynamic, int x0, int y0,
            int x1, int y1, float scale) implements PictureInPictureRenderState {
        @Override public ScreenRectangle scissorArea() { return null; }
        @Override public ScreenRectangle bounds() { return new ScreenRectangle(x0, y0, x1 - x0, y1 - y0); }
    }

    @SubscribeEvent
    static void register(RegisterPictureInPictureRenderersEvent event) {
        event.register(State.class, AuditBlockPreview::new);
    }

    @Override public Class<State> getRenderStateClass() { return State.class; }
    @Override protected String getTextureLabel() { return "witchery-audit-block"; }
    @Override protected float getTranslateY(int height, int guiScale) { return height / 2F; }

    @Override
    protected void renderToTexture(State state, PoseStack pose, SubmitNodeCollector output) {
        var client = Minecraft.getInstance();
        client.gameRenderer.lighting().setupFor(Lighting.Entry.ENTITY_IN_UI);
        pose.mulPose(new Quaternionf().rotateZ((float) Math.PI).rotateX(-0.45F).rotateY(0.65F));
        pose.translate(-0.5, -0.5, -0.5);
        if (state.terrain().blockState.getRenderShape() == RenderShape.MODEL) {
            output.submitMovingBlock(pose, state.terrain(), 0);
        }
        if (state.dynamic() != null) {
            client.getBlockEntityRenderDispatcher().submit(state.dynamic(), pose, output, new CameraRenderState());
        }
    }
}
