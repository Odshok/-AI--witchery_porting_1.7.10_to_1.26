package com.witcheryport.client;

import com.witcheryport.Witchery;
import com.witcheryport.block.entity.TrapBlockEntity;
import com.witcheryport.client.render.BearTrapRenderer;
import com.witcheryport.client.render.SpectralFetishRenderer;
import com.witcheryport.client.render.BroomRenderer;
import com.witcheryport.client.render.ClothesModels;
import com.witcheryport.client.render.KettleRenderer;
import com.witcheryport.client.render.MachineRenderers;
import com.witcheryport.client.render.PlacedItemRenderer;
import com.witcheryport.client.screen.AltarScreen;
import com.witcheryport.client.screen.DistilleryScreen;
import com.witcheryport.client.screen.SpinningWheelScreen;
import com.witcheryport.client.screen.WitchesOvenScreen;
import com.witcheryport.item.Earmuffs;
import com.witcheryport.registry.WitcheryBlockEntities;
import com.witcheryport.registry.WitcheryMenus;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ExtractBlockOutlineRenderStateEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

/** Client-only registration and entry points. Common code reaches the client through {@link #openAltar}. */
@EventBusSubscriber(modid = Witchery.MODID, value = Dist.CLIENT)
public final class WitcheryClientEvents {
    private static boolean earmuffsWorn;

    private WitcheryClientEvents() {
    }

    @SubscribeEvent
    static void onPlaySound(PlaySoundEvent event) {
        var player = Minecraft.getInstance().player;
        if (player != null && Earmuffs.isWorn(player)) {
            event.setSound(null);
        }
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft client = Minecraft.getInstance();
        boolean wearingEarmuffs = client.player != null && Earmuffs.isWorn(client.player);
        if (wearingEarmuffs && !earmuffsWorn) {
            client.getSoundManager().stop();
        }
        earmuffsWorn = wearingEarmuffs;
    }

    @SubscribeEvent
    static void onRegisterItemExtensions(RegisterClientExtensionsEvent event) {
        ClothesModels.register(event);
    }

