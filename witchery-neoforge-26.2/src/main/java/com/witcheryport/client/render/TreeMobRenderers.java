package com.witcheryport.client.render;

import com.witcheryport.Witchery;
import com.witcheryport.entity.Ent;
import com.witcheryport.entity.HornedHuntsman;
import com.witcheryport.entity.Treefyd;
import com.witcheryport.registry.WitcheryEntities;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * The treefyd (a stalk with leaves, petals and four feet), the ent (a huge trunk with arms, eight root legs, a leaf crown
 * and a face that shows while it hunts) and the Horned Huntsman (a hunched horned giant with a spear), drawn with the
 * legacy boxes. TODO: the inner leaf layers of the ent (they used a second texture size).
 */
public final class TreeMobRenderers {
    public static final ModelLayerLocation TREEFYD = layer("treefyd");
    public static final ModelLayerLocation ENT = layer("ent");
    public static final ModelLayerLocation HUNTSMAN = layer("hornedhuntsman");

    private TreeMobRenderers() {
    }

    private static ModelLayerLocation layer(String name) {
        return new ModelLayerLocation(Identifier.fromNamespaceAndPath(Witchery.MODID, name), "main");
    }

    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath(Witchery.MODID, "textures/entity/" + name + ".png");
    }

    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(TREEFYD, TreeMobRenderers::treefydLayer);
        event.registerLayerDefinition(ENT, TreeMobRenderers::entLayer);
        event.registerLayerDefinition(HUNTSMAN, TreeMobRenderers::huntsmanLayer);
    }

    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(WitcheryEntities.TREEFYD.get(), context -> new TreeRenderer<Treefyd>(context, TREEFYD, "treefyd", 0.5F, TreefydModel::new));
        event.registerEntityRenderer(WitcheryEntities.ENT.get(), context -> new TreeRenderer<Ent>(context, ENT, "ent", 1.0F, EntModel::new));
        event.registerEntityRenderer(WitcheryEntities.HORNEDHUNTSMAN.get(), context -> new TreeRenderer<HornedHuntsman>(context, HUNTSMAN, "avatar", 1.0F, HuntsmanModel::new));
    }

    private static PartDefinition box(PartDefinition parent, String name, int u, int v, float x, float y, float z, float w, float h, float d, float px, float py, float pz,
            float rx, float ry, float rz) {
        return parent.addOrReplaceChild(name, CubeListBuilder.create().mirror().texOffs(u, v).addBox(x, y, z, w, h, d), PartPose.offsetAndRotation(px, py, pz, rx, ry, rz));
    }

    // --- layers ---

    private static LayerDefinition treefydLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("head", CubeListBuilder.create().mirror()
                .texOffs(0, 24).addBox(-2.0F, -4.0F, -2.0F, 4.0F, 4.0F, 4.0F)
                .texOffs(0, 0).addBox(-5.0F, -7.0F, 0.0F, 10.0F, 10.0F, 0.0F)
                .texOffs(25, 18).addBox(0.0F, -3.0F, -6.0F, 0.0F, 10.0F, 4.0F), PartPose.offset(0.0F, 3.0F, 0.0F));
        box(root, "body", 16, 14, -1.0F, 0.0F, -1.0F, 2.0F, 16.0F, 2.0F, 0.0F, 3.0F, 0.0F, 0.0F, 0.0F, 0.0F);
        box(root, "shape_v", 40, 6, 0.0F, 0.0F, -6.0F, 0.0F, 14.0F, 12.0F, 0.0F, 6.0F, 0.0F, 0.0F, 0.7853982F, 0.0F);
        box(root, "leaves_h", 40, 0, -6.0F, 0.0F, 0.0F, 12.0F, 14.0F, 0.0F, 0.0F, 6.0F, 0.0F, 0.0F, 0.7853982F, 0.0F);
        box(root, "base", 15, 6, 0.0F, 0.0F, 0.0F, 6.0F, 1.0F, 6.0F, -3.0F, 19.0F, -3.0F, 0.0F, 0.0F, 0.0F);
        box(root, "leg3", 0, 16, -2.0F, 0.0F, -2.0F, 4.0F, 4.0F, 4.0F, -2.0F, 20.0F, -4.0F, 0.0F, 0.0F, 0.0F);
        box(root, "leg4", 0, 16, -2.0F, 0.0F, -2.0F, 4.0F, 4.0F, 4.0F, 2.0F, 20.0F, -4.0F, 0.0F, 0.0F, 0.0F);
        box(root, "leg1", 0, 16, -2.0F, 0.0F, -2.0F, 4.0F, 4.0F, 4.0F, -2.0F, 20.0F, 4.0F, 0.0F, 0.0F, 0.0F);
        box(root, "leg2", 0, 16, -2.0F, 0.0F, -2.0F, 4.0F, 4.0F, 4.0F, 2.0F, 20.0F, 4.0F, 0.0F, 0.0F, 0.0F);
        return LayerDefinition.create(mesh, 64, 32);
    }

    private static LayerDefinition entLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        box(root, "arm_left", 82, 0, 0.0F, -22.0F, -3.0F, 6.0F, 24.0F, 6.0F, 8.0F, -4.0F, 0.0F, 0.0F, 0.0F, 0.0F);
        box(root, "arm_right", 82, 0, -6.0F, -22.0F, -3.0F, 6.0F, 24.0F, 6.0F, -8.0F, -4.0F, 0.0F, 0.0F, 0.0F, 0.0F);
        box(root, "body", 0, 50, -8.0F, -46.0F, -8.0F, 16.0F, 48.0F, 16.0F, 0.0F, 20.0F, 0.0F, 0.0F, 0.0F, 0.0F);
        box(root, "face", 0, 116, -8.0F, -46.0F, -9.0F, 16.0F, 24.0F, 16.0F, 0.0F, 20.0F, 0.0F, 0.0F, 0.0F, 0.0F);
        // eight root legs: {x pivot, z pivot, box x, yaw}
        float[][] roots = {{4.0F, -1.0F, -3.0F, 0.5759587F}, {4.0F, 0.0F, -3.0F, 0.2792527F}, {4.0F, 1.0F, -3.0F, -0.2792527F}, {4.0F, 2.0F, -3.0F, -0.5759587F},
                {-4.0F, -1.0F, -13.0F, -0.5759587F}, {-4.0F, 0.0F, -13.0F, -0.2792527F}, {-4.0F, 1.0F, -13.0F, 0.2792527F}, {-4.0F, 2.0F, -13.0F, 0.5759587F}};
        for (int i = 0; i < roots.length; i++) {
            box(root, "root" + i, 18, 0, roots[i][2], -1.0F, -1.0F, 16.0F, 2.0F, 2.0F, roots[i][0], 20.0F, roots[i][1], 0.0F, roots[i][3], roots[i][0] > 0 ? 0.1919862F : -0.1919862F);
        }
        box(root, "leaves_base", 0, 180, 0.0F, 0.0F, 0.0F, 60.0F, 16.0F, 60.0F, -30.0F, -42.0F, -30.0F, 0.0F, 0.0F, 0.0F);
        box(root, "leaves_top", 56, 130, 0.0F, 0.0F, 0.0F, 32.0F, 16.0F, 32.0F, -16.0F, -58.0F, -16.0F, 0.0F, 0.0F, 0.0F);
        return LayerDefinition.create(mesh, 256, 256);
    }

    private static LayerDefinition huntsmanLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition head = box(root, "head", 4, 112, -4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F, 0.0F, -16.0F, 0.0F, 0.0F, 0.0F, 0.0F);
        box(head, "horns", 0, 88, -10.0F, -24.0F, 0.0F, 20.0F, 17.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
        box(root, "body", 12, 61, -6.0F, 0.0F, -3.0F, 12.0F, 8.0F, 6.0F, 0.0F, -8.0F, 0.0F, 0.0F, 0.0F, 0.0F);
        box(root, "chest", 0, 43, 0.0F, 0.0F, 0.0F, 20.0F, 8.0F, 10.0F, -10.0F, -16.0F, -5.0F, 0.0F, 0.0F, 0.0F);
        box(root, "hips", 8, 75, -7.0F, 0.0F, -4.0F, 14.0F, 4.0F, 8.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F, 0.0F);
        PartDefinition rightArm = box(root, "right_arm", 72, 50, -4.0F, -2.0F, -2.0F, 4.0F, 13.0F, 4.0F, -10.0F, -13.0F, 0.0F, 0.0F, 0.0F, 0.0F);
        PartDefinition rightFore = box(rightArm, "right_forearm", 68, 67, -3.0F, 0.0F, -3.0F, 6.0F, 14.0F, 6.0F, -2.0F, 10.0F, 0.0F, -0.5235988F, 0.0F, 0.0F);
        PartDefinition spear = rightFore.addOrReplaceChild("spear", CubeListBuilder.create().mirror()
                .texOffs(61, 14).addBox(-0.5F, -30.0F, -0.5F, 1.0F, 50.0F, 1.0F)
                .texOffs(60, 8).addBox(-1.5F, -35.0F, 0.0F, 3.0F, 6.0F, 0.0F)
                .texOffs(60, 5).addBox(0.0F, -35.0F, -1.5F, 0.0F, 6.0F, 3.0F), PartPose.offsetAndRotation(0.0F, 12.0F, 0.0F, 1.5F, 0.0F, 0.0F));
        PartDefinition leftArm = box(root, "left_arm", 72, 50, 0.0F, -2.0F, -2.0F, 4.0F, 13.0F, 4.0F, 10.0F, -13.0F, 0.0F, 0.0F, 0.0F, 0.0F);
        box(leftArm, "left_forearm", 68, 67, -3.0F, 0.0F, -3.0F, 6.0F, 14.0F, 6.0F, 2.0F, 10.0F, 0.0F, -0.5235988F, 0.0F, 0.0F);
        for (String side : new String[] {"right", "left"}) {
            float x = side.equals("right") ? -4.0F : 4.0F;
            PartDefinition leg = box(root, side + "_leg", 72, 0, -2.0F, 0.0F, -2.0F, 4.0F, 10.0F, 4.0F, x, 3.0F, -1.0F, 0.5235988F, 0.0F, 0.0F);
            PartDefinition shin = box(leg, side + "_shin", 68, 14, -3.0F, -2.0F, -3.0F, 6.0F, 14.0F, 6.0F, 0.0F, 10.0F, 5.0F, -0.9F, 0.0F, 0.0F);
            box(shin, side + "_foot", 69, 34, -2.0F, 0.0F, -5.0F, 4.0F, 3.0F, 7.0F, 0.0F, 10.0F, 0.0F, 0.5F, 0.0F, 0.0F);
        }
        return LayerDefinition.create(mesh, 128, 128);
    }

    // --- state, models, renderer ---

    public static class TreeState extends LivingEntityRenderState {
        public float attackTime;
        public boolean screaming;
    }

    /** The legacy triangle wave used to swing limbs. */
    private static float triangle(float value, float period) {
        return (Math.abs(value % period - period * 0.5F) - period * 0.25F) / (period * 0.25F);
    }

    public static class TreefydModel extends EntityModel<TreeState> {
        private final ModelPart head;
        private final ModelPart leg1;
        private final ModelPart leg2;
        private final ModelPart leg3;
        private final ModelPart leg4;

        public TreefydModel(ModelPart root) {
            super(root);
            head = root.getChild("head");
            leg1 = root.getChild("leg1");
            leg2 = root.getChild("leg2");
            leg3 = root.getChild("leg3");
            leg4 = root.getChild("leg4");
        }

        @Override
        public void setupAnim(TreeState state) {
            super.setupAnim(state);
            head.yRot = state.yRot * Mth.DEG_TO_RAD;
            head.xRot = state.xRot * Mth.DEG_TO_RAD;
            float pos = state.walkAnimationPos;
            float speed = state.walkAnimationSpeed;
            leg1.xRot = Mth.cos(pos * 0.6662F) * 1.4F * speed;
            leg2.xRot = Mth.cos(pos * 0.6662F + Mth.PI) * 1.4F * speed;
            leg3.xRot = Mth.cos(pos * 0.6662F + Mth.PI) * 1.4F * speed;
            leg4.xRot = Mth.cos(pos * 0.6662F) * 1.4F * speed;
        }
    }

    public static class EntModel extends EntityModel<TreeState> {
        private final ModelPart armLeft;
        private final ModelPart armRight;
        private final ModelPart face;
        private final ModelPart[] roots = new ModelPart[8];

        public EntModel(ModelPart root) {
            super(root);
            armLeft = root.getChild("arm_left");
            armRight = root.getChild("arm_right");
            face = root.getChild("face");
            for (int i = 0; i < roots.length; i++) {
                roots[i] = root.getChild("root" + i);
            }
        }

        @Override
        public void setupAnim(TreeState state) {
            super.setupAnim(state);
            face.visible = state.screaming;
            float pos = state.walkAnimationPos;
            float speed = state.walkAnimationSpeed;
            float timer = state.attackTime > 0.0F ? (1.0F - state.attackTime) * 10.0F : 0.0F;
            if (timer > 0.0F) {
                armRight.xRot = 3.0F - 1.3F * triangle(timer, 10.0F);
                armLeft.xRot = 2.5F - 1.2F * triangle(timer, 10.0F);
            } else {
                armRight.xRot = 0.0F;
                armLeft.xRot = 0.0F;
                armRight.zRot = (-0.2F + 0.1F * triangle(pos, 13.0F)) * speed - 0.1F;
                armLeft.zRot = (0.2F - 0.1F * triangle(pos, 13.0F)) * speed + 0.1F;
            }
            float quarter = 0.7853982F;
            float yaw = 0.3926991F;
            // legacy legs 1..8 (index 0 unused): base tilt, base yaw, phase of the walk wave, sign
            float[] baseZ = {0, -quarter, quarter, -quarter * 0.74F, quarter * 0.74F, -quarter * 0.74F, quarter * 0.74F, -quarter, quarter};
            float[] baseY = {0, yaw * 2.0F, -yaw * 2.0F, yaw, -yaw, -yaw, yaw, -yaw * 2.0F, yaw * 2.0F};
            float[] phases = {0.0F, Mth.PI, Mth.HALF_PI, 4.712389F};
            int[] legOfRoot = {8, 6, 4, 2, 7, 5, 3, 1};
            for (int i = 0; i < roots.length; i++) {
                int leg = legOfRoot[i];
                float phase = phases[(leg - 1) / 2];
                float sign = leg % 2 == 1 ? 1.0F : -1.0F;
                float sway = -(Mth.cos(pos * 0.6662F * 2.0F + phase) * 0.4F) * speed;
                float lift = Math.abs(Mth.sin(pos * 0.6662F + phase) * 0.4F) * speed;
                roots[i].zRot = baseZ[leg] + sign * lift;
                roots[i].yRot = baseY[leg] + sign * sway;
            }
        }
    }

    public static class HuntsmanModel extends EntityModel<TreeState> {
        private final ModelPart head;
        private final ModelPart rightArm;
        private final ModelPart leftArm;
        private final ModelPart rightLeg;
        private final ModelPart leftLeg;
        private final ModelPart rightShin;
        private final ModelPart leftShin;
        private final ModelPart rightFoot;
        private final ModelPart leftFoot;

        public HuntsmanModel(ModelPart root) {
            super(root);
            head = root.getChild("head");
            rightArm = root.getChild("right_arm");
            leftArm = root.getChild("left_arm");
            rightLeg = root.getChild("right_leg");
            leftLeg = root.getChild("left_leg");
            rightShin = rightLeg.getChild("right_shin");
            leftShin = leftLeg.getChild("left_shin");
            rightFoot = rightShin.getChild("right_foot");
            leftFoot = leftShin.getChild("left_foot");
        }

        @Override
        public void setupAnim(TreeState state) {
            super.setupAnim(state);
            head.yRot = state.yRot * Mth.DEG_TO_RAD;
            head.xRot = state.xRot * Mth.DEG_TO_RAD;
            float pos = state.walkAnimationPos;
            float speed = state.walkAnimationSpeed;
            leftLeg.xRot = -1.3F * triangle(pos, 13.0F) * speed + 0.5F;
            rightLeg.xRot = 1.3F * triangle(pos, 13.0F) * speed + 0.5F;
            leftShin.xRot = 0.8F * (rightLeg.xRot - 0.5F) - 1.0F;
            rightShin.xRot = 0.8F * (leftLeg.xRot - 0.5F) - 1.0F;
            leftFoot.xRot = Math.max(1.4F * (leftLeg.xRot - 0.5F) + 0.5F, 0.2F);
            rightFoot.xRot = Math.max(1.4F * (rightLeg.xRot - 0.5F) + 0.5F, 0.2F);
            float timer = state.attackTime > 0.0F ? (1.0F - state.attackTime) * 10.0F : 0.0F;
            if (timer > 0.0F) {
                rightArm.xRot = -2.0F + 1.5F * triangle(timer, 10.0F);
            } else {
                rightArm.xRot = (-0.2F + 1.5F * triangle(pos, 13.0F)) * speed * 0.2F;
                leftArm.xRot = (-0.2F - 1.5F * triangle(pos, 13.0F)) * speed * 0.2F;
            }
        }
    }

    public static class TreeRenderer<T extends Mob> extends MobRenderer<T, TreeState, EntityModel<TreeState>> {
        private final Identifier texture;

        public TreeRenderer(EntityRendererProvider.Context context, ModelLayerLocation layer, String texture, float shadow,
                java.util.function.Function<ModelPart, EntityModel<TreeState>> model) {
            super(context, model.apply(context.bakeLayer(layer)), shadow);
            this.texture = texture(texture);
            if (layer.equals(HUNTSMAN)) addLayer(new MagicalGlintLayer<>(this, MagicalGlint.Style.GREEN));
        }

        @Override
        public Identifier getTextureLocation(TreeState state) {
            return texture;
        }

        @Override
        public TreeState createRenderState() {
            return new TreeState();
        }

        @Override
        public void extractRenderState(T entity, TreeState state, float partialTicks) {
            super.extractRenderState(entity, state, partialTicks);
            state.attackTime = entity.getAttackAnim(partialTicks);
            state.screaming = entity instanceof Ent ent && ent.isScreaming();
        }
    }
}
