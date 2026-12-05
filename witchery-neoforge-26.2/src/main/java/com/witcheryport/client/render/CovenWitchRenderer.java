package com.witcheryport.client.render;

import com.witcheryport.Witchery;
import com.witcheryport.entity.CovenWitch;

import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.monster.witch.WitchModel;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.WitchRenderState;
import net.minecraft.resources.Identifier;

/** Draws a coven witch with the vanilla witch model and the skin she was born with. */
public class CovenWitchRenderer extends MobRenderer<CovenWitch, CovenWitchRenderer.State, WitchModel> {
    public static class State extends WitchRenderState {
        public int skin;
    }

    public CovenWitchRenderer(EntityRendererProvider.Context context) {
        super(context, new WitchModel(context.bakeLayer(ModelLayers.WITCH)), 0.5F);
    }

    @Override
    public Identifier getTextureLocation(State state) {
        return Identifier.fromNamespaceAndPath(Witchery.MODID, "textures/entity/covenwitch" + (Math.floorMod(state.skin, 5) + 1) + ".png");
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(CovenWitch entity, State state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.skin = entity.getSkin();
        state.entityId = entity.getId();
    }
}
