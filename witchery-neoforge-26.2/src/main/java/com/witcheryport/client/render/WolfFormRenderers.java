package com.witcheryport.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.witcheryport.Witchery;
import com.witcheryport.client.render.GoblinRenderers.BipedState;
import com.witcheryport.werewolf.WerewolfPlayer;

import net.minecraft.client.model.animal.wolf.AdultWolfModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.WolfRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderArmEvent;

/** Render the actual player using the model of the active lycanthrope form. */
@EventBusSubscriber(modid = Witchery.MODID, value = Dist.CLIENT)
public final class WolfFormRenderers {
    private static WolfRenderer wolf;
    private static WolfmanRenderer wolfman;
    private static ModelPart firstPersonArms;

    private WolfFormRenderers() {}

    @SubscribeEvent
    static void bakeRenderers(EntityRenderersEvent.AddLayers event) {
        var context = event.getContext();
        wolf = new WolfRenderer(context);
        wolfman = new WolfmanRenderer(context);
        firstPersonArms = context.bakeLayer(WerewolfRenderers.WOLFMAN);
    }

    public static EntityRenderState extract(AbstractClientPlayer player, float partialTick) {
        if (player.isSpectator()) {
            return null;
        }
        return switch (WerewolfPlayer.form(player)) {
            case WerewolfPlayer.FORM_WOLF -> wolf.createRenderState(player, partialTick);
            case WerewolfPlayer.FORM_WOLFMAN -> wolfman.createRenderState(player, partialTick);
            default -> null;
        };
    }

    public static EntityRenderer<?, ?> forState(EntityRenderState state) {
        if (state instanceof WolfPlayerState) {
            return wolf;
        }
        if (state instanceof WolfmanPlayerState) {
            return wolfman;
        }
        return null;
    }

    @SubscribeEvent
    static void renderFirstPersonArm(RenderArmEvent<?> event) {
        if (!(event.getAvatar() instanceof Player player) || player.isSpectator()) {
            return;
        }
        int form = WerewolfPlayer.form(player);
        if (form == WerewolfPlayer.FORM_WOLF) {
            event.setCanceled(true);
        } else if (form == WerewolfPlayer.FORM_WOLFMAN) {
            boolean right = event.getArm() == HumanoidArm.RIGHT;
            ModelPart arm = firstPersonArms.getChild(right ? "right_arm" : "left_arm");
            arm.resetPose();
            arm.zRot = right ? 0.1F : -0.1F;
            event.getSubmitNodeCollector().submitModelPart(arm, event.getPoseStack(),
                    RenderTypes.entityTranslucent(WerewolfRenderers.TEXTURE), event.getLightCoords(),
                    OverlayTexture.NO_OVERLAY, null);
            event.setCanceled(true);
        }
    }

    private static final class WolfPlayerState extends WolfRenderState {
        private final ItemStackRenderState mouthItem = new ItemStackRenderState();
    }

    private static final class WolfmanPlayerState extends BipedState {
        private final ItemStackRenderState rightHandItem = new ItemStackRenderState();
        private final ItemStackRenderState leftHandItem = new ItemStackRenderState();
    }

    private static final class WolfRenderer extends LivingEntityRenderer<AbstractClientPlayer, WolfPlayerState, AdultWolfModel> {
        private WolfRenderer(EntityRendererProvider.Context context) {
            super(context, new AdultWolfModel(context.bakeLayer(ModelLayers.WOLF)), 0.4F);
            addLayer(new WolfMouthItemLayer(this));
        }

        @Override
        public WolfPlayerState createRenderState() {
            return new WolfPlayerState();
        }

        @Override
        public Identifier getTextureLocation(WolfPlayerState state) {
            return state.texture;
        }

        @Override
        public void extractRenderState(AbstractClientPlayer player, WolfPlayerState state, float partialTick) {
            super.extractRenderState(player, state, partialTick);
            ItemStack mainHand = player.getMainHandItem();
            ItemStack heldItem = mainHand.isEmpty() ? player.getOffhandItem() : mainHand;
            itemModelResolver.updateForLiving(state.mouthItem, heldItem, ItemDisplayContext.GROUND, player);
        }
    }

