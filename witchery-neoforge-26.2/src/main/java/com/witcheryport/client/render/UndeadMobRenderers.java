package com.witcheryport.client.render;

import com.witcheryport.Witchery;
import com.witcheryport.entity.Banshee;
import com.witcheryport.entity.Hellhound;
import com.witcheryport.entity.Mandrake;
import com.witcheryport.entity.Mindrake;
import com.witcheryport.entity.Nightmare;
import com.witcheryport.entity.Poltergeist;
import com.witcheryport.entity.Spectre;
import com.witcheryport.entity.SummonedUndead;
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
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * Models and renderers of the ghosts, the nightmare, the hellhound and the mandrakes: the legacy boxes with their
 * texture offsets and pivots, and their limb animations.
 */
public final class UndeadMobRenderers {
    public static final ModelLayerLocation SPECTRE = layer("spectre");
    public static final ModelLayerLocation POLTERGEIST = layer("poltergeist");
    public static final ModelLayerLocation NIGHTMARE = layer("nightmare");
    public static final ModelLayerLocation HELLHOUND = layer("hellhound");
    public static final ModelLayerLocation MANDRAKE = layer("mandrake");
    public static final ModelLayerLocation MINDRAKE = layer("mindrake");

    private UndeadMobRenderers() {
    }

