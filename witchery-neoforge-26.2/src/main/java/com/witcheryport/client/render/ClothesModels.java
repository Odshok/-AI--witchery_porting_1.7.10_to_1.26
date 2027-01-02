package com.witcheryport.client.render;

import java.util.HashMap;
import java.util.Map;

import com.witcheryport.registry.WitcheryItems;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.ArmorStandRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.core.Rotations;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

/** Slot-specific geometry for Witchery's existing clothing textures. The vanilla armor layer supplies the pose and dye layers. */
public final class ClothesModels implements IClientItemExtensions {
    private final Map<String, WornModel> models = new HashMap<>();

    private ClothesModels() {
    }

    public static void register(RegisterClientExtensionsEvent event) {
        Item[] clothes = WitcheryItems.ALL.entrySet().stream()
                .filter(entry -> WitcheryItems.isClothing(entry.getKey()))
                .map(entry -> entry.getValue().get())
                .toArray(Item[]::new);
        event.registerItem(new ClothesModels(), clothes);
    }

    @Override
    public Model<?> getGenericArmorModel(ItemStack stack, EquipmentClientInfo.LayerType layer, Model original) {
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        String model = id.replace("silvered", "").replace("garlicked", "");
        return models.computeIfAbsent(model, ClothesModels::bake);
    }

