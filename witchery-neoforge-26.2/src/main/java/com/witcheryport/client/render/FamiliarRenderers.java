package com.witcheryport.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.witcheryport.Witchery;
import com.witcheryport.entity.Owl;
import com.witcheryport.entity.SpectralFamiliar;
import com.witcheryport.registry.WitcheryEntities;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * Models and renderers of the familiars: the owl (the legacy boxes, flapping when it flies) and the spectral familiar
 * (a pig, in the pose the legacy gave it when it sits). TODO: the owl's feather colour tint, and the spectral
 * familiar was drawn translucent (violet while it searched).
 */
public final class FamiliarRenderers {
    public static final ModelLayerLocation OWL = layer("owl");
    public static final ModelLayerLocation FAMILIAR = layer("familiar");

    private FamiliarRenderers() {
    }

    private static ModelLayerLocation layer(String name) {
        return new ModelLayerLocation(Identifier.fromNamespaceAndPath(Witchery.MODID, name), "main");
    }

    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(OWL, OwlModel::createLayer);
        event.registerLayerDefinition(FAMILIAR, FamiliarModel::createLayer);
    }

    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(WitcheryEntities.OWL.get(), OwlRenderer::new);
        event.registerEntityRenderer(WitcheryEntities.FAMILIAR.get(), FamiliarRenderer::new);
    }

    /** Render state of the familiars: what the model needs to know about the pose. */
    public static class PoseState extends LivingEntityRenderState {
        public boolean sitting;
        public boolean flying;
        public float flapAngle;
    }

    private static CubeListBuilder cube() {
        return CubeListBuilder.create().mirror();
    }

    // --- owl ---

    public static class OwlModel extends EntityModel<PoseState> {
        private final ModelPart head;
        private final ModelPart body;
        private final ModelPart rightArm;
        private final ModelPart leftArm;
        private final ModelPart rightLeg;
        private final ModelPart leftLeg;

        public OwlModel(ModelPart root) {
            super(root);
            head = root.getChild("head");
            body = root.getChild("body");
            rightArm = root.getChild("right_arm");
            leftArm = root.getChild("left_arm");
            rightLeg = body.getChild("right_leg");
            leftLeg = body.getChild("left_leg");
        }

        static LayerDefinition createLayer() {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            root.addOrReplaceChild("head", cube()
                    .texOffs(37, 0).addBox(-5.0F, -7.0F, -1.0F, 1.0F, 3.0F, 2.0F)
                    .texOffs(37, 0).addBox(4.0F, -7.0F, -1.0F, 1.0F, 3.0F, 2.0F)
                    .texOffs(30, 0).addBox(-1.0F, -3.0F, -4.0F, 2.0F, 3.0F, 1.0F)
                    .texOffs(0, 0).addBox(-4.0F, -6.0F, -3.0F, 8.0F, 6.0F, 6.0F), PartPose.offset(0.0F, 15.0F, 0.0F));
            PartDefinition body = root.addOrReplaceChild("body", cube().texOffs(16, 16).addBox(-3.0F, 0.0F, -2.0F, 6.0F, 8.0F, 4.0F),
                    PartPose.offset(0.0F, 15.0F, 0.0F));
            body.addOrReplaceChild("right_leg", cube().texOffs(0, 16).addBox(-1.0F, 0.0F, -2.0F, 2.0F, 1.0F, 4.0F), PartPose.offset(-2.0F, 8.0F, -1.0F));
            body.addOrReplaceChild("left_leg", cube().texOffs(0, 16).addBox(-1.0F, 0.0F, -2.0F, 2.0F, 1.0F, 4.0F), PartPose.offset(2.0F, 8.0F, -1.0F));
            root.addOrReplaceChild("right_arm", cube().texOffs(40, 16).addBox(-1.0F, -1.0F, -2.0F, 1.0F, 8.0F, 4.0F), PartPose.offset(-3.0F, 16.0F, 0.0F));
            root.addOrReplaceChild("left_arm", cube().texOffs(40, 16).addBox(0.0F, -1.0F, -2.0F, 1.0F, 8.0F, 4.0F), PartPose.offset(3.0F, 16.0F, 0.0F));
            return LayerDefinition.create(mesh, 64, 32);
        }

        @Override
        public void setupAnim(PoseState state) {
            super.setupAnim(state);
            head.yRot = state.yRot * Mth.DEG_TO_RAD;
            head.xRot = state.xRot * Mth.DEG_TO_RAD;
            if (state.flying) {
                float sway = 0.7853982F + Mth.cos(state.ageInTicks * 0.1F) * 0.15F;
                body.xRot = sway;
                rightLeg.xRot = sway;
                leftLeg.xRot = sway;
                rightArm.zRot = Mth.cos(state.ageInTicks * 0.5F) * Mth.PI * 0.2F * 2.0F + 1.4F;
                leftArm.zRot = -rightArm.zRot;
            }
            rightLeg.yRot = state.sitting ? 0.5F : 0.1F;
            leftLeg.yRot = -rightLeg.yRot;
        }
    }

    public static final class OwlState extends PoseState {
        final ItemStackRenderState cargo = new ItemStackRenderState();
    }

    public static class OwlRenderer extends MobRenderer<Owl, OwlState, OwlModel> {
        private final ItemModelResolver items;

        public OwlRenderer(EntityRendererProvider.Context context) {
            super(context, new OwlModel(context.bakeLayer(OWL)), 0.3F);
            items = context.getItemModelResolver();
            addLayer(new RenderLayer<>(this) {
                @Override
                public void submit(PoseStack pose, SubmitNodeCollector nodes, int light, OwlState state, float yaw, float pitch) {
                    if (state.cargo.isEmpty() || state.isInvisible) return;
                    pose.pushPose();
                    getParentModel().head.translateAndRotate(pose);
                    pose.translate(0, -0.05, -0.28);
                    pose.scale(0.65F, 0.65F, 0.65F);
                    state.cargo.submit(pose, nodes, light, OverlayTexture.NO_OVERLAY, state.outlineColor);
                    pose.popPose();
                }
            });
        }

        @Override
        public Identifier getTextureLocation(OwlState state) {
            return Identifier.fromNamespaceAndPath(Witchery.MODID, "textures/entity/owl.png");
        }

        @Override
        public OwlState createRenderState() {
            return new OwlState();
        }

        @Override
        public void extractRenderState(Owl entity, OwlState state, float partialTicks) {
            super.extractRenderState(entity, state, partialTicks);
            items.updateForLiving(state.cargo, entity.getMainHandItem(), ItemDisplayContext.GROUND, entity);
            state.sitting = entity.isInSittingPose();
            state.flying = entity.isFlying();
            state.flapAngle = (Mth.sin(Mth.lerp(partialTicks, entity.oFlap, entity.flap)) + 1.0F) * Mth.lerp(partialTicks, entity.oFlapSpeed, entity.flapSpeed);
        }
    }

    // --- spectral familiar (a pig) ---

    public static class FamiliarModel extends EntityModel<PoseState> {
        private final ModelPart head;
        private final ModelPart body;
        private final ModelPart rightHindLeg;
        private final ModelPart leftHindLeg;
        private final ModelPart rightFrontLeg;
        private final ModelPart leftFrontLeg;

        public FamiliarModel(ModelPart root) {
            super(root);
            head = root.getChild("head");
            body = root.getChild("body");
            rightHindLeg = root.getChild("right_hind_leg");
            leftHindLeg = root.getChild("left_hind_leg");
            rightFrontLeg = root.getChild("right_front_leg");
            leftFrontLeg = root.getChild("left_front_leg");
        }

        static LayerDefinition createLayer() {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            root.addOrReplaceChild("head", cube().texOffs(0, 0).addBox(-4.0F, -4.0F, -8.0F, 8.0F, 8.0F, 8.0F).texOffs(16, 16).addBox(-2.0F, 0.0F, -9.0F, 4.0F, 3.0F, 1.0F),
                    PartPose.offset(0.0F, 12.0F, -6.0F));
            root.addOrReplaceChild("body", cube().texOffs(28, 8).addBox(-5.0F, -10.0F, -7.0F, 10.0F, 16.0F, 8.0F),
                    PartPose.offsetAndRotation(0.0F, 11.0F, 2.0F, Mth.HALF_PI, 0.0F, 0.0F));
            CubeListBuilder leg = cube().texOffs(0, 16).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 6.0F, 4.0F);
            root.addOrReplaceChild("right_hind_leg", leg, PartPose.offset(-3.0F, 18.0F, 7.0F));
            root.addOrReplaceChild("left_hind_leg", leg, PartPose.offset(3.0F, 18.0F, 7.0F));
            root.addOrReplaceChild("right_front_leg", leg, PartPose.offset(-3.0F, 18.0F, -5.0F));
            root.addOrReplaceChild("left_front_leg", leg, PartPose.offset(3.0F, 18.0F, -5.0F));
            return LayerDefinition.create(mesh, 64, 32);
        }

        @Override
        public void setupAnim(PoseState state) {
            super.setupAnim(state);
            head.xRot = state.xRot * Mth.DEG_TO_RAD;
            head.yRot = state.yRot * Mth.DEG_TO_RAD;
            if (state.sitting) {
                body.xRot = 0.7853982F;
                body.y += 3.5F;
                rightHindLeg.xRot = -0.15707964F;
                leftHindLeg.xRot = -0.15707964F;
                rightHindLeg.y = 15.8F;
                leftHindLeg.y = 15.8F;
                rightHindLeg.z = -7.0F;
                leftHindLeg.z = -7.0F;
                rightFrontLeg.xRot = -Mth.HALF_PI;
                leftFrontLeg.xRot = -Mth.HALF_PI;
                rightFrontLeg.y = 21.0F;
                leftFrontLeg.y = 21.0F;
                rightFrontLeg.z = 1.0F;
                leftFrontLeg.z = 1.0F;
            } else {
                float speed = state.walkAnimationSpeed;
                float pos = state.walkAnimationPos;
                rightFrontLeg.xRot = Mth.cos(pos * 0.6662F) * speed;
                leftFrontLeg.xRot = Mth.cos(pos * 0.6662F + Mth.PI) * speed;
                rightHindLeg.xRot = Mth.cos(pos * 0.6662F + Mth.PI) * speed;
                leftHindLeg.xRot = Mth.cos(pos * 0.6662F) * speed;
            }
        }
    }

    public static class FamiliarRenderer extends MobRenderer<SpectralFamiliar, PoseState, FamiliarModel> {
        public FamiliarRenderer(EntityRendererProvider.Context context) {
            super(context, new FamiliarModel(context.bakeLayer(FAMILIAR)), 0.4F);
        }

        @Override
        public Identifier getTextureLocation(PoseState state) {
            return Identifier.withDefaultNamespace("textures/entity/pig/pig_temperate.png");
        }

        @Override
        public PoseState createRenderState() {
            return new PoseState();
        }

        @Override
        public void extractRenderState(SpectralFamiliar entity, PoseState state, float partialTicks) {
            super.extractRenderState(entity, state, partialTicks);
            state.sitting = entity.isInSittingPose();
        }
    }
}
