package com.witcheryport.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.witcheryport.Witchery;
import com.witcheryport.client.render.GoblinRenderers.BipedModel;
import com.witcheryport.client.render.GoblinRenderers.BipedState;
import com.witcheryport.entity.BabaYaga;
import com.witcheryport.entity.Follower;
import com.witcheryport.entity.HellBoss;
import com.witcheryport.entity.Leonard;
import com.witcheryport.entity.Lilith;
import com.witcheryport.entity.VillageGuard;
import com.witcheryport.entity.WitchHunter;
import com.witcheryport.registry.WitcheryEntities;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.PlayerSkinRenderCache;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.PlayerModelType;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * The witch hunter (long coat, wide hat, three outfits), the village guard (robe, big head and nose), the follower (plain
 * biped in one of five skins), Leonard (goat-headed devil), Lilith (winged demoness) and Baba Yaga (a witch-hatted villager
 * with a mortar). Legacy boxes, pivots and animations. TODO: held items, Baba Yaga's cloak, the worn armour of the guard.
 */
public final class WitchRenderers {
    public static final ModelLayerLocation HUNTER = layer("witchhunter");
    public static final ModelLayerLocation GUARD = layer("villageguard");
    public static final ModelLayerLocation FOLLOWER = layer("follower");
    public static final ModelLayerLocation LEONARD = layer("leonard");
    public static final ModelLayerLocation LILITH = layer("lilith");
    public static final ModelLayerLocation BABA = layer("babayaga");

    private WitchRenderers() {
    }