    private static WornModel bake(String id) {
        int width = 128;
        int height = 64;
        if (id.startsWith("vampire")) {
            width = 64;
            height = 96;
        } else if (id.equals("earmuffs")) {
            width = 64;
        } else if (id.equals("kobolditehelm") || id.equals("quiverofmog") || id.equals("gurdleofgulg")) {
            width = 64;
            height = 32;
        }

        var mesh = HumanoidModel.createMesh(CubeDeformation.NONE, 0.0F);
        PartDefinition root = mesh.getRoot().clearRecursively();
        PartDefinition head = root.getChild("head");
        PartDefinition body = root.getChild("body");
        switch (id) {
            case "hunterhat" -> {
                box(head, "brim", 0, 50, -6.5F, -6, -6.5F, 13, 1, 13, 0.32F);
                box(head, "band", 40, 52, -4, -8, -4, 8, 2, 8, 0.52F);
                box(head, "crown", 12, 41, -3.5F, -10, -3.5F, 7, 2, 7, 0.52F);
            }
            case "huntercoat" -> {
                jacket(root, 0, 0.4F, 12);
                box(body, "coat_tails", 41, 33, -5.5F, 12, -3, 11, 10, 6, -0.3F);
            }
            case "hunterlegs" -> legs(root, 0, 0.2F, 0, 12);
            case "hunterboots" -> legs(root, 0, 0.45F, 0, 12);
            case "witchhat" -> {
                box(head, "brim", 0, 49, -7, -7, -7, 14, 1, 14, 0);
                box(head, "band", 0, 36, -5, -9, -5, 10, 2, 10, 0);
                box(head, "crown", 31, 34, -3, -14, -3, 6, 5, 6, 0);
                box(head, "tip", 50, 34, -1, -17, -1, 2, 3, 2, 0);
            }
            case "babashat" -> {
                PartDefinition brim = part(head, "brim", 72, 48, 0, 0, 0, 14, 2, 14, 0.52F, PartPose.offset(-7, -8, -7));
                PartDefinition crown = part(brim, "crown", 83, 29, 0, 0, 0, 7, 4, 7, 0.4F,
                        PartPose.offsetAndRotation(3.75F, -4, 4, -0.052F, 0, 0.026F));
                PartDefinition bend = part(crown, "bend", 83, 40, 0, 0, 0, 4, 4, 4, 0,
                        PartPose.offsetAndRotation(1.75F, -4, 2, -0.105F, 0, 0.052F));
                part(bend, "tip", 81, 48, 0, 0, 0, 1, 2, 1, 0.25F, PartPose.offsetAndRotation(1.75F, -2, 2, -0.209F, 0, 0.105F));
            }
            case "witchrobe", "necromancerrobe" -> {
                jacket(root, 0, 0.38F, 12);
                box(body, "robe_hem", 43, 46, -4, 12, -2, 8, 6, 4, 0.38F);
                if (id.equals("necromancerrobe")) {
                    box(root.getChild("right_arm"), "shoulder", 61, 32, -4, -2, -3, 5, 1, 6, 0.48F);
                    box(root.getChild("left_arm"), "shoulder", 61, 39, 0, -2, -3, 5, 1, 6, 0.48F);
                }
            }
            case "bitingbelt", "barkbelt", "gurdleofgulg" -> torso(body, 0.72F);
            case "iceslippers", "rubyslippers", "seepingshoes" -> legs(root, 0, 0.36F, 0, 12);
            case "kobolditehelm" -> box(head, "helm", 0, 0, -4, -8, -4, 8, 8, 8, 0.61F);
            case "quiverofmog" -> {
                torso(body, 0.5F);
                var angle = PartPose.offsetAndRotation(0, 7, 2.5F, 0, 0, -0.349F);
                part(body, "quiver", 33, 0, -2, -3, 0, 4, 7, 1, 0, angle);
                part(body, "right_arrow", 44, 4, 0.5F, -5, 0, 1, 2, 1, 0, angle);
                part(body, "left_arrow", 44, 4, -1.5F, -5, 0, 1, 2, 1, 0, angle);
                part(body, "fletching", 44, 0, -2, -7, 0, 4, 2, 1, 0, angle);
            }
            case "earmuffs" -> {
                box(head, "band_top", 46, 38, -4, -10, -0.5F, 8, 1, 1, 0);
                box(head, "band_left", 46, 32, 4, -10, -0.5F, 1, 4, 1, 0);
                box(head, "band_right", 46, 32, -5, -10, -0.5F, 1, 4, 1, 0);
                box(head, "left_pad", 33, 32, 4, -6, -2, 2, 4, 4, 0);
                box(head, "right_pad", 33, 32, -6, -6, -2, 2, 4, 4, 0);
            }
            case "deathscowl" -> {
                box(head, "skull", 56, 0, -4, -8, -4, 8, 8, 8, 0.5F);
                box(head, "hood", 0, 45, -4.5F, -8.5F, -4.5F, 9, 10, 9, 0.4F);
            }
            case "deathsrobe" -> {
                jacket(root, 56, 0.12F, 12);
                box(body, "robe", 36, 37, -4.5F, 0, -2.5F, 9, 22, 5, 0.1F);
                box(root.getChild("right_arm"), "sleeve", 64, 50, -3, -2, -2, 4, 10, 4, 0.18F);
                box(root.getChild("left_arm"), "sleeve", 64, 50, -1, -2, -2, 4, 10, 4, 0.18F);
            }
            case "deathsfeet" -> legs(root, 56, 0.25F, 0, 12);
            case "vampirehat" -> {
                box(head, "brim", 0, 85, -5, -7, -5, 10, 1, 10, 0.7F);
                box(head, "crown", 0, 67, -4, -15, -4, 8, 8, 8, 0.6F);
            }
            case "vampirehelmet" -> box(head, "helm", 32, 0, -4, -8, -4, 8, 8, 8, 0.5F);
            case "vampirecoat", "vampirecoat_female", "vampirechaincoat", "vampirechaincoat_female" -> {
                jacket(root, 0, 0.35F, 12);
                part(body, "cape", 0, 33, -6, 0, 2.5F, 12, 22, 1, 0, PartPose.offsetAndRotation(0, 1, 0, 0.046F, 0, 0));
                part(body, "collar_left", 0, 56, -3.5F, -8, 4, 7, 7, 1, 0, PartPose.rotation(-0.349F, 0.511F, 0.411F));
                part(body, "collar_right", 0, 56, -3.5F, -8, 4, 7, 7, 1, 0, PartPose.rotation(-0.349F, -0.511F, -0.411F));
                if (id.endsWith("_female")) {
                    part(body, "bodice", 16, 67, -4, -2, -5, 8, 4, 4, 0, PartPose.offsetAndRotation(0, 2, 0, Mth.PI / 4, 0, 0));
                }
            }
            case "vampirelegs" -> legs(root, 0, 0.24F, 0, 12);
            case "vampirelegs_kilt" -> {
                legs(root, 0, 0.24F, 0, 12);
                var hip = PartPose.offset(0, 11, 0);
                part(body, "kilt_back", 26, 32, -4.5F, 0, -2.5F, 9, 12, 5, 0, hip);
                part(body, "kilt_front", 26, 50, -4.5F, 0, -2.5F, 9, 12, 5, 0.02F, hip);
                part(body, "kilt_middle", 26, 68, -4.5F, 0, -2.5F, 9, 12, 5, -0.02F, hip);
            }
            case "vampireboots" -> legs(root, 0, 0.36F, 0, 12);
            default -> throw new IllegalArgumentException("Missing clothing model for " + id);
        }
        return new WornModel(LayerDefinition.create(mesh, width, height).bakeRoot(), id.equals("vampirelegs_kilt"));
    }

