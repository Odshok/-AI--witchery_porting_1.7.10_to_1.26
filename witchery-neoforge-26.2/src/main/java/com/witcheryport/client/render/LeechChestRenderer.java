package com.witcheryport.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.witcheryport.block.FacingBlock;
import com.witcheryport.block.entity.LeechChestBlockEntity;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The four moving lid segments above the baked chest base. */
public final class LeechChestRenderer implements BlockEntityRenderer<LeechChestBlockEntity, LeechChestRenderer.State> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("witchery", "textures/block/leechchest.png");
    private static final int[][] UV_OFFSETS = {{0,36},{0,24},{28,36},{28,24}};
    private final LidModel model = new LidModel();

    public LeechChestRenderer(BlockEntityRendererProvider.Context context) {}

    public static final class State extends BlockEntityRenderState {
        Direction facing;
        float open;
    }

    @Override public State createRenderState() { return new State(); }

    @Override public void extractRenderState(LeechChestBlockEntity chest, State state, float partialTick, Vec3 camera,
            ModelFeatureRenderer.CrumblingOverlay crumbling) {
        BlockEntityRenderer.super.extractRenderState(chest,state,partialTick,camera,crumbling);
        state.facing = chest.getBlockState().getValue(FacingBlock.FACING);
        state.open = chest.getOpenNess(partialTick);
    }

    @Override public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        pose.pushPose();
        pose.translate(0.5,1.0,0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-state.facing.toYRot()));
        // Model-space Y runs down and Z points toward the front of the chest.
        pose.scale(1,-1,-1);
        pose.translate(-0.5,0,-0.5);
        collector.submitModel(model,state.open,pose,model.renderType(TEXTURE),state.lightCoords,
                OverlayTexture.NO_OVERLAY,-1,null,0,state.breakProgress);
        pose.popPose();
    }

    @Override public AABB getRenderBoundingBox(LeechChestBlockEntity chest) {
        return new AABB(chest.getBlockPos()).inflate(1);
    }

    private static final class LidModel extends Model<Float> {
        private final ModelPart[] segments = new ModelPart[4];

        private LidModel() {
            super(layer().bakeRoot(),RenderTypes::entityCutout);
            for (int i=0;i<segments.length;i++) segments[i] = root.getChild("lid_" + i);
        }

        private static LayerDefinition layer() {
            MeshDefinition mesh = new MeshDefinition();
            // Each six-by-five-by-six segment in the existing model hinges at its outside corner.
            for (int i=0;i<4;i++) {
                boolean east = (i & 2)!=0;
                boolean south = (i & 1)!=0;
                int[] uv = UV_OFFSETS[i];
                mesh.getRoot().addOrReplaceChild("lid_"+i,CubeListBuilder.create().texOffs(uv[0],uv[1])
                        .addBox(east?-6:0,-5,south?-6:0,6,5,6),PartPose.offset(east?14:2,7,south?14:2));
            }
            return LayerDefinition.create(mesh,64,64);
        }

        @Override public void setupAnim(Float openness) {
            super.setupAnim(openness);
            float closed = 1 - openness;
            float swing = (1 - closed*closed*closed) * (float)(Math.PI/3);
            for (int i=0;i<segments.length;i++) {
                boolean east = (i & 2)!=0;
                boolean south = (i & 1)!=0;
                ModelPart segment = segments[i];
                segment.xRot = south?-swing:swing;
                segment.zRot = east?swing:-swing;
                segment.yRot = east==south?swing/2:-swing/2;
            }
        }
    }
}