    @SubscribeEvent
    static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(com.witcheryport.registry.WitcheryEntities.CORPSE.get(), com.witcheryport.client.render.SleepingBodyRenderer::new);
        event.registerEntityRenderer(com.witcheryport.registry.WitcheryEntities.BROOM.get(), BroomRenderer::new);
        event.registerBlockEntityRenderer(WitcheryBlockEntities.TRAP.get(), BearTrapRenderer::new);
        event.registerBlockEntityRenderer(WitcheryBlockEntities.FETISH.get(), SpectralFetishRenderer::new);
        event.registerBlockEntityRenderer(WitcheryBlockEntities.WORSHIP_STATUE.get(), com.witcheryport.client.render.WorshipStatueRenderer::new);
        event.registerBlockEntityRenderer(WitcheryBlockEntities.REFILLING_CHEST.get(), net.minecraft.client.renderer.blockentity.ChestRenderer::new);
        event.registerBlockEntityRenderer(WitcheryBlockEntities.LEECH_CHEST.get(), com.witcheryport.client.render.LeechChestRenderer::new);
        event.registerBlockEntityRenderer(WitcheryBlockEntities.PLACED_ITEM.get(), PlacedItemRenderer::new);
        event.registerBlockEntityRenderer(WitcheryBlockEntities.KETTLE.get(), KettleRenderer::new);
        event.registerBlockEntityRenderer(WitcheryBlockEntities.CAULDRON.get(), com.witcheryport.client.render.CauldronRenderer::new);
        event.registerBlockEntityRenderer(WitcheryBlockEntities.GRASSPER.get(), com.witcheryport.client.render.GrassperRenderer::new);
        event.registerBlockEntityRenderer(WitcheryBlockEntities.POPPET_SHELF.get(), com.witcheryport.client.render.PoppetShelfRenderer::new);
        event.registerBlockEntityRenderer(WitcheryBlockEntities.CRYSTAL_BALL.get(), com.witcheryport.client.render.CrystalBallRenderer::new);
        event.registerBlockEntityRenderer(WitcheryBlockEntities.SPINNING_WHEEL.get(), MachineRenderers.Wheel::new);
        event.registerBlockEntityRenderer(WitcheryBlockEntities.DISTILLERY.get(), MachineRenderers.Distillery::new);
        com.witcheryport.client.render.WitcheryMobRenderers.registerRenderers(event);
    }

    @SubscribeEvent
    static void onRegisterStandaloneModels(ModelEvent.RegisterStandalone event) {
        MachineRenderers.registerModels(event);
        BearTrapRenderer.registerModel(event);
    }

    @SubscribeEvent
    static void onExtractBlockOutline(ExtractBlockOutlineRenderStateEvent event) {
        var player = Minecraft.getInstance().player;
        if (event.getLevel().getBlockEntity(event.getBlockPos()) instanceof TrapBlockEntity trap
                && trap.concealedFrom(player == null ? null : player.getUUID())) {
            event.setCanceled(true);
        }
    }

    /** Plants drawn with vanilla grey textures take the biome colour, like the vanilla plants they copy. */
    @SubscribeEvent
    static void onRegisterBlockTints(net.neoforged.neoforge.client.event.RegisterColorHandlersEvent.BlockTintSources event) {
        java.util.function.Function<String, net.minecraft.world.level.block.Block> block = name -> com.witcheryport.registry.WitcheryBlocks.ALL.get(name).get();
        event.register(java.util.List.of(net.minecraft.client.color.block.BlockTintSources.foliage()), block.apply("spanishmoss"), block.apply("vine"));
        event.register(java.util.List.of(net.minecraft.client.color.block.BlockTintSources.grassBlock()), block.apply("pitgrass"));
        event.register(java.util.List.of(net.minecraft.client.color.block.BlockTintSources.constant(
                net.minecraft.client.color.block.BlockColors.LILY_PAD_DEFAULT, net.minecraft.client.color.block.BlockColors.LILY_PAD_IN_WORLD)),
                block.apply("lilypad"), block.apply("leapinglily"));
        // legacy BlockMirrorWall.getBlockColor: the brew liquid textures tinted pale blue (0xCCDDFF)
        event.register(java.util.List.of(net.minecraft.client.color.block.BlockTintSources.constant(0xFFCCDDFF)), block.apply("mirrorwall"));
        event.register(java.util.List.of(net.minecraft.client.color.block.BlockTintSources.constant(0xFF00FF66)), block.apply("spiritportal"));
        event.register(java.util.List.of(net.minecraft.client.color.block.BlockTintSources.constant(0xFFFF0022)), block.apply("tormentportal"));
        event.register(java.util.List.of(net.minecraft.client.color.block.BlockTintSources.constant(0xFF345FDA)), block.apply("silvervat"));
        event.register(java.util.List.of(new net.minecraft.client.color.block.BlockTintSource() {
            @Override
            public int color(net.minecraft.world.level.block.state.BlockState state) {
                return 0xFF000000 | com.witcheryport.block.FetishBlock.dyeRgb(state.getValue(com.witcheryport.block.FetishBlock.COLOR));
            }

            @Override
            public java.util.Set<net.minecraft.world.level.block.state.properties.Property<?>> relevantProperties() {
                return java.util.Set.of(com.witcheryport.block.FetishBlock.COLOR);
            }
        }), block.apply("scarecrow"), block.apply("trent"));
    }

    @SubscribeEvent
    static void onRegisterLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(BroomRenderer.LAYER, BroomRenderer::layer);
        com.witcheryport.client.render.WitcheryMobRenderers.registerLayers(event);
    }

    @SubscribeEvent
    static void onRegisterScreens(RegisterMenuScreensEvent event) {
        event.register(WitcheryMenus.DISTILLERY.get(), DistilleryScreen::new);
        event.register(WitcheryMenus.SPINNING_WHEEL.get(), SpinningWheelScreen::new);
        event.register(WitcheryMenus.WITCHES_OVEN.get(), WitchesOvenScreen::new);
        event.register(WitcheryMenus.BREW_BAG.get(), com.witcheryport.client.screen.BrewBagScreen::new);
        event.register(WitcheryMenus.LEONARDS_URN.get(), com.witcheryport.client.screen.LeonardsUrnScreen::new);
        event.register(WitcheryMenus.POPPET_SHELF.get(), com.witcheryport.client.screen.PoppetShelfScreen::new);
    }

    public static void openAltar(BlockPos pos) {
        Minecraft.getInstance().setScreenAndShow(new AltarScreen(pos));
    }

    public static void openBiomeBook(net.minecraft.world.InteractionHand hand) {
        Minecraft.getInstance().setScreenAndShow(new com.witcheryport.client.screen.BiomeBookScreen(hand));
    }
}