    private static final class WolfmanRenderer
            extends LivingEntityRenderer<AbstractClientPlayer, WolfmanPlayerState, WerewolfRenderers.WolfmanModel> {
        private WolfmanRenderer(EntityRendererProvider.Context context) {
            super(context, new WerewolfRenderers.WolfmanModel(context.bakeLayer(WerewolfRenderers.WOLFMAN)), 0.5F);
            addLayer(new WolfmanHeldItemLayer(this));
        }

        @Override
        public WolfmanPlayerState createRenderState() {
            return new WolfmanPlayerState();
        }

        @Override
        public Identifier getTextureLocation(WolfmanPlayerState state) {
            return WerewolfRenderers.TEXTURE;
        }

        @Override
        public void extractRenderState(AbstractClientPlayer player, WolfmanPlayerState state, float partialTick) {
            super.extractRenderState(player, state, partialTick);
            state.attackTime = player.getAttackAnim(partialTick);
            itemModelResolver.updateForLiving(state.rightHandItem, player.getItemHeldByArm(HumanoidArm.RIGHT),
                    ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, player);
            itemModelResolver.updateForLiving(state.leftHandItem, player.getItemHeldByArm(HumanoidArm.LEFT),
                    ItemDisplayContext.THIRD_PERSON_LEFT_HAND, player);
        }
    }

    private static final class WolfMouthItemLayer extends RenderLayer<WolfPlayerState, AdultWolfModel> {
        private final ModelPart head;
        private final ModelPart muzzle;

        private WolfMouthItemLayer(WolfRenderer renderer) {
            super(renderer);
            head = renderer.getModel().root().getChild("head");
            muzzle = head.getChild("real_head");
        }

        @Override
        public void submit(PoseStack pose, SubmitNodeCollector collector, int light, WolfPlayerState state, float yaw, float pitch) {
            if (state.mouthItem.isEmpty()) {
                return;
            }
            pose.pushPose();
            getParentModel().root().translateAndRotate(pose);
            head.translateAndRotate(pose);
            muzzle.translateAndRotate(pose);
            // Center on the underside of the snout, accounting for the ground item transform.
            pose.translate(1.0F / 16.0F, 3.0F / 16.0F, -6.0F / 16.0F);
            pose.mulPose(Axis.XP.rotationDegrees(90.0F));
            state.mouthItem.submit(pose, collector, light, OverlayTexture.NO_OVERLAY, state.outlineColor);
            pose.popPose();
        }
    }

    private static final class WolfmanHeldItemLayer extends RenderLayer<WolfmanPlayerState, WerewolfRenderers.WolfmanModel> {
        private final ModelPart rightArm;
        private final ModelPart leftArm;

        private WolfmanHeldItemLayer(WolfmanRenderer renderer) {
            super(renderer);
            ModelPart root = renderer.getModel().root();
            rightArm = root.getChild("right_arm");
            leftArm = root.getChild("left_arm");
        }

        @Override
        public void submit(PoseStack pose, SubmitNodeCollector collector, int light, WolfmanPlayerState state, float yaw, float pitch) {
            submitHand(pose, collector, light, state.outlineColor, rightArm, state.rightHandItem, 1);
            submitHand(pose, collector, light, state.outlineColor, leftArm, state.leftHandItem, -1);
        }

        private void submitHand(PoseStack pose, SubmitNodeCollector collector, int light, int outline, ModelPart arm,
                ItemStackRenderState item, int side) {
            if (item.isEmpty()) {
                return;
            }
            pose.pushPose();
            getParentModel().root().translateAndRotate(pose);
            arm.translateAndRotate(pose);
            pose.mulPose(Axis.XP.rotationDegrees(-90.0F));
            pose.mulPose(Axis.YP.rotationDegrees(180.0F));
            // Use the ordinary hand orientation with the wolfman's longer arm.
            pose.translate(side / 16.0F, 2.0F / 16.0F, -12.0F / 16.0F);
            item.submit(pose, collector, light, OverlayTexture.NO_OVERLAY, outline);
            pose.popPose();
        }
    }
}
