package com.witcheryport.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.witcheryport.block.entity.PoppetShelfBlockEntity;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * The poppets on a poppet shelf (legacy RenderPoppetChest): a three by three grid of small poppets standing on top,
 * all turning slowly together (50 degrees a second). The shelf box itself is the block model.
 */
public class PoppetShelfRenderer implements BlockEntityRenderer<PoppetShelfBlockEntity, PoppetShelfRenderer.State> {
    /** Degrees turned per tick (legacy: milliseconds / 3000 * 300 / 2 degrees). */
    private static final float SPIN_PER_TICK = 2.5F;

    public static class State extends BlockEntityRenderState {
        public final ItemStackRenderState[] poppets = new ItemStackRenderState[PoppetShelfBlockEntity.SIZE];
        public float spin;

        public State() {
            for (int i = 0; i < poppets.length; i++) {
                poppets[i] = new ItemStackRenderState();
            }
        }
    }

    private final ItemModelResolver itemModelResolver;

    public PoppetShelfRenderer(BlockEntityRendererProvider.Context context) {
        this.itemModelResolver = context.itemModelResolver();
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(PoppetShelfBlockEntity shelf, State state, float partialTick, Vec3 cameraPos, ModelFeatureRenderer.CrumblingOverlay crumbling) {
        BlockEntityRenderer.super.extractRenderState(shelf, state, partialTick, cameraPos, crumbling);
        state.spin = shelf.getLevel() == null ? 0.0F : ((shelf.getLevel().getGameTime() % 144L) + partialTick) * SPIN_PER_TICK;
        for (int i = 0; i < state.poppets.length; i++) {
            ItemStack stack = shelf.getItem(i);
            if (stack.isEmpty() || shelf.getLevel() == null) {
                state.poppets[i].clear();
            } else {
                itemModelResolver.updateForTopItem(state.poppets[i], stack, ItemDisplayContext.GROUND, shelf.getLevel(), null,
                        (int) shelf.getBlockPos().asLong() + i);
            }
        }
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        for (int i = 0; i < state.poppets.length; i++) {
            if (state.poppets[i].isEmpty()) {
                continue;
            }
            poseStack.pushPose();
            poseStack.translate(0.25F + 0.25F * (i % 3), 0.6F, 0.25F + 0.25F * (i / 3));
            poseStack.mulPose(Axis.YP.rotationDegrees(state.spin));
            poseStack.scale(0.5F, 0.5F, 0.5F);
            state.poppets[i].submit(poseStack, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
            poseStack.popPose();
        }
    }
}
