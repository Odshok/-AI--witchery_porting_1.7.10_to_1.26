package com.witcheryport.client.render;

import java.util.ArrayList;
import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.witcheryport.block.FetishBlock;
import com.witcheryport.block.entity.FetishBlockEntity;
import com.witcheryport.registry.WitcheryBlocks;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** The base model is 60% opaque. Legacy dyed cloth is 70% opaque and the idol's face stays solid. */
public final class SpectralFetishRenderer implements BlockEntityRenderer<FetishBlockEntity, SpectralFetishRenderer.State> {
    private static final int ALPHA = 0x99000000;

    public SpectralFetishRenderer(BlockEntityRendererProvider.Context context) {}

    public static final class State extends BlockEntityRenderState {
        final List<BakedQuad> quads = new ArrayList<>();
        int dyed;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(FetishBlockEntity fetish, State state, float partialTick, Vec3 cameraPos,
            ModelFeatureRenderer.CrumblingOverlay crumbling) {
        BlockEntityRenderer.super.extractRenderState(fetish, state, partialTick, cameraPos, crumbling);
        state.quads.clear();
        var block = fetish.getBlockState();
        if (!block.getValue(FetishBlock.SPECTRAL)) return;
        int dyeAlpha = block.is(WitcheryBlocks.ALL.get("trent").get()) ? 0xFF000000 : 0xB3000000;
        state.dyed = dyeAlpha | FetishBlock.dyeRgb(block.getValue(FetishBlock.COLOR));
        var regular = block.setValue(FetishBlock.SPECTRAL, false);
        var model = Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(regular);
        List<BlockStateModelPart> parts = new ArrayList<>();
        model.collectParts(RandomSource.create(regular.getSeed(state.blockPos)), parts);
        for (var part : parts) {
            state.quads.addAll(part.getQuads(null));
            for (var direction : Direction.values()) state.quads.addAll(part.getQuads(direction));
        }
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        if (state.quads.isEmpty()) return;
        collector.submitCustomGeometry(pose, RenderTypes.entityTranslucent(TextureAtlas.LOCATION_BLOCKS), (transform, buffer) -> {
            QuadInstance instance = new QuadInstance();
            instance.setLightCoords(state.lightCoords);
            instance.setOverlayCoords(OverlayTexture.NO_OVERLAY);
            for (var quad : state.quads) {
                instance.setColor(quad.materialInfo().tintIndex() < 0 ? ALPHA | 0xFFFFFF : state.dyed);
                buffer.putBakedQuad(transform, quad, instance);
            }
        });
    }
}
