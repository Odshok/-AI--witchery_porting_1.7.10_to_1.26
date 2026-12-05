package com.witcheryport.client.render;

import com.witcheryport.Witchery;
import com.witcheryport.entity.DarkMark;
import com.witcheryport.entity.MirrorFace;
import com.witcheryport.entity.ParasyticLouse;
import com.witcheryport.registry.WitcheryEntities;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.BatRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * The louse (the legacy silverfish-shaped model: seven body segments and three wing plates, wriggling), the face in
 * the mirror (one head box) and the attack bat (the vanilla bat). TODO: the mirror face was drawn translucent.
 */
public final class SmallMobRenderers {
    public static final ModelLayerLocation LOUSE = layer("louse");
    public static final ModelLayerLocation MIRROR_FACE = layer("mirrorface");
    private static final ModelLayerLocation DARK_MARK = layer("darkmark");

    private static final int[][] BOX = {{3, 2, 2}, {4, 3, 2}, {4, 3, 2}, {3, 3, 3}, {2, 2, 3}, {2, 1, 2}, {1, 1, 2}};
    private static final int[][] TEX = {{0, 0}, {0, 4}, {0, 9}, {0, 16}, {0, 22}, {11, 0}, {13, 4}};

    private SmallMobRenderers() {
    }

    private static ModelLayerLocation layer(String name) {
        return new ModelLayerLocation(Identifier.fromNamespaceAndPath(Witchery.MODID, name), "main");
    }

    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath(Witchery.MODID, "textures/entity/" + name + ".png");
    }

    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(LOUSE, LouseModel::createLayer);
        event.registerLayerDefinition(MIRROR_FACE, MirrorFaceModel::createLayer);
        event.registerLayerDefinition(DARK_MARK, DarkMarkModel::createLayer);
    }

    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(WitcheryEntities.LOUSE.get(), LouseRenderer::new);
        event.registerEntityRenderer(WitcheryEntities.MIRRORFACE.get(), MirrorFaceRenderer::new);
        event.registerEntityRenderer(WitcheryEntities.ATTACKBAT.get(), BatRenderer::new);
        event.registerEntityRenderer(WitcheryEntities.DARK_MARK.get(), DarkMarkRenderer::new);
    }

    private static final class DarkMarkModel extends EntityModel<LivingEntityRenderState> {
        private final ModelPart skull;

        private DarkMarkModel(ModelPart root) {
            super(root);
            skull = root.getChild("skull");
        }

        static LayerDefinition createLayer() {
            MeshDefinition mesh = new MeshDefinition();
            mesh.getRoot().addOrReplaceChild("skull", CubeListBuilder.create().mirror()
                    .texOffs(0, 0).addBox(-8, -12, -8, 16, 12, 16)
                    .texOffs(0, 29).addBox(-5, 0, -8, 10, 4, 12), PartPose.offset(0, 16, 0));
            return LayerDefinition.create(mesh, 64, 64);
        }

        @Override
        public void setupAnim(LivingEntityRenderState state) {
            super.setupAnim(state);
            skull.yRot = state.yRot * Mth.DEG_TO_RAD;
            skull.xRot = state.xRot * Mth.DEG_TO_RAD;
        }
    }

    private static final class DarkMarkRenderer extends MobRenderer<DarkMark, LivingEntityRenderState, DarkMarkModel> {
        private DarkMarkRenderer(EntityRendererProvider.Context context) {
            super(context, new DarkMarkModel(context.bakeLayer(DARK_MARK)), 0.5F);
        }

        @Override
        public Identifier getTextureLocation(LivingEntityRenderState state) {
            return texture("darkmark");
        }

        @Override
        public LivingEntityRenderState createRenderState() {
            return new LivingEntityRenderState();
        }

        @Override
        protected void scale(LivingEntityRenderState state, com.mojang.blaze3d.vertex.PoseStack poseStack) {
            poseStack.scale(2, 2, 2);
        }
    }

    // --- louse ---

    public static class LouseModel extends EntityModel<LivingEntityRenderState> {
        private final ModelPart[] segments = new ModelPart[7];
        private final ModelPart[] wings = new ModelPart[3];

        public LouseModel(ModelPart root) {
            super(root);
            for (int i = 0; i < segments.length; i++) {
                segments[i] = root.getChild("segment" + i);
            }
            for (int i = 0; i < wings.length; i++) {
                wings[i] = root.getChild("wing" + i);
            }
        }

        static LayerDefinition createLayer() {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            float z = -3.5F;
            float[] zs = new float[7];
            for (int i = 0; i < 7; i++) {
                root.addOrReplaceChild("segment" + i, CubeListBuilder.create().mirror().texOffs(TEX[i][0], TEX[i][1])
                        .addBox(BOX[i][0] * -0.5F, 0.0F, BOX[i][2] * -0.5F, BOX[i][0], BOX[i][1], BOX[i][2]), PartPose.offset(0.0F, 24 - BOX[i][1], z));
                zs[i] = z;
                if (i < 6) {
                    z += (BOX[i][2] + BOX[i + 1][2]) * 0.5F;
                }
            }
            root.addOrReplaceChild("wing0", CubeListBuilder.create().mirror().texOffs(20, 0).addBox(-5.0F, 0.0F, BOX[2][2] * -0.5F, 10.0F, 8.0F, BOX[2][2]),
                    PartPose.offset(0.0F, 16.0F, zs[2]));
            root.addOrReplaceChild("wing1", CubeListBuilder.create().mirror().texOffs(20, 11).addBox(-3.0F, 0.0F, BOX[4][2] * -0.5F, 6.0F, 4.0F, BOX[4][2]),
                    PartPose.offset(0.0F, 20.0F, zs[4]));
            root.addOrReplaceChild("wing2", CubeListBuilder.create().mirror().texOffs(20, 18).addBox(-3.0F, 0.0F, BOX[4][2] * -0.5F, 6.0F, 5.0F, BOX[1][2]),
                    PartPose.offset(0.0F, 19.0F, zs[1]));
            return LayerDefinition.create(mesh, 64, 32);
        }

        @Override
        public void setupAnim(LivingEntityRenderState state) {
            super.setupAnim(state);
            for (int i = 0; i < segments.length; i++) {
                segments[i].yRot = Mth.cos(state.ageInTicks * 0.9F + i * 0.15F * Mth.PI) * Mth.PI * 0.05F * (1 + Math.abs(i - 2));
                segments[i].x = Mth.sin(state.ageInTicks * 0.9F + i * 0.15F * Mth.PI) * Mth.PI * 0.2F * Math.abs(i - 2);
            }
            wings[0].yRot = segments[2].yRot;
            wings[0].x = segments[2].x;
            wings[1].yRot = segments[4].yRot;
            wings[1].x = segments[4].x;
            wings[2].yRot = segments[1].yRot;
            wings[2].x = segments[1].x;
        }
    }

    public static class LouseRenderer extends MobRenderer<ParasyticLouse, LivingEntityRenderState, LouseModel> {
        public LouseRenderer(EntityRendererProvider.Context context) {
            super(context, new LouseModel(context.bakeLayer(LOUSE)), 0.3F);
        }

        @Override
        public Identifier getTextureLocation(LivingEntityRenderState state) {
            return texture("louse");
        }

        @Override
        public LivingEntityRenderState createRenderState() {
            return new LivingEntityRenderState();
        }
    }

    // --- mirror face ---

    public static class MirrorFaceModel extends EntityModel<LivingEntityRenderState> {
        private final ModelPart head;

        public MirrorFaceModel(ModelPart root) {
            super(root);
            head = root.getChild("head");
        }

        static LayerDefinition createLayer() {
            MeshDefinition mesh = new MeshDefinition();
            mesh.getRoot().addOrReplaceChild("head", CubeListBuilder.create().mirror().texOffs(0, 0).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F),
                    PartPose.offset(0.0F, 24.0F, 0.0F));
            return LayerDefinition.create(mesh, 64, 32);
        }

        @Override
        public void setupAnim(LivingEntityRenderState state) {
            super.setupAnim(state);
            head.yRot = state.yRot * Mth.DEG_TO_RAD;
            head.xRot = state.xRot * Mth.DEG_TO_RAD;
        }
    }

    public static class MirrorFaceRenderer extends MobRenderer<MirrorFace, LivingEntityRenderState, MirrorFaceModel> {
        public MirrorFaceRenderer(EntityRendererProvider.Context context) {
            super(context, new MirrorFaceModel(context.bakeLayer(MIRROR_FACE)), 0.0F);
        }

        @Override
        public Identifier getTextureLocation(LivingEntityRenderState state) {
            return texture("mirrorface");
        }

        @Override
        public LivingEntityRenderState createRenderState() {
            return new LivingEntityRenderState();
        }
    }
}
