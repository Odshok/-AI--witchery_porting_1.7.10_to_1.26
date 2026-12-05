package com.witcheryport.client.render;

import com.witcheryport.Witchery;
import com.witcheryport.client.render.GoblinRenderers.BipedState;
import com.witcheryport.entity.Death;
import com.witcheryport.entity.LordOfTorment;
import com.witcheryport.entity.Spirit;
import com.witcheryport.registry.WitcheryEntities;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HorseRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * Death (cowled skull, long robe, a scythe held out in front), the Lord of Torment (winged, horned demon with a beard and
 * four arms) and the spirits (a small glowing stack of plates tinted by its feather colour, translucent). Legacy boxes and
 * pivots. The horse of Death is a plain horse. TODO: the scythe swing, the spirits' bobbing.
 */
public final class DeathRenderers {
    public static final ModelLayerLocation DEATH = layer("death");
    public static final ModelLayerLocation LORD = layer("lordoftorment");
    public static final ModelLayerLocation SPIRIT = layer("spirit");

    private DeathRenderers() {
    }

    private static ModelLayerLocation layer(String name) {
        return new ModelLayerLocation(Identifier.fromNamespaceAndPath(Witchery.MODID, name), "main");
    }

    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath(Witchery.MODID, "textures/entity/" + name + ".png");
    }

    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(DEATH, DeathRenderers::deathLayer);
        event.registerLayerDefinition(LORD, DeathRenderers::lordLayer);
        event.registerLayerDefinition(SPIRIT, DeathRenderers::spiritLayer);
    }

    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(WitcheryEntities.DEATH.get(), DeathRenderer::new);
        event.registerEntityRenderer(WitcheryEntities.LORDOFTORMENT.get(), LordRenderer::new);
        event.registerEntityRenderer(WitcheryEntities.SPIRIT.get(), SpiritRenderer::new);
        event.registerEntityRenderer(WitcheryEntities.LOSTSOUL.get(), SpiritRenderer::new);
        event.registerEntityRenderer(WitcheryEntities.DEATHHORSE.get(), HorseRenderer::new);
    }

    // --- layers ---

    private static LayerDefinition deathLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("head", CubeListBuilder.create().mirror().texOffs(27, 43).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 10.0F, 8.0F), PartPose.ZERO);
        root.addOrReplaceChild("body", CubeListBuilder.create().mirror().texOffs(16, 16).addBox(-4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F), PartPose.ZERO);
        PartDefinition rightArm = root.addOrReplaceChild("right_arm", CubeListBuilder.create().mirror().texOffs(40, 16).addBox(-3.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F),
                PartPose.offset(-5.0F, 2.0F, 0.0F));
        root.addOrReplaceChild("left_arm", CubeListBuilder.create().mirror().texOffs(40, 16).addBox(-1.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F), PartPose.offset(5.0F, 2.0F, 0.0F));
        root.addOrReplaceChild("right_leg", CubeListBuilder.create().mirror().texOffs(0, 16).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 12.0F, 2.0F), PartPose.offset(-2.0F, 12.0F, 0.0F));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create().mirror().texOffs(0, 16).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 12.0F, 2.0F), PartPose.offset(2.0F, 12.0F, 0.0F));
        root.addOrReplaceChild("robe", CubeListBuilder.create().mirror().texOffs(0, 33).addBox(-4.0F, 0.0F, -2.5F, 8.0F, 23.0F, 5.0F, new CubeDeformation(0.2F, 0.0F, 0.2F)),
                PartPose.ZERO);
        rightArm.addOrReplaceChild("scythe", CubeListBuilder.create().mirror()
                .texOffs(58, 5).addBox(-0.5F, -16.0F, -0.5F, 1.0F, 35.0F, 1.0F)
                .texOffs(36, 0).addBox(0.0F, -16.0F, 0.0F, 13.0F, 4.0F, 0.0F), PartPose.offsetAndRotation(-0.8F, 8.1F, 0.0F, Mth.HALF_PI, 0.0F, 0.0F));
        return LayerDefinition.create(mesh, 64, 64);
    }

    private static LayerDefinition lordLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create().mirror()
                .texOffs(0, 0).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F)
                .texOffs(34, 0).addBox(-3.0F, 0.0F, -4.0F, 1.0F, 7.0F, 1.0F)
                .texOffs(34, 0).addBox(-2.0F, 0.0F, -5.0F, 1.0F, 5.0F, 1.0F)
                .texOffs(34, 0).addBox(-1.0F, 0.0F, -4.0F, 1.0F, 9.0F, 1.0F)
                .texOffs(34, 0).addBox(0.0F, 0.0F, -5.0F, 1.0F, 6.0F, 1.0F)
                .texOffs(34, 0).addBox(1.0F, 0.0F, -4.0F, 1.0F, 4.0F, 1.0F)
                .texOffs(34, 0).addBox(2.0F, 0.0F, -5.0F, 1.0F, 8.0F, 1.0F)
                .texOffs(40, 0).addBox(-3.0F, -4.0F, -5.0F, 6.0F, 4.0F, 1.0F)
                .texOffs(40, 6).addBox(-2.0F, -6.0F, -5.0F, 4.0F, 2.0F, 1.0F), PartPose.offset(0.0F, -6.0F, 0.0F));
        head.addOrReplaceChild("horn_right", CubeListBuilder.create().mirror().texOffs(55, 0).addBox(-2.0F, -15.0F, 0.0F, 1.0F, 9.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.5948578F, 0.0F, -0.1858931F));
        head.addOrReplaceChild("horn_left", CubeListBuilder.create().mirror().texOffs(55, 0).addBox(1.0F, -15.0F, 0.0F, 1.0F, 9.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.5948578F, 0.0F, 0.1858931F));
        root.addOrReplaceChild("body", CubeListBuilder.create().mirror().texOffs(16, 16).addBox(-4.0F, -6.0F, -2.0F, 8.0F, 14.0F, 4.0F), PartPose.ZERO);
        for (String name : new String[] { "right_arm1", "right_arm2" }) {
            root.addOrReplaceChild(name, CubeListBuilder.create().mirror().texOffs(40, 16).addBox(-3.0F, -2.0F, -2.0F, 4.0F, 20.0F, 4.0F), PartPose.offset(-5.0F, -4.0F, 0.0F));
        }
        for (String name : new String[] { "left_arm1", "left_arm2" }) {
            root.addOrReplaceChild(name, CubeListBuilder.create().mirror().texOffs(40, 16).addBox(-1.0F, -2.0F, -2.0F, 4.0F, 20.0F, 4.0F), PartPose.offset(5.0F, -4.0F, 0.0F));
        }
        root.addOrReplaceChild("right_leg", CubeListBuilder.create().mirror().texOffs(0, 16).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 15.0F, 4.0F), PartPose.offset(-2.0F, 8.0F, 0.0F));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create().mirror().texOffs(0, 16).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 15.0F, 4.0F), PartPose.offset(2.0F, 8.0F, 0.0F));
        root.addOrReplaceChild("wing_left", CubeListBuilder.create().mirror().texOffs(0, 42).addBox(-20.0F, -20.0F, 0.0F, 20.0F, 40.0F, 0.0F), PartPose.offset(0.0F, 1.0F, 5.0F));
        root.addOrReplaceChild("wing_right", CubeListBuilder.create().mirror().texOffs(0, 82).addBox(0.0F, -20.0F, 0.0F, 20.0F, 40.0F, 0.0F), PartPose.offset(0.0F, 1.0F, 5.0F));
        return LayerDefinition.create(mesh, 128, 128);
    }

    private static LayerDefinition spiritLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("piece", CubeListBuilder.create().mirror()
                .texOffs(2, 5).addBox(-2.5F, -2.0F, -2.5F, 5.0F, 1.0F, 5.0F)
                .texOffs(2, 21).addBox(-2.5F, 1.0F, -2.5F, 5.0F, 1.0F, 5.0F)
                .texOffs(0, 12).addBox(-3.0F, -1.0F, -3.0F, 6.0F, 2.0F, 6.0F)
                .texOffs(6, 0).addBox(-1.5F, -3.0F, -1.5F, 3.0F, 1.0F, 3.0F)
                .texOffs(6, 28).addBox(-1.5F, 2.0F, -1.5F, 3.0F, 1.0F, 3.0F), PartPose.offset(0.0F, 21.0F, 0.0F));
        return LayerDefinition.create(mesh, 32, 32);
    }

    // --- models ---

    private static void swing(BipedState state, ModelPart body, ModelPart rightArm, ModelPart leftArm, ModelPart head) {
        float swing = state.attackTime;
        if (swing > 0.0F) {
            float turn = Mth.sin(Mth.sqrt(swing) * Mth.TWO_PI) * 0.2F;
            body.yRot = turn;
            rightArm.yRot += turn;
            leftArm.yRot += turn;
            leftArm.xRot += turn;
            float eased = 1.0F - swing;
            eased *= eased;
            eased *= eased;
            eased = 1.0F - eased;
            float lift = Mth.sin(eased * Mth.PI);
            float forward = Mth.sin(swing * Mth.PI) * -(head.xRot - 0.7F) * 0.75F;
            rightArm.xRot -= lift * 1.2F + forward;
            rightArm.yRot += turn * 2.0F;
            rightArm.zRot = Mth.sin(swing * Mth.PI) * -0.4F;
        }
    }

    public static class DeathModel extends EntityModel<BipedState> {
        private final ModelPart head;
        private final ModelPart body;
        private final ModelPart rightArm;
        private final ModelPart leftArm;
        private final ModelPart rightLeg;
        private final ModelPart leftLeg;

        public DeathModel(ModelPart root) {
            super(root);
            head = root.getChild("head");
            body = root.getChild("body");
            rightArm = root.getChild("right_arm");
            leftArm = root.getChild("left_arm");
            rightLeg = root.getChild("right_leg");
            leftLeg = root.getChild("left_leg");
        }

        @Override
        public void setupAnim(BipedState state) {
            super.setupAnim(state);
            head.yRot = state.yRot * Mth.DEG_TO_RAD;
            head.xRot = state.xRot * Mth.DEG_TO_RAD;
            float pos = state.walkAnimationPos;
            float speed = state.walkAnimationSpeed;
            rightArm.xRot = Mth.cos(pos * 0.6662F + Mth.PI) * 2.0F * speed * 0.5F - Mth.HALF_PI;
            leftArm.xRot = Mth.cos(pos * 0.6662F) * 2.0F * speed * 0.5F;
            rightArm.yRot = 0.0F;
            leftArm.yRot = 0.0F;
            rightArm.zRot = 0.0F;
            leftArm.zRot = 0.0F;
            rightLeg.xRot = Mth.cos(pos * 0.6662F) * 1.4F * speed;
            leftLeg.xRot = Mth.cos(pos * 0.6662F + Mth.PI) * 1.4F * speed;
            body.yRot = 0.0F;
            swing(state, body, rightArm, leftArm, head);
        }
    }

    public static class LordModel extends EntityModel<BipedState> {
        private final ModelPart head;
        private final ModelPart body;
        private final ModelPart rightArm1;
        private final ModelPart rightArm2;
        private final ModelPart leftArm1;
        private final ModelPart leftArm2;
        private final ModelPart rightLeg;
        private final ModelPart leftLeg;
        private final ModelPart wingLeft;
        private final ModelPart wingRight;

        public LordModel(ModelPart root) {
            super(root);
            head = root.getChild("head");
            body = root.getChild("body");
            rightArm1 = root.getChild("right_arm1");
            rightArm2 = root.getChild("right_arm2");
            leftArm1 = root.getChild("left_arm1");
            leftArm2 = root.getChild("left_arm2");
            rightLeg = root.getChild("right_leg");
            leftLeg = root.getChild("left_leg");
            wingLeft = root.getChild("wing_left");
            wingRight = root.getChild("wing_right");
        }

        private static float triangle(float value, float period) {
            return (Math.abs(value % period - period * 0.5F) - period * 0.25F) / (period * 0.25F);
        }

        @Override
        public void setupAnim(BipedState state) {
            super.setupAnim(state);
            head.yRot = state.yRot * Mth.DEG_TO_RAD;
            head.xRot = state.xRot * Mth.DEG_TO_RAD;
            float pos = state.walkAnimationPos;
            float speed = state.walkAnimationSpeed;
            float age = state.ageInTicks;
            float armSwing = Mth.cos(3.8077927F) * 2.0F * speed;
            rightArm1.xRot = armSwing * 0.5F;
            rightArm2.xRot = armSwing * 0.25F;
            leftArm1.xRot = Mth.cos(0.6662F) * 2.0F * speed * 0.5F;
            leftArm2.xRot = Mth.cos(0.6662F) * 2.0F * speed * 0.25F;
            rightLeg.xRot = 0.0F;
            leftLeg.xRot = 0.0F;
            if (speed > 0.05F) {
                wingLeft.yRot = 0.4F;
                wingRight.yRot = -0.4F;
            } else {
                wingLeft.yRot = armSwing * 0.5F + Mth.cos(age * 0.09F) * 0.3F;
                wingRight.yRot = armSwing * 0.5F - Mth.cos(age * 0.09F) * 0.3F;
            }
            rightArm1.yRot = 0.0F;
            rightArm2.yRot = 0.0F;
            leftArm1.yRot = 0.0F;
            leftArm2.yRot = 0.0F;
            float sway = Mth.cos(age * 0.09F) * 0.05F + 0.05F;
            rightArm1.zRot = sway;
            rightArm2.zRot = -sway;
            leftArm1.zRot = -sway;
            leftArm2.zRot = sway;
            float bob = Mth.sin(age * 0.067F) * 0.05F;
            rightArm1.xRot += bob;
            rightArm2.xRot -= bob;
            leftArm1.xRot -= bob;
            leftArm2.xRot += bob;
            if (state.attackTime > 0.0F) {
                float t = triangle(state.attackTime * 15.0F, 15.0F);
                rightArm1.xRot = -1.5F + 0.8F * t;
                leftArm1.xRot = -1.5F + 0.8F * t;
                rightArm1.zRot = -(-1.5F + 1.5F * t);
                leftArm1.zRot = -1.5F + 1.5F * t;
                rightArm2.zRot = -(-1.0F + 1.5F * t);
                leftArm2.zRot = -1.0F + 1.5F * t;
            }
        }
    }

    public static class SpiritModel extends EntityModel<SpiritState> {
        public SpiritModel(ModelPart root) {
            super(root);
        }
    }

    // --- renderers ---

    public static class DeathRenderer extends MobRenderer<Death, BipedState, DeathModel> {
        public DeathRenderer(EntityRendererProvider.Context context) {
            super(context, new DeathModel(context.bakeLayer(DEATH)), 0.5F);
        }

        @Override
        public Identifier getTextureLocation(BipedState state) {
            return texture("death");
        }

        @Override
        public BipedState createRenderState() {
            return new BipedState();
        }

        @Override
        public void extractRenderState(Death entity, BipedState state, float partialTicks) {
            super.extractRenderState(entity, state, partialTicks);
            state.attackTime = entity.getAttackAnim(partialTicks);
        }
    }

    public static class LordRenderer extends MobRenderer<LordOfTorment, BipedState, LordModel> {
        public LordRenderer(EntityRendererProvider.Context context) {
            super(context, new LordModel(context.bakeLayer(LORD)), 0.5F);
        }

        @Override
        public Identifier getTextureLocation(BipedState state) {
            return texture("lordoftorment");
        }

        @Override
        public BipedState createRenderState() {
            return new BipedState();
        }

        @Override
        public void extractRenderState(LordOfTorment entity, BipedState state, float partialTicks) {
            super.extractRenderState(entity, state, partialTicks);
            state.attackTime = entity.getAttackAnim(partialTicks);
        }
    }

    public static class SpiritState extends LivingEntityRenderState {
        public int color;
    }

    public static class SpiritRenderer extends MobRenderer<Spirit, SpiritState, SpiritModel> {
        public SpiritRenderer(EntityRendererProvider.Context context) {
            super(context, new SpiritModel(context.bakeLayer(SPIRIT)), 0.0F);
        }

        @Override
        public Identifier getTextureLocation(SpiritState state) {
            return texture("spirit");
        }

        @Override
        public SpiritState createRenderState() {
            return new SpiritState();
        }

        @Override
        public void extractRenderState(Spirit entity, SpiritState state, float partialTicks) {
            super.extractRenderState(entity, state, partialTicks);
            state.color = entity.getFeatherColor();
        }

        @Override
        protected void scale(SpiritState state, PoseStack poseStack) {
            poseStack.translate(0.0F, 0.19F, 0.0F);
            poseStack.scale(0.5F, 0.5F, 0.5F);
            poseStack.translate(0.0F, -0.19F, 0.0F);
        }

        @Override
        protected boolean isBodyVisible(SpiritState state) {
            return false;
        }

        @Override
        protected int getModelTint(SpiritState state) {
            int rgb = state.color > 0 ? state.color & 0xFFFFFF : 0xFFFFFF;
            return 0x99000000 | rgb;
        }
    }
}
