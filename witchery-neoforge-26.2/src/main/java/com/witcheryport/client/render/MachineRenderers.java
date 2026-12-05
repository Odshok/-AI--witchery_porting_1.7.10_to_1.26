package com.witcheryport.client.render;

import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.witcheryport.Witchery;
import com.witcheryport.block.entity.DistilleryBlockEntity;
import com.witcheryport.block.entity.SpinningWheelBlockEntity;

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
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.standalone.SimpleUnbakedStandaloneModel;
import net.neoforged.neoforge.client.model.standalone.StandaloneModelKey;

/** Draws the moving parts and jar rack over their static block models. */
public final class MachineRenderers {
    private static final StandaloneModelKey<BlockStateModelPart> WHEEL = new StandaloneModelKey<>(() -> "witchery:spinningwheel_rotor");
    private static final StandaloneModelKey<BlockStateModelPart> SPOOL = new StandaloneModelKey<>(() -> "witchery:spinningwheel_spool");
    private static final StandaloneModelKey<BlockStateModelPart> JAR = new StandaloneModelKey<>(() -> "witchery:distillery_bottle");
    private static final int[] TINTS = {};

    private MachineRenderers() {
    }

    public static void registerModels(ModelEvent.RegisterStandalone event) {
        event.register(WHEEL, model("spinningwheel_rotor"));
        event.register(SPOOL, model("spinningwheel_spool"));
        event.register(JAR, model("distillery_bottle"));
    }

    private static SimpleUnbakedStandaloneModel<BlockStateModelPart> model(String name) {
        return SimpleUnbakedStandaloneModel.simpleModelWrapper(Identifier.fromNamespaceAndPath(Witchery.MODID, "block/" + name));
    }

    private static void orient(float facing, PoseStack pose) {
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(180 - facing));
        pose.translate(-0.5, 0, -0.5);
    }

    private static void submitPart(StandaloneModelKey<BlockStateModelPart> key, BlockEntityRenderState state,
            PoseStack pose, SubmitNodeCollector collector) {
        var part = Minecraft.getInstance().getModelManager().getStandaloneModel(key);
        if (part != null) {
            collector.submitBlockModel(pose, RenderTypes.entityCutout(TextureAtlas.LOCATION_BLOCKS), List.of(part), TINTS,
                    state.lightCoords, OverlayTexture.NO_OVERLAY, 0);
        }
    }

    public static final class Wheel implements BlockEntityRenderer<SpinningWheelBlockEntity, Wheel.State> {
        public Wheel(BlockEntityRendererProvider.Context context) {
        }

        public static final class State extends BlockEntityRenderState {
            private float angle;
            private float facing;
        }

        @Override
        public State createRenderState() {
            return new State();
        }

        @Override
        public void extractRenderState(SpinningWheelBlockEntity wheel, State state, float partialTick, Vec3 cameraPos,
                ModelFeatureRenderer.CrumblingOverlay crumbling) {
            BlockEntityRenderer.super.extractRenderState(wheel, state, partialTick, cameraPos, crumbling);
            state.facing = wheel.getBlockState().getValue(HorizontalDirectionalBlock.FACING).toYRot();
            state.angle = wheel.isSpinning() ? (wheel.getLevel().getGameTime() % 10 + partialTick) * 36.0F : 0.0F;
        }

        @Override
        public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
            pose.pushPose();
            orient(state.facing, pose);
            pose.pushPose();
            pose.translate(0.5, 12.0 / 16, 4.5 / 16);
            pose.mulPose(Axis.XP.rotationDegrees(-state.angle));
            pose.translate(-0.5, -12.0 / 16, -4.5 / 16);
            submitPart(WHEEL, state, pose, collector);
            pose.popPose();
            pose.translate(0.5, 0, 13.0 / 16);
            pose.mulPose(Axis.YP.rotationDegrees(state.angle));
            pose.translate(-0.5, 0, -13.0 / 16);
            submitPart(SPOOL, state, pose, collector);
            pose.popPose();
        }
    }

    public static final class Distillery implements BlockEntityRenderer<DistilleryBlockEntity, Distillery.State> {
        public Distillery(BlockEntityRendererProvider.Context context) {
        }

        public static final class State extends BlockEntityRenderState {
            private int jars;
            private float facing;
        }

        @Override
        public State createRenderState() {
            return new State();
        }

        @Override
        public void extractRenderState(DistilleryBlockEntity distillery, State state, float partialTick, Vec3 cameraPos,
                ModelFeatureRenderer.CrumblingOverlay crumbling) {
            BlockEntityRenderer.super.extractRenderState(distillery, state, partialTick, cameraPos, crumbling);
            state.jars = distillery.displayedJarCount();
            state.facing = distillery.getBlockState().getValue(HorizontalDirectionalBlock.FACING).toYRot();
        }

        @Override
        public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
            pose.pushPose();
            orient(state.facing, pose);
            for (int jar = 0; jar < state.jars; jar++) {
                submitPart(JAR, state, pose, collector);
                pose.translate(-3.7 / 16, 0, 0);
            }
            pose.popPose();
        }
    }
}