    private static ModelLayerLocation layer(String name) {
        return new ModelLayerLocation(Identifier.fromNamespaceAndPath(Witchery.MODID, name), "main");
    }

    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath(Witchery.MODID, "textures/entity/" + name + ".png");
    }

    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(HUNTER, WitchRenderers::hunterLayer);
        event.registerLayerDefinition(GUARD, WitchRenderers::guardLayer);
        event.registerLayerDefinition(FOLLOWER, () -> LayerDefinition.create(HumanoidModel.createMesh(CubeDeformation.NONE, 0), 64, 32));
        event.registerLayerDefinition(LEONARD, WitchRenderers::leonardLayer);
        event.registerLayerDefinition(LILITH, WitchRenderers::lilithLayer);
        event.registerLayerDefinition(BABA, WitchRenderers::babaLayer);
    }

    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(WitcheryEntities.WITCHHUNTER.get(), HunterRenderer::new);
        event.registerEntityRenderer(WitcheryEntities.VILLAGEGUARD.get(), context -> new SimpleRenderer<VillageGuard>(context, new BipedModel(context.bakeLayer(GUARD)), "villageguard", 0.5F));
        event.registerEntityRenderer(WitcheryEntities.FOLLOWER.get(), FollowerRenderer::new);
        event.registerEntityRenderer(WitcheryEntities.LEONARD.get(), context -> new SimpleRenderer<Leonard>(context, new BossModel(context.bakeLayer(LEONARD), "neck"), "leonard", 0.5F));
        event.registerEntityRenderer(WitcheryEntities.LILITH.get(), context -> new SimpleRenderer<Lilith>(context, new BossModel(context.bakeLayer(LILITH), "head"), "lilith", 0.7F));
        event.registerEntityRenderer(WitcheryEntities.BABAYAGA.get(), BabaRenderer::new);
    }

    // --- layers ---

    private static PartDefinition limb(PartDefinition root, String name, int u, int v, float x, float y, float z, float w, float h, float d, float px, float py, boolean mirror) {
        CubeListBuilder cubes = CubeListBuilder.create();
        if (mirror) {
            cubes.mirror();
        }
        return root.addOrReplaceChild(name, cubes.texOffs(u, v).addBox(x, y, z, w, h, d), PartPose.offset(px, py, 0.0F));
    }

    /** A plain biped: head, body, two arms, two legs (legacy 64x32 or 64x64 layout). */
    static LayerDefinition biped(int width, int height, boolean coat, boolean hat) {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition head = limb(root, "head", 0, 0, -4.0F, -8.0F, -4.0F, 8.0F, 8.0F, 8.0F, 0.0F, 0.0F, false);
        PartDefinition body = limb(root, "body", 16, 16, -4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F, 0.0F, 0.0F, false);
        limb(root, "right_arm", 40, 16, -3.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F, -5.0F, 2.0F, false);
        limb(root, "left_arm", 40, 16, -1.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F, 5.0F, 2.0F, true);
        limb(root, "right_leg", 0, 16, -2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, -2.0F, 12.0F, false);
        limb(root, "left_leg", 0, 16, -2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, 2.0F, 12.0F, true);
        if (coat) {
            body.addOrReplaceChild("coat", CubeListBuilder.create().mirror().texOffs(1, 47).addBox(-5.0F, 0.0F, -2.5F, 10.0F, 11.0F, 5.0F), PartPose.offset(0.0F, 11.0F, 0.0F));
        }
        if (hat) {
            head.addOrReplaceChild("hat_brim", CubeListBuilder.create().mirror().texOffs(0, 32).addBox(-7.0F, 0.0F, -7.0F, 14.0F, 1.0F, 14.0F), PartPose.offset(0.0F, -6.0F, 0.0F));
            head.addOrReplaceChild("hat_top", CubeListBuilder.create().mirror().texOffs(33, 48).addBox(-3.0F, 0.0F, -3.0F, 6.0F, 2.0F, 6.0F), PartPose.offset(0.0F, -10.0F, 0.0F));
        }
        return LayerDefinition.create(mesh, width, height);
    }

    private static LayerDefinition hunterLayer() {
        return biped(64, 64, true, true);
    }

    private static LayerDefinition guardLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition head = limb(root, "head", 28, 46, -4.0F, -10.0F, -4.0F, 8.0F, 10.0F, 8.0F, 0.0F, 0.0F, false);
        head.addOrReplaceChild("nose", CubeListBuilder.create().texOffs(52, 46).addBox(-1.0F, -1.0F, -6.0F, 2.0F, 4.0F, 2.0F), PartPose.offset(0.0F, -2.0F, 0.0F));
        PartDefinition body = limb(root, "body", 16, 16, -4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F, 0.0F, 0.0F, false);
        body.addOrReplaceChild("robe", CubeListBuilder.create().mirror().texOffs(0, 38).addBox(-4.0F, 0.0F, -3.0F, 8.0F, 18.0F, 6.0F, new CubeDeformation(0.5F)), PartPose.ZERO);
        limb(root, "right_arm", 40, 16, -3.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F, -5.0F, 2.0F, false);
        limb(root, "left_arm", 40, 16, -1.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F, 5.0F, 2.0F, true);
        limb(root, "right_leg", 0, 16, -2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, -2.0F, 12.0F, false);
        limb(root, "left_leg", 0, 16, -2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, 2.0F, 12.0F, true);
        return LayerDefinition.create(mesh, 64, 64);
    }

    private static LayerDefinition leonardLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition neck = root.addOrReplaceChild("neck", CubeListBuilder.create().mirror().texOffs(48, 0).addBox(-2.0F, -1.0F, -2.0F, 4.0F, 2.0F, 4.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.1745329F, 0.0F, 0.0F));
        PartDefinition head = neck.addOrReplaceChild("head", CubeListBuilder.create().mirror().texOffs(0, 0).addBox(-3.0F, -5.0F, -1.0F, 6.0F, 4.0F, 4.0F),
                PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.1745329F, 0.0F, 0.0F));
        head.addOrReplaceChild("snout", CubeListBuilder.create().mirror().texOffs(16, 2).addBox(-2.0F, -5.0F, -7.0F, 4.0F, 4.0F, 7.0F), PartPose.offsetAndRotation(0.0F, 0.0F, 0.0F, 0.1745329F, 0.0F, 0.0F));
        head.addOrReplaceChild("beard", CubeListBuilder.create().mirror().texOffs(0, 10).addBox(-2.0F, -0.2F, -7.0F, 4.0F, 2.0F, 2.0F), PartPose.rotation(-0.0113601F, 0.0F, 0.0F));
        head.addOrReplaceChild("ear_left", CubeListBuilder.create().mirror().texOffs(38, 0).addBox(3.5F, 1.0F, -0.5F, 1.0F, 3.0F, 1.0F), PartPose.rotation(-0.5129616F, -0.2617994F, -1.180008F));
        head.addOrReplaceChild("ear_right", CubeListBuilder.create().mirror().texOffs(38, 0).addBox(-4.5F, 1.0F, 0.5F, 1.0F, 3.0F, 1.0F), PartPose.rotation(-0.3346075F, 0.0371786F, 1.226894F));
        head.addOrReplaceChild("horn_left", CubeListBuilder.create().mirror().texOffs(43, 0).addBox(-0.5F, -12.0F, -0.5F, 1.0F, 8.0F, 1.0F), PartPose.rotation(-0.2268928F, 0.0F, 0.3665191F));
        head.addOrReplaceChild("horn_middle", CubeListBuilder.create().mirror().texOffs(43, 0).addBox(-0.5F, -10.0F, -0.5F, 1.0F, 6.0F, 1.0F), PartPose.rotation(-0.2974289F, 0.0F, 0.0F));
        head.addOrReplaceChild("horn_right", CubeListBuilder.create().mirror().texOffs(43, 0).addBox(-0.5F, -12.0F, -0.5F, 1.0F, 8.0F, 1.0F), PartPose.rotation(-0.2268928F, 0.0F, -0.3665191F));
        limb(root, "body", 16, 16, -4.0F, 0.0F, -2.0F, 8.0F, 12.0F, 4.0F, 0.0F, 0.0F, true);
        limb(root, "right_arm", 40, 16, -3.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F, -5.0F, 2.0F, true);
        limb(root, "left_arm", 40, 16, -1.0F, -2.0F, -2.0F, 4.0F, 12.0F, 4.0F, 5.0F, 2.0F, true);
        PartDefinition rightLeg = limb(root, "right_leg", 0, 16, -2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, -2.0F, 12.0F, true);
        PartDefinition leftLeg = limb(root, "left_leg", 0, 16, -2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F, 2.0F, 12.0F, true);
        rightLeg.addOrReplaceChild("gown", CubeListBuilder.create().mirror().texOffs(0, 33).addBox(-5.0F, 12.0F, -2.5F, 5.0F, 11.0F, 5.0F), PartPose.offset(2.0F, -12.0F, 0.0F));
        leftLeg.addOrReplaceChild("gown", CubeListBuilder.create().mirror().texOffs(21, 33).addBox(0.0F, 12.0F, -2.5F, 5.0F, 11.0F, 5.0F), PartPose.offset(-2.0F, -12.0F, 0.0F));
        return LayerDefinition.create(mesh, 64, 64);
    }

    private static LayerDefinition lilithLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        root.addOrReplaceChild("neck", CubeListBuilder.create().mirror().texOffs(24, 0).addBox(-1.5F, -1.5F, -1.5F, 3.0F, 2.0F, 3.0F), PartPose.offset(0.0F, -13.0F, 0.0F));
        PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create().mirror().texOffs(40, 0).addBox(-3.0F, -6.0F, -3.0F, 6.0F, 6.0F, 6.0F), PartPose.offset(0.0F, -13.5F, 0.0F));
        head.addOrReplaceChild("horn_left", CubeListBuilder.create().mirror().texOffs(52, 30).addBox(1.0F, -12.3F, 0.0F, 6.0F, 10.0F, 0.0F), PartPose.ZERO);
        head.addOrReplaceChild("horn_right", CubeListBuilder.create().mirror().texOffs(52, 30).addBox(-7.0F, -12.3F, 0.0F, 6.0F, 10.0F, 0.0F), PartPose.ZERO);
        head.addOrReplaceChild("nose", CubeListBuilder.create().mirror().texOffs(41, 0).addBox(-0.5F, -3.6F, -4.0F, 1.0F, 2.0F, 1.0F), PartPose.ZERO);
        head.addOrReplaceChild("tooth_left", CubeListBuilder.create().mirror().texOffs(20, 0).addBox(0.5F, -1.6F, -3.6F, 1.0F, 3.0F, 1.0F, new CubeDeformation(-0.35F)), PartPose.ZERO);
        head.addOrReplaceChild("tooth_right", CubeListBuilder.create().mirror().texOffs(20, 0).addBox(-1.5F, -1.6F, -3.6F, 1.0F, 3.0F, 1.0F, new CubeDeformation(-0.35F)), PartPose.ZERO);
        PartDefinition head2 = head.addOrReplaceChild("head2", CubeListBuilder.create().mirror().texOffs(42, 12).addBox(-2.5F, -5.5F, 1.0F, 5.0F, 5.0F, 5.0F), PartPose.ZERO);
        head2.addOrReplaceChild("head3", CubeListBuilder.create().mirror().texOffs(44, 22).addBox(-2.0F, -4.7F, 5.6F, 4.0F, 4.0F, 4.0F), PartPose.ZERO);
        limb(root, "shoulders", 15, 6, -4.0F, 0.0F, -2.0F, 8.0F, 6.0F, 4.0F, 0.0F, -12.7F, true);
        limb(root, "chest", 17, 17, -4.0F, -1.5F, -1.5F, 8.0F, 3.0F, 3.0F, 0.0F, -9.8F, true);
        limb(root, "waist", 20, 24, -3.0F, 0.0F, -1.0F, 6.0F, 10.0F, 2.0F, 0.0F, -7.5F, true);
        limb(root, "skirt1", 0, 49, -4.5F, 0.0F, -2.5F, 9.0F, 10.0F, 5.0F, 0.0F, -0.9F, true);
        PartDefinition leftArm = limb(root, "left_arm", 0, 0, -0.5F, -1.5F, -1.5F, 3.0F, 13.0F, 3.0F, 4.4F, -11.5F, true);
        PartDefinition rightArm = limb(root, "right_arm", 0, 0, -2.5F, -1.5F, -1.5F, 3.0F, 13.0F, 3.0F, -4.5F, -11.5F, true);
        leftArm.addOrReplaceChild("lower", CubeListBuilder.create().mirror().texOffs(8, 25).addBox(-0.5F, 9.8F, 0.8F, 3.0F, 13.0F, 3.0F), PartPose.ZERO);
        rightArm.addOrReplaceChild("lower", CubeListBuilder.create().mirror().texOffs(8, 25).addBox(-2.5F, 9.8F, 0.8F, 3.0F, 13.0F, 3.0F), PartPose.ZERO);
        leftArm.addOrReplaceChild("wing", CubeListBuilder.create().mirror().texOffs(0, 13).addBox(1.0F, -19.6F, -12.7F, 0.0F, 30.0F, 4.0F), PartPose.ZERO);
        rightArm.addOrReplaceChild("wing", CubeListBuilder.create().mirror().texOffs(0, 13).addBox(-1.0F, -19.6F, -12.7F, 0.0F, 30.0F, 4.0F), PartPose.ZERO);
        PartDefinition leftLeg = limb(root, "left_leg", 36, 30, -2.0F, 0.0F, -2.0F, 4.0F, 13.0F, 4.0F, 2.1F, 2.5F, true);
        PartDefinition rightLeg = limb(root, "right_leg", 36, 30, -2.0F, 0.0F, -2.0F, 4.0F, 13.0F, 4.0F, -2.1F, 2.5F, true);
        leftLeg.addOrReplaceChild("lower", CubeListBuilder.create().mirror().texOffs(48, 47).addBox(-2.0F, 8.0F, 2.0F, 4.0F, 13.0F, 4.0F), PartPose.ZERO);
        rightLeg.addOrReplaceChild("lower", CubeListBuilder.create().mirror().texOffs(48, 47).addBox(-2.0F, 8.0F, 2.0F, 4.0F, 13.0F, 4.0F), PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 64);
    }

    private static LayerDefinition babaLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition head = root.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0).addBox(-4.0F, -10.0F, -4.0F, 8.0F, 10.0F, 8.0F), PartPose.ZERO);
        head.addOrReplaceChild("nose", CubeListBuilder.create().texOffs(24, 0).addBox(-1.0F, -1.0F, -6.0F, 2.0F, 4.0F, 2.0F), PartPose.offset(0.0F, -2.0F, 0.0F));
        PartDefinition hat = head.addOrReplaceChild("hat", CubeListBuilder.create().texOffs(0, 98).addBox(0.0F, 0.0F, 0.0F, 14.0F, 2.0F, 14.0F), PartPose.offset(-7.0F, -10.03125F, -7.0F));
        PartDefinition hat2 = hat.addOrReplaceChild("hat2", CubeListBuilder.create().texOffs(0, 76).addBox(0.0F, 0.0F, 0.0F, 7.0F, 4.0F, 7.0F),
                PartPose.offsetAndRotation(3.75F, -4.0F, 4.0F, -0.05235988F, 0.0F, 0.02617994F));
        PartDefinition hat3 = hat2.addOrReplaceChild("hat3", CubeListBuilder.create().texOffs(0, 87).addBox(0.0F, 0.0F, 0.0F, 4.0F, 4.0F, 4.0F),
                PartPose.offsetAndRotation(1.75F, -4.0F, 2.0F, -0.10471976F, 0.0F, 0.05235988F));
        hat3.addOrReplaceChild("hat4", CubeListBuilder.create().texOffs(0, 95).addBox(0.0F, 0.0F, 0.0F, 1.0F, 2.0F, 1.0F, new CubeDeformation(0.25F)),
                PartPose.offsetAndRotation(1.75F, -2.0F, 2.0F, -0.20943952F, 0.0F, 0.10471976F));
        PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(16, 20).addBox(-4.0F, 0.0F, -3.0F, 8.0F, 12.0F, 6.0F), PartPose.ZERO);
        body.addOrReplaceChild("robe", CubeListBuilder.create().texOffs(0, 38).addBox(-4.0F, 0.0F, -3.0F, 8.0F, 18.0F, 6.0F, new CubeDeformation(0.5F)), PartPose.ZERO);
        PartDefinition arms = root.addOrReplaceChild("arms", CubeListBuilder.create().texOffs(44, 22).addBox(-8.0F, -2.0F, -2.0F, 4.0F, 8.0F, 4.0F)
                .texOffs(44, 22).mirror().addBox(4.0F, -2.0F, -2.0F, 4.0F, 8.0F, 4.0F).mirror(false)
                .texOffs(40, 38).addBox(-4.0F, 2.0F, -2.0F, 8.0F, 4.0F, 4.0F), PartPose.offsetAndRotation(0.0F, 3.0F, -1.0F, -0.75F, 0.0F, 0.0F));
        root.addOrReplaceChild("right_leg", CubeListBuilder.create().texOffs(0, 22).addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F), PartPose.offset(-2.0F, 12.0F, 0.0F));
        root.addOrReplaceChild("left_leg", CubeListBuilder.create().texOffs(0, 22).mirror().addBox(-2.0F, 0.0F, -2.0F, 4.0F, 12.0F, 4.0F), PartPose.offset(2.0F, 12.0F, 0.0F));
        root.addOrReplaceChild("mortar", CubeListBuilder.create().mirror().texOffs(80, 88).addBox(1.0F, 7.0F, 2.0F, 12.0F, 7.0F, 12.0F)
                .texOffs(72, 107).addBox(0.0F, 0.0F, 1.0F, 14.0F, 7.0F, 14.0F), PartPose.offset(-7.0F, 10.0F, -8.0F));
        root.addOrReplaceChild("pestle", CubeListBuilder.create().mirror().texOffs(124, 0).addBox(-1.0F, -7.0F, 0.0F, 1.0F, 12.0F, 1.0F)
                .texOffs(116, 13).addBox(-2.0F, 5.0F, -1.0F, 3.0F, 12.0F, 3.0F), PartPose.offsetAndRotation(-3.0F, 6.0F, -4.0F, -1.152537F, -2.305074F, 1.839205F));
        return LayerDefinition.create(mesh, 128, 128);
    }

    // --- models ---

    /** Leonard and Lilith: the head part turns with the look, arms and legs swing, a hit swings the arms. */
    public static class BossModel extends EntityModel<BipedState> {
        private final ModelPart head;
        private final ModelPart rightArm;
        private final ModelPart leftArm;
        private final ModelPart rightLeg;
        private final ModelPart leftLeg;

        public BossModel(ModelPart root, String headName) {
            super(root);
            head = root.getChild(headName);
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
            rightArm.zRot = 0.0F;
            leftArm.zRot = 0.0F;
            rightLeg.xRot = Mth.cos(pos * 0.6662F) * 1.4F * speed;
            leftLeg.xRot = Mth.cos(pos * 0.6662F + Mth.PI) * 1.4F * speed;
            float swing = state.attackTime;
            if (swing > 0.0F) {
                float lift = Mth.sin(swing * Mth.PI);
                rightArm.xRot = -1.5F + 0.8F * lift;
                leftArm.xRot = -1.5F + 0.8F * lift;
                rightArm.zRot = 0.3F * lift;
                leftArm.zRot = -0.3F * lift;
            }
            float age = state.ageInTicks;
            rightArm.zRot += Mth.cos(age * 0.09F) * 0.05F + 0.05F;
            leftArm.zRot -= Mth.cos(age * 0.09F) * 0.05F + 0.05F;
            rightArm.xRot += Mth.sin(age * 0.067F) * 0.05F;
            leftArm.xRot -= Mth.sin(age * 0.067F) * 0.05F;
        }
    }

    public static class BabaModel extends EntityModel<BipedState> {
        private final ModelPart head;
        private final ModelPart rightLeg;
        private final ModelPart leftLeg;

        public BabaModel(ModelPart root) {
            super(root);
            head = root.getChild("head");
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
            rightLeg.xRot = Mth.cos(pos * 0.6662F) * 1.4F * speed * 0.5F;
            leftLeg.xRot = Mth.cos(pos * 0.6662F + Mth.PI) * 1.4F * speed * 0.5F;
        }
    }

    // --- renderers ---

    public static class SimpleRenderer<T extends net.minecraft.world.entity.Mob> extends MobRenderer<T, BipedState, EntityModel<BipedState>> {
        private final Identifier texture;

        public SimpleRenderer(EntityRendererProvider.Context context, EntityModel<BipedState> model, String texture, float shadow) {
            super(context, model, shadow);
            this.texture = texture(texture);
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
        }
    }

    public static class HunterState extends BipedState {
        public int type;
    }

    public static class HunterRenderer extends MobRenderer<WitchHunter, HunterState, BipedModel> {
        public HunterRenderer(EntityRendererProvider.Context context) {
            super(context, new BipedModel(context.bakeLayer(HUNTER)), 0.5F);
        }

        @Override
        public Identifier getTextureLocation(HunterState state) {
            return texture("witchhunter" + (state.type % 3 + 1));
        }

        @Override
        public HunterState createRenderState() {
            return new HunterState();
        }

        @Override
        public void extractRenderState(WitchHunter entity, HunterState state, float partialTicks) {
            super.extractRenderState(entity, state, partialTicks);
            state.attackTime = entity.getAttackAnim(partialTicks);
            state.type = entity.getHunterType();
        }
    }

    public static class FollowerState extends AvatarRenderState {
        public int type;
    }

    public static class FollowerRenderer extends MobRenderer<Follower, AvatarRenderState, HumanoidModel<AvatarRenderState>> {
        private final HumanoidModel<AvatarRenderState> legacy;
        private final PlayerModel wide;
        private final PlayerModel slim;
        private final PlayerSkinRenderCache skins;

        public FollowerRenderer(EntityRendererProvider.Context context) {
            super(context, new HumanoidModel<>(context.bakeLayer(FOLLOWER)), 0.5F);
            legacy = model;
            wide = new PlayerModel(context.bakeLayer(ModelLayers.PLAYER), false);
            slim = new PlayerModel(context.bakeLayer(ModelLayers.PLAYER_SLIM), true);
            skins = context.getPlayerSkinRenderCache();
            addLayer(new ItemInHandLayer<>(this));
            addLayer(new HumanoidArmorLayer<>(this,
                    ArmorModelSet.bake(ModelLayers.PLAYER_ARMOR, context.getModelSet(), part -> new PlayerModel(part, false)),
                    context.getEquipmentRenderer()));
        }

        @Override
        public Identifier getTextureLocation(AvatarRenderState state) {
            return switch (((FollowerState) state).type) {
                case 0 -> texture("lilithfol1");
                case 2 -> texture("fairest2");
                case 3 -> texture("fairest3");
                case 4 -> texture("fairest4");
                case 5 -> state.skin.body().texturePath();
                default -> texture("fairest1");
            };
        }

        @Override
        public FollowerState createRenderState() {
            return new FollowerState();
        }

        @Override
        public void extractRenderState(Follower entity, AvatarRenderState state, float partialTicks) {
            super.extractRenderState(entity, state, partialTicks);
            HumanoidMobRenderer.extractHumanoidRenderState(entity, state, partialTicks, itemModelResolver);
            ((FollowerState) state).type = entity.getFollowerType();
            if (entity.isDecoy()) state.skin = skins.getOrDefault(entity.decoyProfile()).playerSkin();
        }

        @Override
        public void submit(AvatarRenderState state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
            model = ((FollowerState) state).type == 5 ? (state.skin.model() == PlayerModelType.SLIM ? slim : wide) : legacy;
            super.submit(state, poseStack, collector, camera);
        }
    }

    public static class BabaRenderer extends MobRenderer<BabaYaga, BipedState, BabaModel> {
        public BabaRenderer(EntityRendererProvider.Context context) {
            super(context, new BabaModel(context.bakeLayer(BABA)), 0.5F);
        }

        @Override
        public Identifier getTextureLocation(BipedState state) {
            return texture("babayaga");
        }

        @Override
        public BipedState createRenderState() {
            return new BipedState();
        }
    }
}
