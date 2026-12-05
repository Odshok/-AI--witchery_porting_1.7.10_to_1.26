package com.witcheryport.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.SheetedDecalTextureGenerator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.witcheryport.block.entity.PlacedItemBlockEntity;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.Vec3;

/** Draws the item lying flat in a {@code placeditem} block, e.g. the arthana or pentacle on an altar. */
public class PlacedItemRenderer implements BlockEntityRenderer<PlacedItemBlockEntity, PlacedItemRenderer.State> {
    public static class State extends BlockEntityRenderState {
        public final ItemStackRenderState item = new ItemStackRenderState();
        public Direction facing = Direction.NORTH;
    }

    /** the slab the cracks are drawn on: the footprint of the block shape, just over the item lying at y 0.06 */
    private static final float CRACK_MIN = 3.2F / 16.0F;
    private static final float CRACK_MAX = 12.8F / 16.0F;
    private static final float CRACK_BOTTOM = 0.002F;
    private static final float CRACK_TOP = 0.09F;

    private final ItemModelResolver itemModelResolver;

    public PlacedItemRenderer(BlockEntityRendererProvider.Context context) {
        this.itemModelResolver = context.itemModelResolver();
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(PlacedItemBlockEntity blockEntity, State state, float partialTick, Vec3 cameraPos,
            ModelFeatureRenderer.CrumblingOverlay crumbling) {
        BlockEntityRenderer.super.extractRenderState(blockEntity, state, partialTick, cameraPos, crumbling);
        state.facing = blockEntity.getBlockState().getValue(HorizontalDirectionalBlock.FACING);
        if (blockEntity.getStack().isEmpty() || blockEntity.getLevel() == null) {
            state.item.clear();
        } else {
            this.itemModelResolver.updateForTopItem(state.item, blockEntity.getStack(), ItemDisplayContext.FIXED,
                    blockEntity.getLevel(), null, (int) blockEntity.getBlockPos().asLong());
        }
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        if (state.item.isEmpty()) {
            return;
        }
        poseStack.pushPose();
        // lie flat just above the support block, rotated to face away from whoever placed it
        poseStack.translate(0.5F, 0.06F, 0.5F);
        poseStack.mulPose(Axis.YP.rotationDegrees(-state.facing.toYRot()));
        poseStack.mulPose(Axis.XP.rotationDegrees(90.0F));
        poseStack.scale(0.5F, 0.5F, 0.5F);
        state.item.submit(poseStack, collector, state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
        poseStack.popPose();
        if (state.breakProgress != null) {
            submitCracks(state.breakProgress, poseStack, collector);
        }
    }

    /**
     * The block itself is invisible, so the game draws no destroy stages on it. Draws them on a thin slab over the
     * laid item instead, with the vanilla crumbling texture mapped by world position like block cracks.
     */
    private static void submitCracks(ModelFeatureRenderer.CrumblingOverlay crumbling, PoseStack poseStack, SubmitNodeCollector collector) {
        int progress = Math.clamp(crumbling.progress(), 0, ModelBakery.DESTROY_TYPES.size() - 1);
        collector.submitCustomGeometry(poseStack, ModelBakery.DESTROY_TYPES.get(progress), (pose, buffer) -> {
            VertexConsumer consumer = new SheetedDecalTextureGenerator(buffer, crumbling.cameraPose(), 1.0F);
            float min = CRACK_MIN;
            float max = CRACK_MAX;
            float top = CRACK_TOP;
            float bottom = CRACK_BOTTOM;
            // top
            crackVertex(pose, consumer, min, top, max, 0, 1, 0);
            crackVertex(pose, consumer, max, top, max, 0, 1, 0);
            crackVertex(pose, consumer, max, top, min, 0, 1, 0);
            crackVertex(pose, consumer, min, top, min, 0, 1, 0);
            // north (-z)
            crackVertex(pose, consumer, min, bottom, min, 0, 0, -1);
            crackVertex(pose, consumer, min, top, min, 0, 0, -1);
            crackVertex(pose, consumer, max, top, min, 0, 0, -1);
            crackVertex(pose, consumer, max, bottom, min, 0, 0, -1);
            // south (+z)
            crackVertex(pose, consumer, max, bottom, max, 0, 0, 1);
            crackVertex(pose, consumer, max, top, max, 0, 0, 1);
            crackVertex(pose, consumer, min, top, max, 0, 0, 1);
            crackVertex(pose, consumer, min, bottom, max, 0, 0, 1);
            // west (-x)
            crackVertex(pose, consumer, min, bottom, max, -1, 0, 0);
            crackVertex(pose, consumer, min, top, max, -1, 0, 0);
            crackVertex(pose, consumer, min, top, min, -1, 0, 0);
            crackVertex(pose, consumer, min, bottom, min, -1, 0, 0);
            // east (+x)
            crackVertex(pose, consumer, max, bottom, min, 1, 0, 0);
            crackVertex(pose, consumer, max, top, min, 1, 0, 0);
            crackVertex(pose, consumer, max, top, max, 1, 0, 0);
            crackVertex(pose, consumer, max, bottom, max, 1, 0, 0);
        });
    }

    private static void crackVertex(PoseStack.Pose pose, VertexConsumer consumer, float x, float y, float z, float nx, float ny, float nz) {
        // the decal generator ignores colour and uv and computes the uv in setNormal, so the normal goes last
        consumer.addVertex(pose, x, y, z).setColor(-1).setUv(0.0F, 0.0F).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0).setNormal(pose, nx, ny, nz);
    }
}
