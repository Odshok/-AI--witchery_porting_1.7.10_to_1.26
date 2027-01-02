package com.witcheryport.client.render;

import com.witcheryport.Witchery;
import com.witcheryport.client.render.GoblinRenderers.BipedModel;
import com.witcheryport.entity.Reflection;
import com.witcheryport.entity.WingedMonkey;
import com.witcheryport.registry.WitcheryEntities;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.CatRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * The winged monkey (legacy boxes: hunched body, bat wings that flap in the air and fold on the ground, tail, tinted by its
 * feather colour), the reflection (a plain biped in the mirror texture) and the witch cat (the vanilla cat model; its black
 * coat is chosen when it is born). TODO: the reflection wearing the owner skin, held items.
 */
public final class MonkeyRenderers {
    public static final ModelLayerLocation MONKEY = new ModelLayerLocation(Identifier.fromNamespaceAndPath(Witchery.MODID, "wingedmonkey"), "main");
    public static final ModelLayerLocation REFLECTION = new ModelLayerLocation(Identifier.fromNamespaceAndPath(Witchery.MODID, "reflection"), "main");
    private static final float[][] COLORS = { { 1.0F, 1.0F, 1.0F }, { 0.85F, 0.5F, 0.2F }, { 0.7F, 0.3F, 0.85F }, { 0.4F, 0.6F, 0.85F }, { 0.9F, 0.9F, 0.2F }, { 0.5F, 0.8F, 0.1F },
            { 0.95F, 0.5F, 0.65F }, { 0.3F, 0.3F, 0.3F }, { 0.6F, 0.6F, 0.6F }, { 0.3F, 0.5F, 0.6F }, { 0.5F, 0.25F, 0.7F }, { 0.2F, 0.3F, 0.7F }, { 0.4F, 0.3F, 0.2F },
            { 0.4F, 0.5F, 0.2F }, { 0.6F, 0.2F, 0.2F }, { 0.1F, 0.1F, 0.1F } };

