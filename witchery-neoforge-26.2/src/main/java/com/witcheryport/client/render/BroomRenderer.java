package com.witcheryport.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.witcheryport.Witchery;
import com.witcheryport.entity.Broom;

import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.Unit;

public final class BroomRenderer extends EntityRenderer<Broom, BroomRenderer.State> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(Identifier.fromNamespaceAndPath(Witchery.MODID, "broom"), "main");
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(Witchery.MODID, "textures/entity/broom.png");

    private final Model.Simple handle;
    private final Model.Simple brush;

    public BroomRenderer(EntityRendererProvider.Context context) {
        super(context);
        var root = context.bakeLayer(LAYER);
        handle = new Model.Simple(root.getChild("handle"), RenderTypes::entityCutout);
        brush = new Model.Simple(root.getChild("brush"), RenderTypes::entityCutout);
        shadowRadius = 0.45F;
    }

    public static LayerDefinition layer() {
        MeshDefinition mesh = new MeshDefinition();
        var root = mesh.getRoot();
        root.addOrReplaceChild("handle", CubeListBuilder.create().texOffs(24, 0).addBox(-1, -12, -1, 2, 24, 2),
                PartPose.offsetAndRotation(0, -4, -5, Mth.HALF_PI, 0, 0));
        var brush = root.addOrReplaceChild("brush", CubeListBuilder.create(), PartPose.ZERO);
        for (int row = -1; row <= 1; row++) {
            for (int column = -1; column <= 1; column++) {
                int length = (row + column) % 2 == 0 ? 10 : 9;
                String name = "bristle_" + (row + 1) + "_" + (column + 1);
                brush.addOrReplaceChild(name, CubeListBuilder.create().texOffs(0, length == 10 ? 0 : 12)
                        .addBox(-0.5F, -0.5F, 0, 1, 1, length),
                        PartPose.offsetAndRotation(column, -4 + row, 6, -row * 0.16F, column * 0.16F, 0));
            }
        }
        return LayerDefinition.create(mesh, 32, 32);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(Broom broom, State state, float partialTick) {
        super.extractRenderState(broom, state, partialTick);
        state.yaw = broom.getYRot(partialTick);
        state.brushColor = 0xFF000000 | broom.brushColor();
        float hurtTime = Math.max(0, broom.getHurtTime() - partialTick);
        state.wobble = Mth.sin(hurtTime) * hurtTime * Math.max(0, broom.getDamage() - partialTick) / 10 * broom.getHurtDir();
    }

    @Override
    public void submit(State state, PoseStack poses, SubmitNodeCollector nodes, CameraRenderState camera) {
        poses.pushPose();
        poses.mulPose(Axis.YP.rotationDegrees(180 - state.yaw));
        poses.mulPose(Axis.ZP.rotationDegrees(state.wobble));
        poses.scale(-1, -1, 1);
        nodes.submitModel(handle, Unit.INSTANCE, poses, TEXTURE, state.lightCoords, OverlayTexture.NO_OVERLAY,
                state.outlineColor, null);
        nodes.submitModel(brush, Unit.INSTANCE, poses, brush.renderType(TEXTURE), state.lightCoords, OverlayTexture.NO_OVERLAY,
                state.brushColor, null, state.outlineColor, null);
        poses.popPose();
        super.submit(state, poses, nodes, camera);
    }

    public static final class State extends EntityRenderState {
        private float yaw;
        private float wobble;
        private int brushColor;
    }
}