    private static void torso(PartDefinition body, float expansion) {
        box(body, "cloth", 16, 16, -4, 0, -2, 8, 12, 4, expansion);
    }

    private static void jacket(PartDefinition root, int uOffset, float expansion, int height) {
        box(root.getChild("body"), "cloth", 16 + uOffset, 16, -4, 0, -2, 8, 12, 4, expansion);
        box(root.getChild("right_arm"), "cloth", 40 + uOffset, 16, -3, -2, -2, 4, height, 4, expansion);
        mirroredBox(root.getChild("left_arm"), 40 + uOffset, -1, -2, height, expansion);
    }

    private static void legs(PartDefinition root, int uOffset, float expansion, float y, int height) {
        box(root.getChild("right_leg"), "cloth", uOffset, 16, -2, y, -2, 4, height, 4, expansion);
        mirroredBox(root.getChild("left_leg"), uOffset, -2, y, height, expansion);
    }

    private static void mirroredBox(PartDefinition parent, int u, float x, float y, int height, float expansion) {
        parent.addOrReplaceChild("cloth", CubeListBuilder.create().texOffs(u, 16).mirror()
                .addBox(x, y, -2, 4, height, 4, new CubeDeformation(expansion)), PartPose.ZERO);
    }

    private static void box(PartDefinition parent, String name, int u, int v, float x, float y, float z,
                            int width, int height, int depth, float expansion) {
        part(parent, name, u, v, x, y, z, width, height, depth, expansion, PartPose.ZERO);
    }

    private static PartDefinition part(PartDefinition parent, String name, int u, int v, float x, float y, float z,
                                       int width, int height, int depth, float expansion, PartPose pose) {
        return parent.addOrReplaceChild(name, CubeListBuilder.create().texOffs(u, v)
                .addBox(x, y, z, width, height, depth, new CubeDeformation(expansion)), pose);
    }

    private static final class WornModel extends HumanoidModel<HumanoidRenderState> {
        private final boolean kilt;

        private WornModel(ModelPart root, boolean kilt) {
            super(root);
            this.kilt = kilt;
        }

        @Override
        public void setupAnim(HumanoidRenderState state) {
            super.setupAnim(state);
            if (state instanceof ArmorStandRenderState stand) {
                rotate(head, stand.headPose);
                rotate(body, stand.bodyPose);
                rotate(rightArm, stand.rightArmPose);
                rotate(leftArm, stand.leftArmPose);
                rotate(rightLeg, stand.rightLegPose);
                rotate(leftLeg, stand.leftLegPose);
            }
            if (kilt) {
                body.getChild("kilt_back").xRot = Math.max(rightLeg.xRot, leftLeg.xRot);
                body.getChild("kilt_front").xRot = Math.min(rightLeg.xRot, leftLeg.xRot);
                body.getChild("kilt_middle").xRot = (rightLeg.xRot + leftLeg.xRot) * 0.5F;
            }
        }

        private static void rotate(ModelPart part, Rotations pose) {
            part.setRotation(pose.x() * Mth.DEG_TO_RAD, pose.y() * Mth.DEG_TO_RAD, pose.z() * Mth.DEG_TO_RAD);
        }
    }
}