    private MonkeyRenderers() {
    }

    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath(Witchery.MODID, "textures/entity/" + name + ".png");
    }

    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(MONKEY, MonkeyRenderers::monkeyLayer);
        event.registerLayerDefinition(REFLECTION, () -> WitchRenderers.biped(64, 32, false, false));
    }

    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(WitcheryEntities.WINGEDMONKEY.get(), MonkeyRenderer::new);
        event.registerEntityRenderer(WitcheryEntities.REFLECTION.get(),
                context -> new WitchRenderers.SimpleRenderer<Reflection>(context, new BipedModel(context.bakeLayer(REFLECTION)), "reflection", 0.5F));
        event.registerEntityRenderer(WitcheryEntities.WITCHCAT.get(), CatRenderer::new);
        event.registerEntityRenderer(WitcheryEntities.LEGACY_CAT.get(), CatRenderer::new);
    }

    private static LayerDefinition monkeyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0).addBox(-3.0F, -4.0F, -3.0F, 6.0F, 6.0F, 5.0F), PartPose.offset(0.0F, 12.0F, -1.5F));
        head.addOrReplaceChild("ear_right", CubeListBuilder.create().texOffs(18, 14).addBox(-4.5F, -2.5F, -1.5F, 2.0F, 3.0F, 1.0F), PartPose.ZERO);
        head.addOrReplaceChild("ear_left", CubeListBuilder.create().mirror().texOffs(18, 14).addBox(2.5F, -2.5F, -1.5F, 2.0F, 3.0F, 1.0F), PartPose.ZERO);
        head.addOrReplaceChild("face", CubeListBuilder.create().texOffs(5, 12).addBox(-2.5F, -3.5F, -3.5F, 5.0F, 5.0F, 1.0F), PartPose.ZERO);
        head.addOrReplaceChild("nose", CubeListBuilder.create().texOffs(9, 19).addBox(-2.0F, -1.5F, -4.5F, 4.0F, 3.0F, 1.0F), PartPose.ZERO);
        root.addOrReplaceChild("tail", CubeListBuilder.create().texOffs(18, 23).addBox(-0.5F, -7.8F, -0.5F, 1.0F, 8.0F, 1.0F),
                PartPose.offsetAndRotation(0.0F, 18.5F, 5.3F, -0.63739425F, 0.0F, 0.0F));
        root.addOrReplaceChild("right_arm", CubeListBuilder.create().texOffs(0, 19).addBox(-2.0F, -1.1F, -1.0F, 2.0F, 11.0F, 2.0F),
                PartPose.offsetAndRotation(-3.5F, 14.0F, 0.0F, -0.18203785F, 0.0F, 0.0F));
        root.addOrReplaceChild("left_arm", CubeListBuilder.create().mirror().texOffs(0, 19).addBox(-0.5F, -1.0F, -1.0F, 2.0F, 11.0F, 2.0F),
                PartPose.offsetAndRotation(4.0F, 14.0F, 0.0F, -0.18203785F, 0.0F, 0.0F));
        root.addOrReplaceChild("right_leg", CubeListBuilder.create().texOffs(9, 25).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 5.0F, 2.0F), PartPose.offset(-1.4F, 19.0F, 4.7F));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create().mirror().texOffs(9, 25).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 5.0F, 2.0F), PartPose.offset(1.4F, 19.0F, 4.7F));
        root.addOrReplaceChild("shoulder", CubeListBuilder.create().texOffs(32, 0).addBox(-3.5F, -3.0F, -3.0F, 7.0F, 5.0F, 7.0F),
                PartPose.offsetAndRotation(0.0F, 16.0F, 1.0F, Mth.HALF_PI, 0.0F, 0.0F));
        root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(36, 12).addBox(-2.5F, -2.0F, -3.0F, 5.0F, 7.0F, 5.0F),
                PartPose.offsetAndRotation(0.0F, 15.8F, 2.0F, 0.59184116F, 0.0F, 0.0F));
        root.addOrReplaceChild("wing_right", CubeListBuilder.create().texOffs(28, 25).addBox(-12.0F, -0.5F, -3.0F, 12.0F, 1.0F, 6.0F),
                PartPose.offsetAndRotation(-1.0F, 14.0F, 2.5F, -0.68294734F, 0.3642502F, 0.5462881F));
        root.addOrReplaceChild("wing_left", CubeListBuilder.create().mirror().texOffs(28, 25).addBox(0.0F, -0.5F, -3.0F, 12.0F, 1.0F, 6.0F),
                PartPose.offsetAndRotation(1.0F, 14.0F, 2.5F, -0.68294734F, -0.3642502F, -0.5462881F));
        return LayerDefinition.create(mesh, 64, 32);
    }

    public static class MonkeyState extends LivingEntityRenderState {
        public boolean flying;
        public boolean sitting;
        public int color;
    }

    public static class MonkeyModel extends EntityModel<MonkeyState> {
        private final ModelPart head;
        private final ModelPart body;
        private final ModelPart rightArm;
        private final ModelPart leftArm;
        private final ModelPart rightLeg;
        private final ModelPart leftLeg;
        private final ModelPart wingRight;
        private final ModelPart wingLeft;

        public MonkeyModel(ModelPart root) {
            super(root);
            head = root.getChild("head");
            body = root.getChild("body");
            rightArm = root.getChild("right_arm");
            leftArm = root.getChild("left_arm");
            rightLeg = root.getChild("right_leg");
            leftLeg = root.getChild("left_leg");
            wingRight = root.getChild("wing_right");
            wingLeft = root.getChild("wing_left");
        }

        @Override
        public void setupAnim(MonkeyState state) {
            super.setupAnim(state);
            head.yRot = state.yRot * Mth.DEG_TO_RAD;
            head.xRot = state.xRot * Mth.DEG_TO_RAD;
            float age = state.ageInTicks;
            rightArm.zRot = 0.0F;
            leftArm.zRot = 0.0F;
            rightLeg.zRot = 0.0F;
            leftLeg.zRot = 0.0F;
            rightLeg.z = 4.7F;
            leftLeg.z = 4.7F;
            rightLeg.y = 19.0F;
            leftLeg.y = 19.0F;
            body.y = 15.8F;
            body.xRot = 0.59184116F;
            if (!state.flying) {
                wingLeft.xRot = -0.68294734F;
                wingLeft.yRot = -0.3642502F;
                wingLeft.zRot = -0.5462881F;
                wingRight.xRot = -0.68294734F;
                wingRight.yRot = 0.3642502F;
                wingRight.zRot = 0.5462881F;
                rightArm.xRot = -0.18203785F;
                leftArm.xRot = -0.18203785F;
                rightLeg.xRot = 0.0F;
                leftLeg.xRot = 0.0F;
                wingLeft.y = 14.0F;
                wingRight.y = 14.0F;
            } else {
                wingRight.zRot = Mth.cos(age * 0.5F) * Mth.PI * 0.2F * 2.0F + 0.2F;
                wingRight.xRot = 0.0F;
                wingRight.y = 12.0F;
                wingLeft.zRot = -wingRight.zRot;
                wingLeft.xRot = 0.0F;
                wingLeft.y = 12.0F;
                rightArm.xRot = 0.2F + Mth.sin(age * 0.067F) * 0.05F;
                leftArm.xRot = 0.2F - Mth.sin(age * 0.067F) * 0.05F;
                rightArm.zRot += Mth.cos(age * 0.09F) * 0.05F + 0.05F;
                leftArm.zRot -= Mth.cos(age * 0.09F) * 0.05F + 0.05F;
                rightLeg.xRot = 0.1F + Mth.sin(age * 0.067F) * 0.05F;
                leftLeg.xRot = 0.1F - Mth.sin(age * 0.067F) * 0.05F;
            }
            if (state.sitting) {
                rightLeg.xRot = -1.3F;
                leftLeg.xRot = -1.3F;
                rightLeg.z = 2.0F;
                leftLeg.z = 2.0F;
                rightLeg.y = 21.0F;
                leftLeg.y = 21.0F;
                body.xRot = 0.1F;
                body.y = 17.0F;
            }
        }
    }

    public static class MonkeyRenderer extends MobRenderer<WingedMonkey, MonkeyState, MonkeyModel> {
        public MonkeyRenderer(EntityRendererProvider.Context context) {
            super(context, new MonkeyModel(context.bakeLayer(MONKEY)), 0.3F);
        }

        @Override
        public Identifier getTextureLocation(MonkeyState state) {
            return texture("wingedmonkey");
        }

        @Override
        public MonkeyState createRenderState() {
            return new MonkeyState();
        }

        @Override
        public void extractRenderState(WingedMonkey entity, MonkeyState state, float partialTicks) {
            super.extractRenderState(entity, state, partialTicks);
            state.flying = !entity.onGround();
            state.sitting = entity.isInSittingPose();
            state.color = entity.getFeatherColor();
        }

        @Override
        protected int getModelTint(MonkeyState state) {
            if (state.color == 0) {
                return 0xFFFFFFFF;
            }
            float[] c = COLORS[state.color & 15];
            int r = (int) (Mth.clamp(c[0] * 0.15686274F + 0.41568628F, 0.0F, 1.0F) * 255.0F);
            int g = (int) (Mth.clamp(c[1] * 0.15686274F + 0.3137255F, 0.0F, 1.0F) * 255.0F);
            int b = (int) (Mth.clamp(c[2] * 0.15686274F + 0.24313726F, 0.0F, 1.0F) * 255.0F);
            return 0xFF000000 | r << 16 | g << 8 | b;
        }
    }
}
