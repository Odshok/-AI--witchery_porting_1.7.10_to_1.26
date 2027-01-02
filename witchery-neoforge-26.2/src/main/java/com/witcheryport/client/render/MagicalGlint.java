package com.witcheryport.client.render;

import java.util.List;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.witcheryport.Witchery;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.feature.ItemFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.TextureTransform;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import org.joml.Matrix4f;

@EventBusSubscriber(modid = Witchery.MODID, value = Dist.CLIENT)
public final class MagicalGlint {
    private static final float UV_SCALE = 1F / 3F;
    private static final TextureTransform SLOW = scroll("witchery_glint_slow", Math.PI / 6, 0.02);
    private static final TextureTransform FAST = scroll("witchery_glint_fast", -Math.PI / 6, 0.08);

    private MagicalGlint() {
    }

    public enum Style {
        GREEN("green", 0F, 0.38F, 0F),
        CYAN("cyan", 0.152F, 0.532F, 0.532F),
        VIOLET("violet", 0.38F, 0.19F, 0.608F);

        private final RenderPipeline pipeline;
        final List<RenderType> passes;

        Style(String name, float red, float green, float blue) {
            pipeline = RenderPipeline.builder(RenderPipelines.MATRICES_FOG_SNIPPET)
                    .withLocation(id("pipeline/glint_" + name))
                    .withVertexShader("core/glint")
                    .withFragmentShader(id("core/magical_glint"))
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                    .withShaderDefine("TINT_R", red)
                    .withShaderDefine("TINT_G", green)
                    .withShaderDefine("TINT_B", blue)
                    .withCull(false)
                    .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX)
                    .withPrimitiveTopology(PrimitiveTopology.QUADS)
                    .withColorTargetState(new ColorTargetState(BlendFunction.GLINT))
                    .withDepthStencilState(new DepthStencilState(CompareOp.EQUAL, false))
                    .build();
            passes = List.of(renderType(name + "_slow", pipeline, SLOW), renderType(name + "_fast", pipeline, FAST));
        }

        public void submitItem(PoseStack pose, SubmitNodeCollector collector, List<BakedQuad> quads) {
            for (RenderType pass : passes) {
                collector.order(1).submitCustomGeometry(pose, pass, (transform, vertices) -> {
                    var instance = new QuadInstance();
                    for (BakedQuad quad : quads) {
                        vertices.putBakedQuad(transform, quad, instance);
                    }
                });
            }
        }
    }

    public interface ItemLayer {
        void witchery$setGlint(Style style);
    }

    @SubscribeEvent
    static void registerPipelines(RegisterRenderPipelinesEvent event) {
        for (Style style : Style.values()) {
            event.registerPipeline(style.pipeline);
        }
    }

    private static RenderType renderType(String name, RenderPipeline pipeline, TextureTransform transform) {
        return RenderType.create("witchery_glint_" + name, RenderSetup.builder(pipeline)
                .withTexture("Sampler0", ItemFeatureRenderer.ENCHANTED_GLINT_ITEM)
                .setTextureTransform(transform)
                .createRenderSetup());
    }

    private static TextureTransform scroll(String name, double angle, double uvPerTick) {
        return new TextureTransform(name, () -> {
            double ticks = Util.getMillis() / 50.0 * (2 * Minecraft.getInstance().options.glintSpeed().get());
            double travel = ticks * uvPerTick * UV_SCALE;
            float u = (float) (-Math.sin(angle) * travel % 1);
            float v = (float) (Math.cos(angle) * travel % 1);
            return new Matrix4f().translation(u, v, 0).rotateZ((float) angle).scale(UV_SCALE);
        });
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Witchery.MODID, path);
    }
}
