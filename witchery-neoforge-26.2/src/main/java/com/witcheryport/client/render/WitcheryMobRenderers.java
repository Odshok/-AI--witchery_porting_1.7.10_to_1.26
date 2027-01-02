package com.witcheryport.client.render;

import java.util.Set;

import com.mojang.blaze3d.vertex.PoseStack;
import com.witcheryport.Witchery;
import com.witcheryport.entity.Demon;
import com.witcheryport.entity.Imp;
import com.witcheryport.entity.Toad;
import com.witcheryport.registry.WitcheryEntities;

import net.minecraft.client.model.AdultAndBabyModelPair;
import net.minecraft.client.model.BabyModelTransform;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.CreeperRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.SpiderRenderer;
import net.minecraft.client.renderer.entity.ZombieRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * Models and renderers of the ported Witchery creatures. The models are the legacy boxes (same texture offsets, same
 * rotation points); the illusions simply use the vanilla renderers of the creature they imitate.
 */
public final class WitcheryMobRenderers {
    public static final ModelLayerLocation TOAD = layer("toad");
    private static final ModelLayerLocation TOAD_BABY = layer("toad_baby");
    public static final ModelLayerLocation IMP = layer("imp");
    public static final ModelLayerLocation DEMON = layer("demon");

    private WitcheryMobRenderers() {
    }

