package com.witcheryport.client.render;

import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.witcheryport.block.TrapBlock;
import com.witcheryport.block.entity.TrapBlockEntity;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.standalone.SimpleUnbakedStandaloneModel;
import net.neoforged.neoforge.client.model.standalone.StandaloneModelKey;

/** Draws the armed beartrap with the original 30 percent opacity for other players. */
public final class BearTrapRenderer implements BlockEntityRenderer<TrapBlockEntity, BearTrapRenderer.State> {
    private static final StandaloneModelKey<BlockStateModelPart> MODEL = new StandaloneModelKey<>(() -> "witchery:armed_beartrap");
    private static final int[] OPAQUE = {0xFFFFFFFF};
    private static final int[] FADED = {0x4DFFFFFF};

    public BearTrapRenderer(BlockEntityRendererProvider.Context context) {
    }

    public static void registerModel(ModelEvent.RegisterStandalone event) {
        event.register(MODEL, SimpleUnbakedStandaloneModel.simpleModelWrapper(
                Identifier.fromNamespaceAndPath("witchery", "block/beartrap")));
    }

    public static final class State extends BlockEntityRenderState {
        private boolean armedBear;
        private boolean concealed;
        private float rotation;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(TrapBlockEntity trap, State state, float partialTick, Vec3 cameraPos,
            ModelFeatureRenderer.CrumblingOverlay crumbling) {
        BlockEntityRenderer.super.extractRenderState(trap, state, partialTick, cameraPos, crumbling);
        var block = trap.getBlockState();
        var viewer = Minecraft.getInstance().player;
        state.armedBear = block.getBlock() instanceof TrapBlock.Bear && !block.getValue(TrapBlock.SPRUNG);
        state.concealed = trap.concealedFrom(viewer == null ? null : viewer.getUUID());
        state.rotation = 180.0F - block.getValue(HorizontalDirectionalBlock.FACING).toYRot();
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        if (!state.armedBear) return;
        var part = Minecraft.getInstance().getModelManager().getStandaloneModel(MODEL);
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(state.rotation));
        pose.translate(-0.5, 0, -0.5);
        collector.submitBlockModel(pose, state.concealed ? RenderTypes.entityTranslucent(TextureAtlas.LOCATION_BLOCKS)
                : RenderTypes.entityCutout(TextureAtlas.LOCATION_BLOCKS), List.of(part), state.concealed ? FADED : OPAQUE,
                state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
        pose.popPose();
    }
}
