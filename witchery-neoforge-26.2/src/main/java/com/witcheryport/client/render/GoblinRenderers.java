package com.witcheryport.client.render;

import com.witcheryport.Witchery;
import com.witcheryport.entity.Goblin;
import com.witcheryport.entity.GoblinGulg;
import com.witcheryport.entity.GoblinMog;
import com.witcheryport.entity.Vampire;
import com.witcheryport.registry.WitcheryEntities;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.ArmedModel;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.world.entity.HumanoidArm;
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
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * The goblins (small trader, brawler Gulg, archer Mog) and the vampire, drawn with the legacy biped boxes: the same
 * texture offsets and pivots, the same arm and leg swing. TODO: the worn clothes of the vampire,
 * the aimed-bow pose of Mog, the mining swing of working goblins.
 */
public final class GoblinRenderers {
    public static final ModelLayerLocation GOBLIN = layer("goblin");
    public static final ModelLayerLocation GULG = layer("goblingulg");
    public static final ModelLayerLocation MOG = layer("goblinmog");
    public static final ModelLayerLocation VAMPIRE = layer("vampire");

    private GoblinRenderers() {
    }

    private static ModelLayerLocation layer(String name) {
        return new ModelLayerLocation(Identifier.fromNamespaceAndPath(Witchery.MODID, name), "main");
    }

    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath(Witchery.MODID, "textures/entity/" + name + ".png");
    }

    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(GOBLIN, GoblinRenderers::goblinLayer);
        event.registerLayerDefinition(GULG, GoblinRenderers::gulgLayer);
        event.registerLayerDefinition(MOG, GoblinRenderers::mogLayer);
        event.registerLayerDefinition(VAMPIRE, GoblinRenderers::vampireLayer);
    }

    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(WitcheryEntities.GOBLIN.get(), GoblinRenderer::new);
        event.registerEntityRenderer(WitcheryEntities.GOBLINGULG.get(), context -> new FixedRenderer<GoblinGulg>(context, GULG, "gulg", 0.6F));
        event.registerEntityRenderer(WitcheryEntities.GOBLINMOG.get(), context -> new FixedRenderer<GoblinMog>(context, MOG, "mog", 0.6F));
        event.registerEntityRenderer(WitcheryEntities.VAMPIRE.get(), context -> new FixedRenderer<Vampire>(context, VAMPIRE, "vampire", 0.5F));
    }

    // --- layer definitions (legacy boxes, feet at y = 24) ---

    private static PartDefinition limb(PartDefinition root, String name, int u, int v, float x, float y, float z, float w, float h, float d, float px, float py) {
        return root.addOrReplaceChild(name, CubeListBuilder.create().mirror().texOffs(u, v).addBox(x, y, z, w, h, d), PartPose.offset(px, py, 0.0F));
    }

    private static LayerDefinition goblinLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("head", CubeListBuilder.create().mirror()
                .texOffs(0, 0).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F)
                .texOffs(34, 3).addBox(-0.5F, -6.0F, -5.0F, 1.0F, 3.0F, 1.0F)
                .texOffs(34, 0).addBox(-0.5F, -5.0F, -6.0F, 1.0F, 1.0F, 1.0F)
                .texOffs(33, 9).addBox(-0.5F, -4.0F, -7.0F, 1.0F, 2.0F, 2.0F)
                .texOffs(46, 0).addBox(6.0F, -7.0F, 0.0F, 2.0F, 2.0F, 1.0F)
                .texOffs(39, 0).addBox(4.0F, -7.0F, 0.0F, 2.0F, 3.0F, 1.0F)
                .texOffs(39, 0).addBox(-6.0F, -7.0F, 0.0F, 2.0F, 3.0F, 1.0F)
                .texOffs(46, 0).addBox(-8.0F, -7.0F, 0.0F, 2.0F, 2.0F, 1.0F), PartPose.offset(0.0F, 11.0F, 0.0F));
        limb(root, "body", 16, 16, -4.0F, 0.0F, -2.0F, 8.0F, 7.0F, 4.0F, 0.0F, 11.0F);
        limb(root, "right_arm", 40, 16, -3.0F, -3.0F, -2.0F, 4.0F, 12.0F, 4.0F, -5.0F, 12.0F);
        limb(root, "left_arm", 40, 16, -1.0F, -3.0F, -2.0F, 4.0F, 12.0F, 4.0F, 5.0F, 12.0F);
        limb(root, "right_leg", 0, 16, -2.0F, 0.0F, -2.0F, 4.0F, 6.0F, 4.0F, -2.0F, 18.0F);
        limb(root, "left_leg", 0, 16, -2.0F, 0.0F, -2.0F, 4.0F, 6.0F, 4.0F, 2.0F, 18.0F);
        return LayerDefinition.create(mesh, 64, 32);
    }

    private static CubeListBuilder godHead() {
        return CubeListBuilder.create().mirror()
                .texOffs(0, 0).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F)
                .texOffs(0, 4).addBox(-2.0F, -4.0F, -5.0F, 1.0F, 2.0F, 1.0F)
                .texOffs(0, 4).addBox(1.0F, -4.0F, -5.0F, 1.0F, 2.0F, 1.0F)
                .texOffs(25, 0).addBox(-1.0F, -6.0F, -6.0F, 2.0F, 3.0F, 2.0F)
                .texOffs(34, 0).addBox(-2.0F, -2.0F, -6.0F, 4.0F, 1.0F, 2.0F);
    }

    private static LayerDefinition gulgLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("head", godHead(), PartPose.offset(0.0F, 0.0F, 0.0F));
        root.addOrReplaceChild("body", CubeListBuilder.create().mirror().texOffs(16, 16).addBox(-4.0F, 0.0F, -2.0F, 8.0F, 4.0F, 4.0F)
                .texOffs(12, 35).addBox(-5.0F, -8.0F, -3.0F, 10.0F, 8.0F, 6.0F), PartPose.offset(0.0F, 8.0F, 0.0F));
        limb(root, "right_arm", 40, 14, -3.0F, -2.0F, -2.0F, 4.0F, 16.0F, 4.0F, -6.0F, 2.0F);
        limb(root, "left_arm", 40, 14, 0.0F, -2.0F, -2.0F, 4.0F, 16.0F, 4.0F, 5.0F, 2.0F);
        limb(root, "right_leg", 0, 16, -2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, -2.0F, 12.0F);
        limb(root, "left_leg", 0, 16, -2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, 2.0F, 12.0F);
        return LayerDefinition.create(mesh, 64, 64);
    }

    private static LayerDefinition mogLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("head", godHead(), PartPose.offset(0.0F, 0.0F, 0.0F));
        root.addOrReplaceChild("body", CubeListBuilder.create().mirror().texOffs(16, 16).addBox(-4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F)
                .texOffs(14, 34).addBox(-4.5F, 12.0F, -2.5F, 9.0F, 11.0F, 5.0F), PartPose.offset(0.0F, 0.0F, 0.0F));
        root.addOrReplaceChild("chest", CubeListBuilder.create().mirror().texOffs(35, 5).addBox(-4.0F, -2.0F, -5.0F, 8.0F, 4.0F, 4.0F),
                PartPose.offsetAndRotation(0.0F, 2.0F, 0.0F, 0.7853982F, 0.0F, 0.0F));
        limb(root, "right_arm", 40, 14, -3.0F, -2.0F, -2.0F, 4.0F, 14.0F, 4.0F, -5.0F, 2.0F);
        limb(root, "left_arm", 40, 14, -1.0F, -2.0F, -2.0F, 4.0F, 14.0F, 4.0F, 5.0F, 2.0F);
        limb(root, "right_leg", 0, 16, -2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, -2.0F, 12.0F);
        limb(root, "left_leg", 0, 16, -2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, 2.0F, 12.0F);
        return LayerDefinition.create(mesh, 64, 64);
    }

    private static LayerDefinition vampireLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(28, 46).addBox(-4.0F, -10.0F, -4.0F, 8.0F, 10.0F, 8.0F),
                PartPose.offset(0.0F, 0.0F, 0.0F));
        head.addOrReplaceChild("nose", CubeListBuilder.create().texOffs(52, 46).addBox(-1.0F, -1.0F, -6.0F, 2.0F, 4.0F, 2.0F), PartPose.offset(0.0F, -2.0F, 0.0F));
        root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(16, 16).addBox(-4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F)
                .texOffs(0, 38).addBox(-4.0F, 0.0F, -3.0F, 8.0F, 18.0F, 6.0F, new CubeDeformation(0.5F)), PartPose.offset(0.0F, 0.0F, 0.0F));
        root.addOrReplaceChild("right_arm", CubeListBuilder.create().texOffs(40, 16).addBox(-3.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F), PartPose.offset(-5.0F, 2.0F, 0.0F));
        root.addOrReplaceChild("left_arm", CubeListBuilder.create().mirror().texOffs(40, 16).addBox(-1.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F), PartPose.offset(5.0F, 2.0F, 0.0F));
        root.addOrReplaceChild("right_leg", CubeListBuilder.create().texOffs(0, 16).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F), PartPose.offset(-1.9F, 12.0F, 0.0F));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create().mirror().texOffs(0, 16).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F), PartPose.offset(1.9F, 12.0F, 0.0F));
        return LayerDefinition.create(mesh, 64, 64);
    }

    // --- the shared biped model ---

    public static class BipedState extends ArmedEntityRenderState {
        public int profession;
        public boolean worshipping;
    }

    public static class BipedModel extends EntityModel<BipedState> implements ArmedModel<BipedState> {
        private final ModelPart head;
        private final ModelPart body;
        private final ModelPart rightArm;
        private final ModelPart leftArm;
        private final ModelPart rightLeg;
        private final ModelPart leftLeg;
        private final ModelPart chest;

        public BipedModel(ModelPart root) {
            super(root);
            head = root.getChild("head");
            body = root.getChild("body");
            rightArm = root.getChild("right_arm");
            leftArm = root.getChild("left_arm");
            rightLeg = root.getChild("right_leg");
            leftLeg = root.getChild("left_leg");
            chest = root.hasChild("chest") ? root.getChild("chest") : null;
        }

        @Override
        public void translateToHand(BipedState state, HumanoidArm arm, PoseStack poseStack) {
            (arm == HumanoidArm.RIGHT ? rightArm : leftArm).translateAndRotate(poseStack);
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
            rightLeg.xRot = Mth.cos(pos * 0.6662F) * 1.4F * speed;
            leftLeg.xRot = Mth.cos(pos * 0.6662F + Mth.PI) * 1.4F * speed;
            if (!state.rightHandItemStack.isEmpty()) rightArm.xRot = rightArm.xRot * 0.5F - Mth.PI / 10.0F;
            if (!state.leftHandItemStack.isEmpty()) leftArm.xRot = leftArm.xRot * 0.5F - Mth.PI / 10.0F;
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
            if (state.worshipping) {
                body.xRot = 0.5F;
                rightArm.xRot -= 2.2F;
                leftArm.xRot -= 2.2F;
                rightLeg.z = 3.0F;
                leftLeg.z = 3.0F;
                head.xRot = 0.5F;
                head.y = 13.0F;
                body.y = 13.0F;
            }
            float age = state.ageInTicks;
            rightArm.zRot += Mth.cos(age * 0.09F) * 0.05F + 0.05F;
            leftArm.zRot -= Mth.cos(age * 0.09F) * 0.05F + 0.05F;
            rightArm.xRot += Mth.sin(age * 0.067F) * 0.05F;
            leftArm.xRot -= Mth.sin(age * 0.067F) * 0.05F;
            if (chest != null) {
                chest.yRot = body.yRot;
            }
        }
    }

    public static class GoblinRenderer extends MobRenderer<Goblin, BipedState, BipedModel> {
        private final ItemModelResolver items;

        public GoblinRenderer(EntityRendererProvider.Context context) {
            super(context, new BipedModel(context.bakeLayer(GOBLIN)), 0.3F);
            items = context.getItemModelResolver();
            addLayer(new ItemInHandLayer<>(this));
        }

        @Override
        public Identifier getTextureLocation(BipedState state) {
            return switch (state.profession) {
                case 0 -> texture("goblin2");
                case 2 -> texture("goblin4");
                case 3 -> texture("goblin3");
                default -> texture("goblin");
            };
        }

        @Override
        public BipedState createRenderState() {
            return new BipedState();
        }

        @Override
        public void extractRenderState(Goblin entity, BipedState state, float partialTicks) {
            super.extractRenderState(entity, state, partialTicks);
            state.attackTime = entity.getAttackAnim(partialTicks);
            state.profession = entity.getProfession();
            state.worshipping = entity.isWorshipping();
            ArmedEntityRenderState.extractArmedEntityRenderState(entity, state, items, partialTicks);
        }
    }

    public static class FixedRenderer<T extends net.minecraft.world.entity.Mob> extends MobRenderer<T, BipedState, BipedModel> {
        private final Identifier texture;
        private final ItemModelResolver items;
        private final boolean goblinGod;

        public FixedRenderer(EntityRendererProvider.Context context, ModelLayerLocation layer, String texture, float shadow) {
            super(context, new BipedModel(context.bakeLayer(layer)), shadow);
            this.texture = texture(texture);
            this.items = context.getItemModelResolver();
            this.goblinGod = layer.equals(MOG) || layer.equals(GULG);
            if (goblinGod) {
                addLayer(new ItemInHandLayer<>(this));
                addLayer(new MagicalGlintLayer<>(this, MagicalGlint.Style.CYAN));
            }
        }

        @Override
        public Identifier getTextureLocation(BipedState state) {
            return texture;
        }

        @Override
        public BipedState createRenderState() {
            return new BipedState();
        }

        @Override
        public void extractRenderState(T entity, BipedState state, float partialTicks) {
            super.extractRenderState(entity, state, partialTicks);
            state.attackTime = entity.getAttackAnim(partialTicks);
            if (goblinGod) {
                ArmedEntityRenderState.extractArmedEntityRenderState(entity, state, items, partialTicks);
            }
        }
    }
}
