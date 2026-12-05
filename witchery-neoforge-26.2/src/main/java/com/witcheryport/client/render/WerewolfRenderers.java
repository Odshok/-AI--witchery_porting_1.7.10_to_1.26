package com.witcheryport.client.render;

import com.witcheryport.Witchery;
import com.witcheryport.client.render.GoblinRenderers.BipedState;
import com.witcheryport.entity.Wolfman;
import com.witcheryport.registry.WitcheryEntities;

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
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.VillagerRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * The wolfman, drawn with the legacy model: a hunched body leaning forward, long snouted head with two ears, a tail and
 * legs of two parts each. The werevillager is a plain villager to look at. TODO: worn armour, held items, the sitting pose.
 */
public final class WerewolfRenderers {
    public static final ModelLayerLocation WOLFMAN = new ModelLayerLocation(Identifier.fromNamespaceAndPath(Witchery.MODID, "wolfman"), "main");
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(Witchery.MODID, "textures/entity/wolfman.png");
    private static final float LEAN = 0.4098033F;

    private WerewolfRenderers() {
    }

    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(WOLFMAN, WerewolfRenderers::layer);
    }

    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(WitcheryEntities.WOLFMAN.get(), WolfmanRenderer::new);
        event.registerEntityRenderer(WitcheryEntities.WEREVILLAGER.get(), VillagerRenderer::new);
    }

    private static LayerDefinition layer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-3.0F, -6.0F, -2.0F, 6.0F, 6.0F, 4.0F, new CubeDeformation(0.05F))
                .texOffs(16, 14).addBox(-3.0F, -8.0F, 1.0F, 2.0F, 2.0F, 1.0F)
                .texOffs(16, 14).addBox(1.0F, -8.0F, 1.0F, 2.0F, 2.0F, 1.0F)
                .texOffs(0, 10).addBox(-1.5F, -3.1F, -5.0F, 3.0F, 3.0F, 4.0F), PartPose.offset(0.0F, 0.0F, -2.0F));
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 35).addBox(-5.0F, 0.0F, -3.9F, 10.0F, 7.0F, 8.0F),
                PartPose.offsetAndRotation(0.0F, -0.1F, -2.0F, LEAN, 0.0F, 0.0F));
        body.addOrReplaceChild("lower", CubeListBuilder.create().texOffs(3, 50).addBox(-4.0F, 2.0F, -2.3F, 8.0F, 7.0F, 5.0F), PartPose.offset(0.0F, 5.0F, -1.5F));
        root.addOrReplaceChild("tail", CubeListBuilder.create().texOffs(55, 52).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 10.0F, 2.0F),
                PartPose.offsetAndRotation(0.0F, 11.9F, 3.6F, 0.59184116F, 0.0F, 0.0F));
        leg(root, "left_leg", true, 2.0F);
        leg(root, "right_leg", false, -2.0F);
        root.addOrReplaceChild("left_arm", CubeListBuilder.create().mirror().texOffs(38, 46).addBox(-1.0F, -2.0F, -2.0F, 4.0F, 14.0F, 4.0F), PartPose.offset(6.0F, 2.0F, 0.0F));
        root.addOrReplaceChild("right_arm", CubeListBuilder.create().texOffs(38, 46).addBox(-3.0F, -2.0F, -2.0F, 4.0F, 14.0F, 4.0F), PartPose.offset(-5.8F, 2.0F, 0.0F));
        return LayerDefinition.create(mesh, 64, 64);
    }

    private static void leg(PartDefinition root, String name, boolean mirror, float x) {
        CubeListBuilder upper = CubeListBuilder.create();
        CubeListBuilder lower = CubeListBuilder.create();
        if (mirror) {
            upper.mirror();
        }
        upper.texOffs(38, 0).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 7.0F, 4.0F);
        lower.texOffs(38, 13).addBox(-2.0F, 3.5F, 2.0F, 4.0F, 8.0F, 4.0F);
        PartDefinition leg = root.addOrReplaceChild(name, upper, PartPose.offsetAndRotation(x, 12.0F, 0.0F, -LEAN, 0.0F, 0.0F));
        leg.addOrReplaceChild("lower", lower, PartPose.ZERO);
    }

    public static class WolfmanModel extends EntityModel<BipedState> {
        private final ModelPart head;
        private final ModelPart body;
        private final ModelPart tail;
        private final ModelPart rightArm;
        private final ModelPart leftArm;
        private final ModelPart rightLeg;
        private final ModelPart leftLeg;

        public WolfmanModel(ModelPart root) {
            super(root);
            head = root.getChild("head");
            body = root.getChild("body");
            tail = root.getChild("tail");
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
            rightArm.xRot = Mth.cos(pos * 0.6662F + Mth.PI) * 2.0F * speed * 0.5F;
            leftArm.xRot = Mth.cos(pos * 0.6662F) * 2.0F * speed * 0.5F;
            rightArm.yRot = 0.0F;
            leftArm.yRot = 0.0F;
            rightArm.zRot = 0.0F;
            leftArm.zRot = 0.0F;
            rightLeg.xRot = Math.max(-LEAN + Mth.cos(pos * 0.6662F) * 1.4F * speed, -0.8F);
            leftLeg.xRot = Math.max(-LEAN + Mth.cos(pos * 0.6662F + Mth.PI) * 1.4F * speed, -0.8F);
            body.yRot = 0.0F;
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
            float age = state.ageInTicks;
            tail.xRot = 0.59184116F;
            tail.zRot = 0.0F;
            if (speed > 0.1F) {
                tail.xRot += speed - 0.1F;
                tail.zRot += 5.0F * Mth.cos(age * 0.09F) * 0.05F + 0.05F;
            } else {
                tail.zRot += 3.0F * Mth.cos(age * 0.09F) * 0.05F + 0.05F;
            }
            rightArm.zRot += Mth.cos(age * 0.09F) * 0.05F + 0.05F;
            leftArm.zRot -= Mth.cos(age * 0.09F) * 0.05F + 0.05F;
            rightArm.xRot += Mth.sin(age * 0.067F) * 0.05F;
            leftArm.xRot -= Mth.sin(age * 0.067F) * 0.05F;
        }
    }

    public static class WolfmanRenderer extends MobRenderer<Wolfman, BipedState, WolfmanModel> {
        public WolfmanRenderer(EntityRendererProvider.Context context) {
            super(context, new WolfmanModel(context.bakeLayer(WOLFMAN)), 0.5F);
        }

        @Override
        public Identifier getTextureLocation(BipedState state) {
            return TEXTURE;
        }

        @Override
        public BipedState createRenderState() {
            return new BipedState();
        }

        @Override
        public void extractRenderState(Wolfman entity, BipedState state, float partialTicks) {
            super.extractRenderState(entity, state, partialTicks);
            state.attackTime = entity.getAttackAnim(partialTicks);
        }
    }
}
