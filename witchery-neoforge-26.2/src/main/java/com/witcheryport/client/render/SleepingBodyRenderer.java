package com.witcheryport.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.witcheryport.entity.SleepingBody;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.PlayerSkinRenderCache;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Pose;

public final class SleepingBodyRenderer extends MobRenderer<SleepingBody, SleepingBodyRenderer.State, HumanoidModel<SleepingBodyRenderer.State>> {
    private final PlayerSkinRenderCache skins;

    public SleepingBodyRenderer(EntityRendererProvider.Context context) {
        super(context, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER)), 0.35F);
        skins = context.getPlayerSkinRenderCache();
    }

    public static final class State extends HumanoidRenderState {
        Identifier skin;
    }

    @Override public State createRenderState() { return new State(); }
    @Override public Identifier getTextureLocation(State state) { return state.skin; }

    @Override
    protected void setupRotations(State state, PoseStack stack, float bodyRot, float scale) {
        // The sleeping transform pivots at the feet. Centre the torso over the body's hitbox.
        stack.translate(0.94F, 0.26F, 0);
        super.setupRotations(state, stack, 0, scale);
    }

    @Override
    public void extractRenderState(SleepingBody body, State state, float partialTick) {
        super.extractRenderState(body, state, partialTick);
        state.skin = skins.getOrDefault(body.profile()).playerSkin().body().texturePath();
        state.pose = Pose.SLEEPING;
    }
}
