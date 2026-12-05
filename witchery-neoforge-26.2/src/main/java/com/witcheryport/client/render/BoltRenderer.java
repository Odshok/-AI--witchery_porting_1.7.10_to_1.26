package com.witcheryport.client.render;

import com.witcheryport.Witchery;
import com.witcheryport.entity.BoltProjectile;
import com.witcheryport.entity.BoltProjectile.Kind;

import net.minecraft.client.renderer.entity.ArrowRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.ArrowRenderState;
import net.minecraft.resources.Identifier;

public final class BoltRenderer extends ArrowRenderer<BoltProjectile, BoltRenderer.State> {
    private static final Identifier WOODEN = texture("bolt");
    private static final Identifier NULLIFYING = texture("bolt2");
    private static final Identifier HOLY = texture("bolt3");
    private static final Identifier SILVER = texture("bolt4");

    public BoltRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(BoltProjectile bolt, State state, float partialTick) {
        super.extractRenderState(bolt, state, partialTick);
        state.kind = bolt.kind();
    }

    @Override
    protected Identifier getTextureLocation(State state) {
        return switch (state.kind) {
            case WOODEN -> WOODEN;
            case NULLIFYING, POWERED_NULLIFYING -> NULLIFYING;
            case HOLY -> HOLY;
            case SILVER -> SILVER;
        };
    }

    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath(Witchery.MODID, "textures/entity/" + name + ".png");
    }

    public static final class State extends ArrowRenderState {
        private Kind kind = Kind.WOODEN;
    }
}