    private static ModelLayerLocation layer(String name) {
        return new ModelLayerLocation(Identifier.fromNamespaceAndPath(Witchery.MODID, name), "main");
    }

    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath(Witchery.MODID, "textures/entity/" + name + ".png");
    }

    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(TOAD, ToadModel::createLayer);
        event.registerLayerDefinition(TOAD_BABY, () -> ToadModel.createLayer()
                .apply(new BabyModelTransform(true, 10, 0, Set.of("head"))));
        event.registerLayerDefinition(IMP, ImpModel::createLayer);
        event.registerLayerDefinition(DEMON, DemonModel::createLayer);
        UndeadMobRenderers.registerLayers(event);
        FamiliarRenderers.registerLayers(event);
        SmallMobRenderers.registerLayers(event);
        GoblinRenderers.registerLayers(event);
        TreeMobRenderers.registerLayers(event);
        WerewolfRenderers.registerLayers(event);
        DeathRenderers.registerLayers(event);
        WitchRenderers.registerLayers(event);
        MonkeyRenderers.registerLayers(event);
    }

    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(WitcheryEntities.ILLUSION_CREEPER.get(), CreeperRenderer::new);
        event.registerEntityRenderer(WitcheryEntities.ILLUSION_SPIDER.get(), SpiderRenderer::new);
        event.registerEntityRenderer(WitcheryEntities.ILLUSION_ZOMBIE.get(), ZombieRenderer::new);
        event.registerEntityRenderer(WitcheryEntities.TOAD.get(), ToadRenderer::new);
        event.registerEntityRenderer(WitcheryEntities.BOLT.get(), BoltRenderer::new);
        event.registerEntityRenderer(WitcheryEntities.BREW.get(), net.minecraft.client.renderer.entity.ThrownItemRenderer::new);
        event.registerEntityRenderer(WitcheryEntities.SPELL.get(), SpellProjectileRenderer::new);
        event.registerEntityRenderer(WitcheryEntities.DROPLET.get(), net.minecraft.client.renderer.entity.NoopRenderer::new);
        event.registerEntityRenderer(WitcheryEntities.SPLATTER.get(), net.minecraft.client.renderer.entity.NoopRenderer::new);
        event.registerEntityRenderer(WitcheryEntities.EYE.get(), net.minecraft.client.renderer.entity.NoopRenderer::new);
        event.registerEntityRenderer(WitcheryEntities.SOULFIRE.get(),
                context -> new net.minecraft.client.renderer.entity.ThrownItemRenderer<>(context, 0.75F, true));
        event.registerEntityRenderer(WitcheryEntities.GRENADE.get(), net.minecraft.client.renderer.entity.ThrownItemRenderer::new);
        event.registerEntityRenderer(WitcheryEntities.IMP.get(), ImpRenderer::new);
        event.registerEntityRenderer(WitcheryEntities.DEMON.get(), DemonRenderer::new);
        UndeadMobRenderers.registerRenderers(event);
        FamiliarRenderers.registerRenderers(event);
        SmallMobRenderers.registerRenderers(event);
        GoblinRenderers.registerRenderers(event);
        TreeMobRenderers.registerRenderers(event);
        WerewolfRenderers.registerRenderers(event);
        DeathRenderers.registerRenderers(event);
        WitchRenderers.registerRenderers(event);
        MonkeyRenderers.registerRenderers(event);
        event.registerEntityRenderer(WitcheryEntities.COVEN_WITCH.get(), CovenWitchRenderer::new);
    }

    // --- toad ---

    public static class ToadModel extends EntityModel<LivingEntityRenderState> {
        private final ModelPart head;
        private final ModelPart armRight;
        private final ModelPart armLeft;
        private final ModelPart legRight;
        private final ModelPart legLeft;

        public ToadModel(ModelPart root) {
            super(root);
            head = root.getChild("head");
            armRight = root.getChild("arm_right");
            armLeft = root.getChild("arm_left");
            legRight = root.getChild("leg_right");
            legLeft = root.getChild("leg_left");
        }

        static LayerDefinition createLayer() {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            root.addOrReplaceChild("head", CubeListBuilder.create().mirror()
                    .texOffs(0, 5).addBox(-2.0F, -1.0F, -4.0F, 4.0F, 2.0F, 4.0F)
                    .texOffs(0, 0).addBox(-2.5F, -3.0F, -3.0F, 2.0F, 2.0F, 2.0F)
                    .texOffs(8, 0).addBox(0.5F, -3.0F, -3.0F, 2.0F, 2.0F, 2.0F), PartPose.offset(0.0F, 20.0F, -1.0F));
            root.addOrReplaceChild("body", CubeListBuilder.create().mirror().texOffs(0, 12).addBox(-2.0F, -1.0F, 0.0F, 4.0F, 2.0F, 5.0F),
                    PartPose.offsetAndRotation(0.0F, 20.0F, -1.0F, -0.4833219F, 0.0F, 0.0F));
            root.addOrReplaceChild("arm_right", CubeListBuilder.create().mirror().texOffs(13, 26).addBox(-1.0F, 0.0F, 0.0F, 1.0F, 4.0F, 1.0F),
                    PartPose.offsetAndRotation(-2.0F, 20.0F, -1.0F, -0.3346075F, 0.0F, 0.0F));
            root.addOrReplaceChild("arm_left", CubeListBuilder.create().mirror().texOffs(18, 26).addBox(0.0F, 0.0F, 0.0F, 1.0F, 4.0F, 1.0F),
                    PartPose.offsetAndRotation(2.0F, 20.0F, -1.0F, -0.3346075F, 0.0F, 0.0F));
            root.addOrReplaceChild("leg_right", CubeListBuilder.create().mirror()
                    .texOffs(0, 20).addBox(-2.0F, -1.0F, -2.0F, 2.0F, 2.0F, 3.0F)
                    .texOffs(0, 26).addBox(-3.0F, 1.0F, -4.0F, 3.0F, 0.0F, 3.0F), PartPose.offset(-2.0F, 23.0F, 3.0F));
            root.addOrReplaceChild("leg_left", CubeListBuilder.create().mirror()
                    .texOffs(11, 20).addBox(0.0F, -1.0F, -2.0F, 2.0F, 2.0F, 3.0F)
                    .texOffs(0, 26).addBox(0.0F, 1.0F, -4.0F, 3.0F, 0.0F, 3.0F), PartPose.offset(2.0F, 23.0F, 3.0F));
            return LayerDefinition.create(mesh, 32, 32);
        }

        @Override
        public void setupAnim(LivingEntityRenderState state) {
            super.setupAnim(state);
            head.yRot = state.yRot * Mth.DEG_TO_RAD;
            head.xRot = state.xRot * Mth.DEG_TO_RAD;
            float speed = state.walkAnimationSpeed;
            float pos = state.walkAnimationPos;
            float hop = Mth.cos(pos * 0.6662F) * 1.4F * speed + (Math.abs(speed) > 0.1F ? 0.5F : 0.0F);
            legLeft.xRot = hop;
            legRight.xRot = hop;
            armLeft.xRot = Mth.cos(pos * 0.6662F + Mth.PI) * 1.4F * speed;
            armRight.xRot = Mth.cos(pos * 0.6662F) * 1.4F * speed;
        }
    }

    public static final class ToadState extends LivingEntityRenderState {
        int skinTint;
    }

    public static class ToadRenderer extends MobRenderer<Toad, ToadState, ToadModel> {
        private final AdultAndBabyModelPair<ToadModel> models;

        public ToadRenderer(EntityRendererProvider.Context context) {
            super(context, new ToadModel(context.bakeLayer(TOAD)), 0.3F);
            models = new AdultAndBabyModelPair<>(model, new ToadModel(context.bakeLayer(TOAD_BABY)));
        }

        @Override
        public Identifier getTextureLocation(ToadState state) {
            return texture("toad");
        }

        @Override
        public ToadState createRenderState() {
            return new ToadState();
        }

        @Override
        public void submit(ToadState state, PoseStack pose, SubmitNodeCollector nodes, CameraRenderState camera) {
            model = models.getModel(state.isBaby);
            super.submit(state, pose, nodes, camera);
        }

        @Override
        protected int getModelTint(ToadState state) {
            return state.skinTint;
        }

        @Override
        public void extractRenderState(Toad entity, ToadState state, float partialTicks) {
            super.extractRenderState(entity, state, partialTicks);
            state.skinTint = FamiliarAnimalTint.toad(entity.familiarColor());
        }
    }

    // --- imp ---

    public static class ImpModel extends EntityModel<LivingEntityRenderState> {
        private final ModelPart head;
        private final ModelPart rightArm;
        private final ModelPart leftArm;
        private final ModelPart rightLeg;
        private final ModelPart leftLeg;

        public ImpModel(ModelPart root) {
            super(root);
            head = root.getChild("head");
            rightArm = root.getChild("right_arm");
            leftArm = root.getChild("left_arm");
            rightLeg = root.getChild("right_leg");
            leftLeg = root.getChild("left_leg");
        }

        static LayerDefinition createLayer() {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create().mirror().texOffs(0, 0).addBox(-5.0F, -8.0F, -4.0F, 10.0F, 8.0F, 10.0F),
                    PartPose.offset(0.0F, 8.0F, 0.0F));
            head.addOrReplaceChild("horn_left", CubeListBuilder.create().mirror().texOffs(0, 21).addBox(-1.0F, -5.0F, -1.0F, 2.0F, 5.0F, 2.0F),
                    PartPose.offsetAndRotation(4.0F, -5.0F, 0.0F, 0.4089647F, 0.0F, 0.7435722F));
            head.addOrReplaceChild("horn_right", CubeListBuilder.create().mirror().texOffs(0, 21).addBox(-1.0F, -5.0F, -1.0F, 2.0F, 5.0F, 2.0F),
                    PartPose.offsetAndRotation(-4.0F, -5.0F, 0.0F, 0.4089647F, 0.0F, -0.7435722F));
            head.addOrReplaceChild("nose", CubeListBuilder.create().mirror().texOffs(9, 21).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 4.0F, 2.0F),
                    PartPose.offsetAndRotation(0.0F, -4.0F, -3.0F, -0.9666439F, 0.0F, 0.0F));
            root.addOrReplaceChild("body", CubeListBuilder.create().mirror().texOffs(0, 48).addBox(-4.0F, 0.0F, -4.0F, 8.0F, 9.0F, 7.0F),
                    PartPose.offset(0.0F, 9.0F, 0.0F));
            root.addOrReplaceChild("chest", CubeListBuilder.create().mirror().texOffs(4, 41).addBox(-4.0F, 0.0F, -2.0F, 6.0F, 2.0F, 4.0F),
                    PartPose.offset(1.0F, 8.0F, 0.0F));
            root.addOrReplaceChild("right_arm", CubeListBuilder.create().mirror().texOffs(41, 0).addBox(-2.0F, -2.0F, -1.5F, 3.0F, 13.0F, 3.0F),
                    PartPose.offset(-5.0F, 11.0F, 0.0F));
            root.addOrReplaceChild("left_arm", CubeListBuilder.create().mirror().texOffs(41, 0).addBox(-1.0F, -2.0F, -1.5F, 3.0F, 13.0F, 3.0F),
                    PartPose.offset(5.0F, 11.0F, 0.0F));
            root.addOrReplaceChild("right_leg", CubeListBuilder.create().mirror().texOffs(33, 48).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 6.0F, 3.0F),
                    PartPose.offset(-1.5F, 18.0F, 0.0F));
            root.addOrReplaceChild("left_leg", CubeListBuilder.create().mirror().texOffs(33, 48).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 6.0F, 3.0F),
                    PartPose.offset(1.5F, 18.0F, 0.0F));
            root.addOrReplaceChild("wing_right", CubeListBuilder.create().mirror().texOffs(23, 21).addBox(0.0F, 0.0F, 0.0F, 14.0F, 21.0F, 0.0F),
                    PartPose.offsetAndRotation(-2.0F, 10.0F, -1.0F, 0.3047198F, -0.6698132F, -0.6283185F));
            root.addOrReplaceChild("wing_left", CubeListBuilder.create().mirror().texOffs(23, 21).addBox(0.0F, 0.0F, 0.0F, 14.0F, 21.0F, 0.0F),
                    PartPose.offsetAndRotation(2.0F, 10.0F, -1.0F, -0.3047198F, 3.811406F, 0.6283185F));
            return LayerDefinition.create(mesh, 64, 64);
        }

        @Override
        public void setupAnim(LivingEntityRenderState state) {
            super.setupAnim(state);
            head.yRot = state.yRot * Mth.DEG_TO_RAD;
            head.xRot = state.xRot * Mth.DEG_TO_RAD;
            float pos = state.walkAnimationPos;
            float speed = state.walkAnimationSpeed;
            rightArm.xRot = Mth.cos(pos * 0.6662F + Mth.PI) * 2.0F * speed * 0.5F;
            leftArm.xRot = Mth.cos(pos * 0.6662F) * 2.0F * speed * 0.5F;
            rightLeg.xRot = Mth.cos(pos * 0.6662F) * 1.4F * speed;
            leftLeg.xRot = Mth.cos(pos * 0.6662F + Mth.PI) * 1.4F * speed;
            float age = state.ageInTicks;
            rightArm.zRot = Mth.cos(age * 0.09F) * 0.05F + 0.05F;
            leftArm.zRot = -(Mth.cos(age * 0.09F) * 0.05F + 0.05F);
            rightArm.xRot += Mth.sin(age * 0.067F) * 0.05F;
            leftArm.xRot -= Mth.sin(age * 0.067F) * 0.05F;
        }
    }

    public static class ImpRenderer extends MobRenderer<Imp, LivingEntityRenderState, ImpModel> {
        public ImpRenderer(EntityRendererProvider.Context context) {
            super(context, new ImpModel(context.bakeLayer(IMP)), 0.3F);
        }

        @Override
        public Identifier getTextureLocation(LivingEntityRenderState state) {
            return texture("imp");
        }

        @Override
        public LivingEntityRenderState createRenderState() {
            return new LivingEntityRenderState();
        }
    }

    // --- demon ---

    public static class DemonRenderState extends LivingEntityRenderState {
        public float attackTimer;
    }

    public static class DemonModel extends EntityModel<DemonRenderState> {
        private final ModelPart head;
        private final ModelPart rightArm;
        private final ModelPart leftArm;
        private final ModelPart rightLeg;
        private final ModelPart leftLeg;

        public DemonModel(ModelPart root) {
            super(root);
            head = root.getChild("head");
            rightArm = root.getChild("right_arm");
            leftArm = root.getChild("left_arm");
            rightLeg = root.getChild("right_leg");
            leftLeg = root.getChild("left_leg");
        }

        static LayerDefinition createLayer() {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            root.addOrReplaceChild("head", CubeListBuilder.create().mirror()
                    .texOffs(0, 0).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F)
                    .texOffs(0, 16).addBox(4.0F, -12.0F, -0.5F, 1.0F, 8.0F, 1.0F)
                    .texOffs(0, 16).addBox(-5.0F, -12.0F, -0.5F, 1.0F, 8.0F, 1.0F)
                    .texOffs(4, 16).addBox(1.0F, -4.0F, -5.0F, 1.0F, 2.0F, 1.0F)
                    .texOffs(8, 16).addBox(-2.0F, -2.0F, -6.0F, 4.0F, 1.0F, 2.0F)
                    .texOffs(20, 16).addBox(-1.0F, -6.0F, -6.0F, 2.0F, 3.0F, 2.0F)
                    .texOffs(4, 16).addBox(-2.0F, -4.0F, -5.0F, 1.0F, 2.0F, 1.0F), PartPose.offset(0.0F, -9.0F, 0.0F));
            root.addOrReplaceChild("body", CubeListBuilder.create().mirror().texOffs(64, 0).addBox(-4.0F, 0.0F, -3.0F, 8.0F, 14.0F, 6.0F),
                    PartPose.offset(0.0F, -9.0F, 0.0F));
            root.addOrReplaceChild("right_arm", CubeListBuilder.create().mirror().texOffs(48, 0).addBox(-3.0F, -2.0F, -2.0F, 4.0F, 20.0F, 4.0F),
                    PartPose.offset(-5.0F, -7.0F, 0.0F));
            root.addOrReplaceChild("left_arm", CubeListBuilder.create().mirror().texOffs(48, 0).addBox(-1.0F, -2.0F, -2.0F, 4.0F, 20.0F, 4.0F),
                    PartPose.offset(5.0F, -7.0F, 0.0F));
            root.addOrReplaceChild("right_leg", CubeListBuilder.create().mirror().texOffs(32, 0).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 20.0F, 4.0F),
                    PartPose.offset(-2.0F, 4.0F, 0.0F));
            root.addOrReplaceChild("left_leg", CubeListBuilder.create().texOffs(32, 0).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 20.0F, 4.0F),
                    PartPose.offset(2.0F, 4.0F, 0.0F));
            root.addOrReplaceChild("wing_right", CubeListBuilder.create().mirror().texOffs(93, 0).addBox(0.0F, 0.0F, 0.0F, 14.0F, 21.0F, 0.0F),
                    PartPose.offsetAndRotation(1.0F, -8.0F, 3.0F, 0.3047198F, -0.6698132F, -0.6283185F));
            root.addOrReplaceChild("wing_left", CubeListBuilder.create().mirror().texOffs(93, 0).addBox(0.0F, 0.0F, 0.0F, 14.0F, 21.0F, 0.0F),
                    PartPose.offsetAndRotation(-1.0F, -8.0F, 3.0F, -0.3047198F, 3.811406F, 0.6283185F));
            return LayerDefinition.create(mesh, 128, 32);
        }

        /** The legacy triangle wave used for swinging the limbs. */
        private static float triangle(float value, float period) {
            return (Math.abs(value % period - period * 0.5F) - period * 0.25F) / (period * 0.25F);
        }

        @Override
        public void setupAnim(DemonRenderState state) {
            super.setupAnim(state);
            head.yRot = state.yRot * Mth.DEG_TO_RAD;
            head.xRot = state.xRot * Mth.DEG_TO_RAD;
            leftLeg.xRot = -1.5F * triangle(state.walkAnimationPos, 13.0F) * state.walkAnimationSpeed;
            rightLeg.xRot = 1.5F * triangle(state.walkAnimationPos, 13.0F) * state.walkAnimationSpeed;
            if (state.attackTimer > 0.0F) {
                rightArm.xRot = -2.0F + 1.5F * triangle(state.attackTimer, 10.0F);
            } else {
                rightArm.xRot = (-0.2F + 1.5F * triangle(state.walkAnimationPos, 13.0F)) * state.walkAnimationSpeed;
                leftArm.xRot = (-0.2F - 1.5F * triangle(state.walkAnimationPos, 13.0F)) * state.walkAnimationSpeed;
            }
        }
    }

    public static class DemonRenderer extends MobRenderer<Demon, DemonRenderState, DemonModel> {
        public DemonRenderer(EntityRendererProvider.Context context) {
            super(context, new DemonModel(context.bakeLayer(DEMON)), 0.7F);
        }

        @Override
        public Identifier getTextureLocation(DemonRenderState state) {
            return texture("demon");
        }

        @Override
        public DemonRenderState createRenderState() {
            return new DemonRenderState();
        }

        @Override
        public void extractRenderState(Demon entity, DemonRenderState state, float partialTicks) {
            super.extractRenderState(entity, state, partialTicks);
            int timer = entity.getAttackTimer();
            state.attackTimer = timer > 0 ? timer - partialTicks : 0.0F;
        }
    }
}
