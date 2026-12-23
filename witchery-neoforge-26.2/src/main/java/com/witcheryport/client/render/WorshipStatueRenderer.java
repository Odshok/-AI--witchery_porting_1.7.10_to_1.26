package com.witcheryport.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.witcheryport.block.FacingBlock;
import com.witcheryport.block.WorshipStatueBlock;
import com.witcheryport.block.entity.WorshipStatueBlockEntity;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.PlayerSkinRenderCache;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.Identifier;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.phys.Vec3;

public final class WorshipStatueRenderer implements BlockEntityRenderer<WorshipStatueBlockEntity, WorshipStatueRenderer.State> {
    private static final Identifier STONE = Identifier.fromNamespaceAndPath("witchery", "textures/block/statueofworship.png");
    private final PlayerSkinRenderCache skins;
    private final PlayerModel player;
    private final HumanoidModel<HumanoidRenderState> stone;

    public WorshipStatueRenderer(BlockEntityRendererProvider.Context context) {
        skins = context.playerSkinRenderCache();
        player = new PlayerModel(context.bakeLayer(ModelLayers.PLAYER), false);
        stone = new HumanoidModel<>(LayerDefinition.create(HumanoidModel.createMesh(CubeDeformation.NONE, 0), 64, 32).bakeRoot());
    }

    public static final class State extends BlockEntityRenderState {
        Identifier skin;
        float rotation;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(WorshipStatueBlockEntity statue, State state, float partialTick, Vec3 camera,
            ModelFeatureRenderer.CrumblingOverlay crumbling) {
        BlockEntityRenderer.super.extractRenderState(statue, state, partialTick, camera, crumbling);
        if (!statue.getBlockState().getValue(WorshipStatueBlock.HAS_MODEL)) {
            state.skin = null;
            return;
        }
        var owner = statue.owner();
        state.skin = owner == null ? DefaultPlayerSkin.getDefaultTexture()
                : skins.getOrDefault(owner.id().equals(UUIDUtil.createOfflinePlayerUUID(owner.name()))
                        ? ResolvableProfile.createUnresolved(owner.name())
                        : ResolvableProfile.createUnresolved(owner.id())).playerSkin().body().texturePath();
        state.rotation = 180 - statue.getBlockState().getValue(FacingBlock.FACING).toYRot();
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        if (state.skin == null) return;
        pose.pushPose();
        pose.translate(0.5, 1.5, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(state.rotation));
        pose.scale(-1, -1, 1);
        AvatarRenderState avatar = new AvatarRenderState();
        avatar.showJacket = avatar.showLeftPants = avatar.showRightPants = false;
        avatar.showLeftSleeve = avatar.showRightSleeve = false;
        collector.submitModel(player, avatar, pose, RenderTypes.entityCutout(state.skin), state.lightCoords,
                OverlayTexture.NO_OVERLAY, 0xFFB3B3B3, null, 0, state.breakProgress);
        collector.submitModel(stone, new HumanoidRenderState(), pose, RenderTypes.entityTranslucent(STONE), state.lightCoords,
                OverlayTexture.NO_OVERLAY, 0xFFCCCCCC, null, 0, null);
        pose.popPose();
    }
}