    private static ModelLayerLocation layer(String name) {
        return new ModelLayerLocation(Identifier.fromNamespaceAndPath(Witchery.MODID, name), "main");
    }

    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath(Witchery.MODID, "textures/entity/" + name + ".png");
    }

    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(SPECTRE, SpectreModel::createLayer);
        event.registerLayerDefinition(POLTERGEIST, PoltergeistModel::createLayer);
        event.registerLayerDefinition(NIGHTMARE, NightmareModel::createLayer);
        event.registerLayerDefinition(HELLHOUND, HellhoundModel::createLayer);
        event.registerLayerDefinition(MANDRAKE, MandrakeModel::createLayer);
        event.registerLayerDefinition(MINDRAKE, MindrakeModel::createLayer);
    }

    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(WitcheryEntities.SPECTRE.get(), context -> new GhostRenderer<Spectre>(context, "spectre", 0.6F));
        event.registerEntityRenderer(WitcheryEntities.BANSHEE.get(), context -> new GhostRenderer<Banshee>(context, "banshee", 0.7F));
        event.registerEntityRenderer(WitcheryEntities.POLTERGEIST.get(), PoltergeistRenderer::new);
        event.registerEntityRenderer(WitcheryEntities.NIGHTMARE.get(), NightmareRenderer::new);
        event.registerEntityRenderer(WitcheryEntities.HELLHOUND.get(), context -> new SimpleRenderer<Hellhound, HellhoundModel>(context, new HellhoundModel(context.bakeLayer(HELLHOUND)), "hellhound", 0.5F));
        event.registerEntityRenderer(WitcheryEntities.MANDRAKE.get(), context -> new SimpleRenderer<Mandrake, MandrakeModel>(context, new MandrakeModel(context.bakeLayer(MANDRAKE)), "mandrake", 0.4F));
        event.registerEntityRenderer(WitcheryEntities.MINDRAKE.get(), context -> new SimpleRenderer<Mindrake, MindrakeModel>(context, new MindrakeModel(context.bakeLayer(MINDRAKE)), "mindrake", 0.25F));
    }

    /** Render state that carries the swing timer of the poltergeist and the nightmare. */
    public static class TimerState extends LivingEntityRenderState {
        public float attackTimer;
    }

    /** Renderer for models that need nothing but the standard living state. */
    public static class SimpleRenderer<T extends Mob, M extends EntityModel<LivingEntityRenderState>> extends MobRenderer<T, LivingEntityRenderState, M> {
        private final Identifier texture;

        public SimpleRenderer(EntityRendererProvider.Context context, M model, String texture, float shadow) {
            super(context, model, shadow);
            this.texture = UndeadMobRenderers.texture(texture);
        }

        @Override
        public Identifier getTextureLocation(LivingEntityRenderState state) {
            return texture;
        }

        @Override
        public LivingEntityRenderState createRenderState() {
            return new LivingEntityRenderState();
        }
    }

    private static float triangle(float value, float period) {
        return (Math.abs(value % period - period * 0.5F) - period * 0.25F) / (period * 0.25F);
    }

    private static CubeListBuilder cube() {
        return CubeListBuilder.create().mirror();
    }

    // --- spectre and banshee ---

    public static final class GhostState extends LivingEntityRenderState {
        float opacity;
    }

    public static class GhostRenderer<T extends SummonedUndead> extends MobRenderer<T, GhostState, SpectreModel> {
        private final Identifier texture;
        private final float opacity;

        GhostRenderer(EntityRendererProvider.Context context, String texture, float opacity) {
            super(context, new SpectreModel(context.bakeLayer(SPECTRE)), 0);
            this.texture = texture(texture);
            this.opacity = opacity;
        }

        @Override
        public GhostState createRenderState() {
            return new GhostState();
        }

        @Override
        public Identifier getTextureLocation(GhostState state) {
            return texture;
        }

        @Override
        public void extractRenderState(T entity, GhostState state, float partialTicks) {
            super.extractRenderState(entity, state, partialTicks);
            state.opacity = entity instanceof Spectre spectre && spectre.isObscured() ? 0.15F : opacity;
        }

        @Override
        protected int getModelTint(GhostState state) {
            return ARGB.white(state.opacity);
        }
    }

    public static class SpectreModel extends EntityModel<GhostState> {
        private final ModelPart head;

        public SpectreModel(ModelPart root) {
            super(root, RenderTypes::entityTranslucentCullItemTarget);
            head = root.getChild("head");
        }

        static LayerDefinition createLayer() {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            PartDefinition head = root.addOrReplaceChild("head", cube().texOffs(0, 16).addBox(-4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F), PartPose.ZERO);
            head.addOrReplaceChild("mouth", cube().texOffs(56, 0).addBox(0.0F, 0.0F, 0.0F, 4.0F, 5.0F, 0.0F), PartPose.offset(-2.0F, -4.0F, -4.02F));
            root.addOrReplaceChild("body", cube().texOffs(16, 0).addBox(-4.0F, 0.0F, -2.0F, 8.0F, 10.0F, 4.0F), PartPose.ZERO);
            root.addOrReplaceChild("right_arm", cube().texOffs(0, 0).addBox(-3.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F),
                    PartPose.offsetAndRotation(-5.0F, 2.0F, 0.0F, -1.396263F, 0.0F, 0.0F));
            root.addOrReplaceChild("left_arm", cube().texOffs(0, 0).addBox(-1.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F),
                    PartPose.offsetAndRotation(5.0F, 2.0F, 0.0F, -1.396263F, 0.0F, 0.0F));
            root.addOrReplaceChild("robe_upper", cube().texOffs(38, 9).addBox(-4.0F, 0.0F, -2.0F, 8.0F, 6.0F, 5.0F), PartPose.offset(0.0F, 10.0F, 0.0F));
            root.addOrReplaceChild("robe_lower", cube().texOffs(32, 20).addBox(-5.0F, 0.0F, -2.0F, 10.0F, 6.0F, 6.0F), PartPose.offset(0.0F, 16.0F, 0.0F));
            return LayerDefinition.create(mesh, 64, 32);
        }

        @Override
        public void setupAnim(GhostState state) {
            super.setupAnim(state);
            head.yRot = state.yRot * Mth.DEG_TO_RAD;
            head.xRot = state.xRot * Mth.DEG_TO_RAD;
        }
    }

    // --- poltergeist ---

    public static class PoltergeistModel extends EntityModel<TimerState> {
        private final ModelPart head;
        private final ModelPart rightArm;
        private final ModelPart rightArm2;
        private final ModelPart leftArm;
        private final ModelPart leftArm2;
        private final ModelPart rightLeg;
        private final ModelPart leftLeg;

        public PoltergeistModel(ModelPart root) {
            super(root, RenderTypes::entityTranslucentCullItemTarget);
            head = root.getChild("head");
            rightArm = root.getChild("right_arm");
            rightArm2 = root.getChild("right_arm2");
            leftArm = root.getChild("left_arm");
            leftArm2 = root.getChild("left_arm2");
            rightLeg = root.getChild("right_leg");
            leftLeg = root.getChild("left_leg");
        }

        static LayerDefinition createLayer() {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            root.addOrReplaceChild("head", cube().texOffs(0, 0).addBox(-4.0F, -8.0F, -3.0F, 8.0F, 8.0F, 6.0F), PartPose.ZERO);
            root.addOrReplaceChild("body", cube().texOffs(16, 16).addBox(-4.0F, 0.0F, -1.0F, 8.0F, 11.0F, 2.0F), PartPose.ZERO);
            CubeListBuilder arm = cube().texOffs(40, 0).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 18.0F, 2.0F);
            root.addOrReplaceChild("right_arm", arm, PartPose.offset(-5.0F, 2.0F, 0.0F));
            root.addOrReplaceChild("right_arm2", arm, PartPose.offset(-5.0F, 2.0F, 0.0F));
            root.addOrReplaceChild("left_arm", arm, PartPose.offset(5.0F, 2.0F, 0.0F));
            root.addOrReplaceChild("left_arm2", arm, PartPose.offset(5.0F, 2.0F, 0.0F));
            CubeListBuilder leg = cube().texOffs(0, 16).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 13.0F, 2.0F);
            root.addOrReplaceChild("right_leg", leg, PartPose.offset(-2.0F, 11.0F, 0.0F));
            root.addOrReplaceChild("left_leg", leg, PartPose.offset(2.0F, 11.0F, 0.0F));
            return LayerDefinition.create(mesh, 64, 32);
        }

        @Override
        public void setupAnim(TimerState state) {
            super.setupAnim(state);
            head.yRot = state.yRot * Mth.DEG_TO_RAD;
            head.xRot = state.xRot * Mth.DEG_TO_RAD;
            float pos = state.walkAnimationPos;
            float speed = state.walkAnimationSpeed;
            rightArm.xRot = Mth.cos(pos * 0.6662F + Mth.PI) * 2.0F * speed * 0.5F;
            rightArm2.xRot = Mth.cos(pos * 0.6662F + Mth.PI) * 2.0F * speed * 0.25F;
            leftArm.xRot = Mth.cos(pos * 0.6662F) * 2.0F * speed * 0.5F;
            leftArm2.xRot = Mth.cos(pos * 0.6662F) * 2.0F * speed * 0.25F;
            rightLeg.xRot = Mth.cos(pos * 0.6662F) * 1.4F * speed;
            leftLeg.xRot = Mth.cos(pos * 0.6662F + Mth.PI) * 1.4F * speed;
            float sway = Mth.cos(state.ageInTicks * 0.09F) * 0.05F + 0.05F;
            float bob = Mth.sin(state.ageInTicks * 0.067F) * 0.05F;
            rightArm.zRot = sway;
            rightArm2.zRot = -sway;
            leftArm.zRot = -sway;
            leftArm2.zRot = sway;
            rightArm.xRot += bob;
            rightArm2.xRot -= bob;
            leftArm.xRot -= bob;
            leftArm2.xRot += bob;
            if (state.attackTimer > 0.0F) {
                float raise = -1.5F + 0.8F * triangle(state.attackTimer, 15.0F);
                rightArm.xRot = raise;
                leftArm.xRot = raise;
                rightArm2.xRot = raise;
                leftArm2.xRot = raise;
                rightArm.zRot = -(-1.5F + 1.5F * triangle(state.attackTimer, 15.0F));
                leftArm.zRot = -1.5F + 1.5F * triangle(state.attackTimer, 15.0F);
            }
        }
    }

    public static class PoltergeistRenderer extends MobRenderer<Poltergeist, TimerState, PoltergeistModel> {
        public PoltergeistRenderer(EntityRendererProvider.Context context) {
            super(context, new PoltergeistModel(context.bakeLayer(POLTERGEIST)), 0.0F);
        }

        @Override
        public Identifier getTextureLocation(TimerState state) {
            return texture("poltergeist");
        }

        @Override
        public TimerState createRenderState() {
            return new TimerState();
        }

        @Override
        protected int getModelTint(TimerState state) {
            return ARGB.white(0.4F);
        }

        @Override
        public void extractRenderState(Poltergeist entity, TimerState state, float partialTicks) {
            super.extractRenderState(entity, state, partialTicks);
            state.attackTimer = entity.getAttackTimer() > 0 ? entity.getAttackTimer() - partialTicks : 0.0F;
        }
    }

    // --- nightmare ---

    public static final class NightmareState extends TimerState {
        public boolean defended;
    }

    public static class NightmareModel extends EntityModel<NightmareState> {
        private static final String[] LEGS = {"leg1", "leg2", "leg3", "leg4", "leg5", "leg6", "leg7"};
        private final ModelPart head;
        private final ModelPart rightArm;
        private final ModelPart leftArm;
        private final ModelPart[] legs = new ModelPart[LEGS.length];

        public NightmareModel(ModelPart root) {
            super(root, RenderTypes::entityTranslucent);
            head = root.getChild("head");
            rightArm = root.getChild("right_arm");
            leftArm = root.getChild("left_arm");
            for (int i = 0; i < LEGS.length; i++) {
                legs[i] = root.getChild(LEGS[i]);
            }
        }

        static LayerDefinition createLayer() {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            root.addOrReplaceChild("head", cube().texOffs(0, 0).addBox(-4.0F, -8.0F, -3.0F, 8.0F, 8.0F, 6.0F), PartPose.offset(0.0F, -6.0F, 0.0F));
            root.addOrReplaceChild("body", cube().texOffs(16, 16).addBox(-4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F), PartPose.offset(0.0F, -6.0F, 0.0F));
            PartDefinition left = root.addOrReplaceChild("left_arm", cube().texOffs(40, 16).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 16.0F, 2.0F),
                    PartPose.offset(5.0F, -4.0F, 0.0F));
            left.addOrReplaceChild("finger_index", cube().texOffs(4, 53).addBox(-1.0F, 0.0F, -1.0F, 1.0F, 6.0F, 1.0F),
                    PartPose.offsetAndRotation(0.0F, 12.0F, 0.0F, -0.148353F, 0.0F, 0.1134464F));
            left.addOrReplaceChild("finger_little", cube().texOffs(8, 53).addBox(0.0F, 0.0F, -1.0F, 1.0F, 6.0F, 1.0F),
                    PartPose.offsetAndRotation(0.0F, 12.0F, 0.0F, -0.148353F, 0.0F, -0.1134464F));
            left.addOrReplaceChild("finger_thumb", cube().texOffs(0, 53).addBox(-0.5F, 0.0F, 0.0F, 1.0F, 6.0F, 1.0F),
                    PartPose.offsetAndRotation(0.0F, 12.0F, 0.0F, 0.1396263F, 0.0F, 0.0F));
            PartDefinition right = root.addOrReplaceChild("right_arm", cube().texOffs(40, 16).addBox(-1.0F, -2.0F, -1.0F, 2.0F, 16.0F, 2.0F),
                    PartPose.offset(-5.0F, -4.0F, 0.0F));
            right.addOrReplaceChild("finger_index", cube().texOffs(4, 46).addBox(0.0F, 0.0F, -1.0F, 1.0F, 6.0F, 1.0F),
                    PartPose.offsetAndRotation(0.0F, 12.0F, 0.0F, -0.148353F, 0.0F, -0.1134464F));
            right.addOrReplaceChild("finger_little", cube().texOffs(0, 46).addBox(-1.0F, 0.0F, -1.0F, 1.0F, 6.0F, 1.0F),
                    PartPose.offsetAndRotation(0.0F, 12.0F, 0.0F, -0.148353F, 0.0F, 0.1134464F));
            right.addOrReplaceChild("finger_thumb", cube().texOffs(8, 46).addBox(-0.5F, 0.0F, 0.0F, 1.0F, 6.0F, 1.0F),
                    PartPose.offsetAndRotation(0.0F, 12.0F, 0.0F, 0.1396263F, 0.0F, 0.0F));
            // tentacle legs: texture offset, length, pivot
            float[][] legs = {
                    {0, 16, 3, -3, -1}, {0, 16, 14, 2, 0}, {12, 16, 11, 0, -1}, {8, 16, 14, -2, -1}, {4, 16, 12, -3, 0}, {8, 16, 17, 1, -1}, {12, 16, 16, -1, 0}};
            for (int i = 0; i < legs.length; i++) {
                float[] leg = legs[i];
                root.addOrReplaceChild(LEGS[i], cube().texOffs((int) leg[0], (int) leg[1]).addBox(0.0F, 0.0F, 0.0F, 1.0F, leg[2], 1.0F),
                        PartPose.offset(leg[3], 6.0F, leg[4]));
            }
            return LayerDefinition.create(mesh, 64, 64);
        }

        @Override
        public void setupAnim(NightmareState state) {
            super.setupAnim(state);
            head.yRot = state.yRot * Mth.DEG_TO_RAD;
            head.xRot = state.xRot * Mth.DEG_TO_RAD;
            float speed = 0.05F;
            for (ModelPart leg : legs) {
                leg.xRot = -1.8F + Mth.sin(state.ageInTicks * speed) * 4.5F * Mth.DEG_TO_RAD;
                leg.yRot = -1.7F;
                leg.zRot = 1.839205F + Mth.cos(state.ageInTicks * speed) * 2.5F * Mth.DEG_TO_RAD;
            }
            if (state.attackTimer > 0.0F) {
                float t = triangle(state.attackTimer, 15.0F);
                rightArm.xRot = -1.5F + 0.8F * t;
                leftArm.xRot = -1.5F + 0.8F * t;
                rightArm.zRot = -(-1.5F + 1.5F * t);
                leftArm.zRot = -1.5F + 1.5F * t;
            } else {
                rightArm.xRot = -0.1F;
                leftArm.xRot = -0.1F;
                rightArm.zRot = 0.0F;
                leftArm.zRot = 0.0F;
            }
        }
    }

    public static class NightmareRenderer extends MobRenderer<Nightmare, NightmareState, NightmareModel> {
        public NightmareRenderer(EntityRendererProvider.Context context) {
            super(context, new NightmareModel(context.bakeLayer(NIGHTMARE)), 0.4F);
        }

        @Override
        public Identifier getTextureLocation(NightmareState state) {
            return texture("nightmare");
        }

        @Override
        public NightmareState createRenderState() {
            return new NightmareState();
        }

        @Override
        protected int getModelTint(NightmareState state) {
            return ARGB.colorFromFloat(state.defended ? 0.6F : 0.9F, 1.0F, 1.0F, 1.0F);
        }

        @Override
        public void extractRenderState(Nightmare entity, NightmareState state, float partialTicks) {
            super.extractRenderState(entity, state, partialTicks);
            state.attackTimer = entity.getAttackTimer() > 0 ? entity.getAttackTimer() - partialTicks : 0.0F;
            state.defended = entity.isDefended();
        }
    }

    // --- hellhound ---

    public static class HellhoundModel extends EntityModel<LivingEntityRenderState> {
        private final ModelPart head;
        private final ModelPart leg1;
        private final ModelPart leg2;
        private final ModelPart leg3;
        private final ModelPart leg4;
        private final ModelPart tail;

        public HellhoundModel(ModelPart root) {
            super(root);
            head = root.getChild("head");
            leg1 = root.getChild("leg1");
            leg2 = root.getChild("leg2");
            leg3 = root.getChild("leg3");
            leg4 = root.getChild("leg4");
            tail = root.getChild("tail");
        }

        static LayerDefinition createLayer() {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            root.addOrReplaceChild("head", cube().texOffs(0, 0).addBox(-3.0F, -3.0F, -2.0F, 6.0F, 6.0F, 4.0F)
                    .texOffs(16, 14).addBox(-3.0F, -5.0F, 1.0F, 2.0F, 2.0F, 1.0F)
                    .texOffs(16, 14).addBox(1.0F, -5.0F, 1.0F, 2.0F, 2.0F, 1.0F)
                    .texOffs(0, 10).addBox(-1.5F, 0.0F, -5.0F, 3.0F, 3.0F, 4.0F), PartPose.offset(-1.0F, 10.6F, -7.5F));
            root.addOrReplaceChild("body", cube().texOffs(18, 17).addBox(-4.0F, -2.0F, -3.0F, 6.0F, 9.0F, 6.0F),
                    PartPose.offsetAndRotation(0.0F, 12.5F, 2.0F, Mth.HALF_PI, 0.0F, 0.0F));
            root.addOrReplaceChild("mane", cube().texOffs(22, 0).addBox(-4.0F, -3.0F, -3.0F, 8.0F, 8.0F, 9.0F),
                    PartPose.offsetAndRotation(-1.0F, 14.0F, -3.0F, Mth.HALF_PI, 0.0F, 0.0F));
            CubeListBuilder leg = cube().texOffs(0, 19).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 8.0F, 2.0F);
            root.addOrReplaceChild("leg1", leg, PartPose.offset(-2.5F, 16.0F, 7.0F));
            root.addOrReplaceChild("leg2", leg, PartPose.offset(0.5F, 16.0F, 7.0F));
            root.addOrReplaceChild("leg3", leg, PartPose.offset(-2.5F, 16.0F, -4.0F));
            root.addOrReplaceChild("leg4", leg, PartPose.offset(0.5F, 16.0F, -4.0F));
            root.addOrReplaceChild("tail", cube().texOffs(9, 19).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 6.0F, 2.0F), PartPose.offset(-1.0F, 12.0F, 8.0F));
            return LayerDefinition.create(mesh, 64, 32);
        }

        @Override
        public void setupAnim(LivingEntityRenderState state) {
            super.setupAnim(state);
            head.yRot = state.yRot * Mth.DEG_TO_RAD;
            head.xRot = state.xRot * Mth.DEG_TO_RAD;
            float pos = state.walkAnimationPos;
            float speed = state.walkAnimationSpeed;
            leg1.xRot = Mth.cos(pos * 0.6662F) * 1.4F * speed;
            leg2.xRot = Mth.cos(pos * 0.6662F + Mth.PI) * 1.4F * speed;
            leg3.xRot = Mth.cos(pos * 0.6662F + Mth.PI) * 1.4F * speed;
            leg4.xRot = Mth.cos(pos * 0.6662F) * 1.4F * speed;
            tail.xRot = 0.9F;
        }
    }

    // --- mandrake ---

    public static class MandrakeModel extends EntityModel<LivingEntityRenderState> {
        private final ModelPart head;
        private final ModelPart rightLeg;
        private final ModelPart leftLeg;

        public MandrakeModel(ModelPart root) {
            super(root);
            head = root.getChild("head");
            rightLeg = root.getChild("right_leg");
            leftLeg = root.getChild("left_leg");
        }

        static LayerDefinition createLayer() {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            root.addOrReplaceChild("head", cube().texOffs(0, 8).addBox(-2.0F, -4.0F, -2.0F, 4.0F, 4.0F, 4.0F)
                    .texOffs(0, 0).addBox(-4.0F, -12.0F, 0.0F, 8.0F, 8.0F, 0.0F), PartPose.offset(0.0F, 16.0F, 0.0F));
            root.addOrReplaceChild("body", cube().texOffs(21, 0).addBox(-2.5F, 0.0F, -2.5F, 5.0F, 2.0F, 5.0F)
                    .texOffs(17, 7).addBox(-3.5F, 2.0F, -3.5F, 7.0F, 3.0F, 7.0F), PartPose.offset(0.0F, 16.0F, 0.0F));
            root.addOrReplaceChild("right_arm", cube().texOffs(37, 0).addBox(-1.0F, 0.0F, -0.5F, 1.0F, 3.0F, 1.0F),
                    PartPose.offsetAndRotation(-2.0F, 17.0F, 0.0F, 0.0F, 0.0F, 1.047198F));
            root.addOrReplaceChild("left_arm", cube().texOffs(37, 0).addBox(0.0F, 0.0F, -0.5F, 1.0F, 3.0F, 1.0F),
                    PartPose.offsetAndRotation(2.0F, 17.0F, 0.0F, 0.0F, 0.0F, -1.047198F));
            CubeListBuilder leg = cube().texOffs(27, 18).addBox(-1.0F, 0.0F, -1.0F, 2.0F, 3.0F, 2.0F);
            root.addOrReplaceChild("right_leg", leg, PartPose.offset(-1.0F, 21.0F, 0.0F));
            root.addOrReplaceChild("left_leg", leg, PartPose.offset(1.0F, 21.0F, 0.0F));
            return LayerDefinition.create(mesh, 64, 32);
        }

        @Override
        public void setupAnim(LivingEntityRenderState state) {
            super.setupAnim(state);
            head.yRot = state.yRot * Mth.DEG_TO_RAD;
            head.xRot = state.xRot * Mth.DEG_TO_RAD;
            rightLeg.xRot = Mth.cos(state.walkAnimationPos * 0.6662F) * 1.4F * state.walkAnimationSpeed;
            leftLeg.xRot = Mth.cos(state.walkAnimationPos * 0.6662F + Mth.PI) * 1.4F * state.walkAnimationSpeed;
        }
    }

    // --- mindrake ---

    public static class MindrakeModel extends EntityModel<LivingEntityRenderState> {
        private final ModelPart legLeft;
        private final ModelPart legRight;

        public MindrakeModel(ModelPart root) {
            super(root);
            legLeft = root.getChild("leg_left");
            legRight = root.getChild("leg_right");
        }

        static LayerDefinition createLayer() {
            MeshDefinition mesh = new MeshDefinition();
            PartDefinition root = mesh.getRoot();
            root.addOrReplaceChild("leaves", cube().texOffs(0, 0).addBox(-3.0F, 0.0F, 0.0F, 6.0F, 6.0F, 0.0F), PartPose.offset(0.0F, 13.0F, 0.0F));
            root.addOrReplaceChild("body_top", cube().texOffs(0, 7).addBox(-1.5F, 0.0F, -1.5F, 3.0F, 1.0F, 3.0F), PartPose.offset(0.0F, 19.0F, 0.0F));
            root.addOrReplaceChild("body_bottom", cube().texOffs(0, 12).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 3.0F, 4.0F), PartPose.offset(0.0F, 20.0F, 0.0F));
            root.addOrReplaceChild("leg_left", cube().texOffs(0, 20).addBox(-0.5F, 0.0F, -0.5F, 1.0F, 1.0F, 1.0F), PartPose.offset(1.0F, 23.0F, 0.0F));
            root.addOrReplaceChild("leg_right", cube().texOffs(0, 20).addBox(-0.5F, 0.0F, -0.5F, 1.0F, 1.0F, 1.0F), PartPose.offset(-1.0F, 23.0F, 0.0F));
            return LayerDefinition.create(mesh, 64, 32);
        }

        @Override
        public void setupAnim(LivingEntityRenderState state) {
            super.setupAnim(state);
            legLeft.xRot = Mth.cos(state.walkAnimationPos * 0.6662F) * 1.4F * state.walkAnimationSpeed;
            legRight.xRot = Mth.cos(state.walkAnimationPos * 0.6662F + Mth.PI) * 1.4F * state.walkAnimationSpeed;
        }
    }
}
