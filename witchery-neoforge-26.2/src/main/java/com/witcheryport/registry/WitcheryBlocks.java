package com.witcheryport.registry;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;

import com.witcheryport.Witchery;
import com.witcheryport.block.AltarBlock;
import com.witcheryport.block.AltarDecorBlock;
import com.witcheryport.block.BarrierBlock;
import com.witcheryport.block.BloodRoseBlock;
import com.witcheryport.block.BrambleBlock;
import com.witcheryport.block.BrewCactusBlock;
import com.witcheryport.block.BrewLilyPadBlock;
import com.witcheryport.block.BrewVineBlock;
import com.witcheryport.block.CircleBlock;
import com.witcheryport.block.CritterSnareBlock;
import com.witcheryport.block.DemonHeartBlock;
import com.witcheryport.block.GlowGlobeBlock;
import com.witcheryport.block.GrassperBlock;
import com.witcheryport.block.InfinityEggBlock;
import com.witcheryport.block.LeapingLilyBlock;
import com.witcheryport.block.MagicLightBlock;
import com.witcheryport.block.MountedHeadBlock;
import com.witcheryport.block.PitBlock;
import com.witcheryport.block.PlantMineBlock;
import com.witcheryport.block.SomnianCottonBlock;
import com.witcheryport.block.SpanishMossBlock;
import com.witcheryport.block.SpreadingPlantBlock;
import com.witcheryport.block.StockadeBlock;
import com.witcheryport.block.VoidBrambleBlock;
import com.witcheryport.block.ColoredBlock;
import com.witcheryport.block.DistilleryBlock;
import com.witcheryport.block.FacingBlock;
import com.witcheryport.block.GlyphBlock;
import com.witcheryport.block.KettleBlock;
import com.witcheryport.block.CauldronBlock;
import com.witcheryport.block.PlacedItemBlock;
import com.witcheryport.block.SpinningWheelBlock;
import com.witcheryport.block.WickerBundleBlock;
import com.witcheryport.block.WitchCropBlock;
import com.witcheryport.block.WitchesOvenBlock;
import com.witcheryport.block.WoodTypedBlock;
import com.witcheryport.block.WitchWood;
import com.witcheryport.block.WoodTypedLeaves;
import com.witcheryport.block.WoodTypedLog;
import com.witcheryport.block.WoodTypedSapling;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.block.PressurePlateBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.WoodType;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Registers every legacy block. Blocks with a known state layout get a matching class; all others stay
 * simple placeholders until their behavior is ported.
 */
public final class WitcheryBlocks {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Witchery.MODID);

    public static final Map<String, DeferredBlock<? extends Block>> ALL = new LinkedHashMap<>();

    private static final Map<String, Function<Properties, ? extends Block>> FACTORIES = new LinkedHashMap<>();
    private static final Map<String, java.util.function.UnaryOperator<Properties>> PROPERTIES = new LinkedHashMap<>();

    static {
        // legacy growth stages: most herbs 4, garlic 5, wolfsbane 7; the artichoke grows on water; bone meal gives mindrake
        // and wolfsbane one stage at a time
        for (String crop : new String[] {"belladonna", "mandrake", "snowbell", "wormwood"}) {
            FACTORIES.put(crop, p -> new WitchCropBlock(p, 4, false, true));
        }
        FACTORIES.put("artichoke", p -> new WitchCropBlock(p, 4, true, true));
        FACTORIES.put("mindrake", p -> new WitchCropBlock(p, 4, false, false));
        FACTORIES.put("garlicplant", p -> new WitchCropBlock(p, 5, false, true));
        FACTORIES.put("wolfsbane", p -> new WitchCropBlock(p, 7, false, false));
        // herbs behave like vanilla wheat: walk-through, broken at a touch (legacy hardness 0), crop sounds
        for (String crop : new String[] {"belladonna", "mandrake", "snowbell", "wormwood", "artichoke", "mindrake", "garlicplant", "wolfsbane"}) {
            PROPERTIES.put(crop, p -> p.noCollision().instabreak().noOcclusion().sound(SoundType.CROP).pushReaction(PushReaction.DESTROY));
        }
        // legacy BlockWitchLeaves: hardness 0.2 and grass sounds, i.e. the vanilla oak leaves
        PROPERTIES.put("witchleaves", p -> p.strength(0.2F).randomTicks().sound(SoundType.GRASS).noOcclusion()
                .isValidSpawn(Blocks::ocelotOrParrot)
                .isSuffocating((state, level, pos) -> false).isViewBlocking((state, level, pos) -> false)
                .isRedstoneConductor((state, level, pos) -> false).ignitedByLava().pushReaction(PushReaction.DESTROY));
        // legacy BlockSpinningWheel: wood, hardness 3.5 (an axe block)
        PROPERTIES.put("spinningwheel", p -> p.strength(3.5F).noOcclusion().sound(SoundType.WOOD).ignitedByLava());
        FACTORIES.put("altar", AltarBlock::new);
        FACTORIES.put("wolfaltar", com.witcheryport.block.WolfAltarBlock::new);
        PROPERTIES.put("wolfaltar", p -> p.strength(2.5F, 1000.0F).noOcclusion().sound(SoundType.STONE));
        FACTORIES.put("placeditem", PlacedItemBlock::new);
        FACTORIES.put("kettle", KettleBlock::new);
        FACTORIES.put("cauldron", CauldronBlock::new);
        FACTORIES.put("brazier", com.witcheryport.block.BrazierBlock::new);
        FACTORIES.put("wallgen", com.witcheryport.block.WallGeneratorBlock::new);
        PROPERTIES.put("wallgen", p -> p.strength(-1, 9999).noCollision().noOcclusion().noLootTable().pushReaction(PushReaction.BLOCK));
        FACTORIES.put("slurp", com.witcheryport.block.SlurpBlock::new);
        FACTORIES.put("brewgas", p -> new com.witcheryport.block.BrewCloudBlock(p, true));
        FACTORIES.put("brewliquid", p -> new com.witcheryport.block.BrewCloudBlock(p, false));
        PROPERTIES.put("brewgas", p -> p.strength(-1.0F, 0.0F).noCollision().noOcclusion().noLootTable().replaceable().pushReaction(PushReaction.DESTROY));
        PROPERTIES.put("brewliquid", p -> p.strength(-1.0F, 0.0F).noCollision().noOcclusion().noLootTable().replaceable().pushReaction(PushReaction.DESTROY));
        PROPERTIES.put("slurp", p -> p.strength(-1.0F, 3600000.0F).noCollision().noOcclusion().noLootTable().replaceable().pushReaction(PushReaction.DESTROY));
        PROPERTIES.put("brazier", p -> p.strength(3.5F).noOcclusion().sound(SoundType.METAL).requiresCorrectToolForDrops());
        FACTORIES.put("distilleryidle", DistilleryBlock::new);
        FACTORIES.put("spinningwheel", SpinningWheelBlock::new);
        FACTORIES.put("witchesovenidle", WitchesOvenBlock::new);
        FACTORIES.put("circle", CircleBlock::new);
        FACTORIES.put("barrier", BarrierBlock::new);
        for (String glyph : new String[] {"circleglyphritual", "circleglyphotherwhere", "circleglyphinfernal"}) {
            FACTORIES.put(glyph, GlyphBlock::new);
        }
        FACTORIES.put("statueofworship", com.witcheryport.block.WorshipStatueBlock::new);
        PROPERTIES.put("statueofworship", p -> p.strength(3.5F, 20.0F).noOcclusion().pushReaction(PushReaction.BLOCK));
        FACTORIES.put("refillingchest", com.witcheryport.block.RefillingChestBlock::new);
        PROPERTIES.put("refillingchest", p -> p.strength(-1, 9999).noOcclusion().sound(SoundType.WOOD).pushReaction(PushReaction.BLOCK));
        PROPERTIES.put("force", p -> p.strength(-1, 9999).noOcclusion().noLootTable().sound(SoundType.GLASS).pushReaction(PushReaction.BLOCK));
        PROPERTIES.put("tormentstone", p -> p.strength(-1, 9999).noLootTable().pushReaction(PushReaction.BLOCK));
        FACTORIES.put("force", com.witcheryport.block.ForceBlock::new);
        FACTORIES.put("tormentstone", com.witcheryport.block.ForceBlock::new);
        FACTORIES.put("tormentportal", com.witcheryport.block.TormentPortalBlock::new);
        PROPERTIES.put("tormentportal", p -> p.strength(-1, 9999).noCollision().noOcclusion().noLootTable()
                .lightLevel(state -> 11).sound(SoundType.GLASS).pushReaction(PushReaction.BLOCK));
        FACTORIES.put("coffinblock", com.witcheryport.vampire.CoffinBlock::new);
        PROPERTIES.put("coffinblock", p -> p.strength(1.0F).noOcclusion().sound(SoundType.WOOD)
                .ignitedByLava().pushReaction(PushReaction.BLOCK));
        // blocks the legacy mod drew with tile-entity models: legacy bounds, hardness and material sound
        FACTORIES.put("beartrap", com.witcheryport.block.TrapBlock.Bear::new);
        FACTORIES.put("wolftrap", com.witcheryport.block.TrapBlock.Wolf::new);
        java.util.function.UnaryOperator<Properties> trapProperties = p -> p.strength(5.0F, 10.0F)
                .noCollision().noOcclusion().sound(SoundType.METAL).pushReaction(PushReaction.BLOCK);
        PROPERTIES.put("beartrap", trapProperties);
        PROPERTIES.put("wolftrap", p -> trapProperties.apply(p).noLootTable());
        FACTORIES.put("bloodcrucible", com.witcheryport.block.BloodCrucibleBlock::new);
        PROPERTIES.put("bloodcrucible", p -> p.strength(2.5F).noOcclusion().sound(SoundType.STONE));
        FACTORIES.put("daylightcollector", com.witcheryport.block.DaylightCollectorBlock::new);
        PROPERTIES.put("daylightcollector", p -> p.strength(3.5F).noOcclusion().sound(SoundType.METAL));
        FACTORIES.put("garlicgarland", com.witcheryport.block.GarlicGarlandBlock::new);
        PROPERTIES.put("garlicgarland", p -> p.strength(0.2F).noCollision().noOcclusion().sound(SoundType.GRASS));
        FACTORIES.put("silvervat", com.witcheryport.block.SilverVatBlock::new);
        PROPERTIES.put("silvervat", p -> p.strength(8.0F).noOcclusion().sound(SoundType.METAL));
        for (String fetish : new String[] {"scarecrow", "trent", "witchsladder"}) {
            FACTORIES.put(fetish, com.witcheryport.block.FetishBlock::new);
            PROPERTIES.put(fetish, p -> {
                p.strength(3.5F, 60000.0F).noOcclusion().sound(SoundType.WOOD).pushReaction(PushReaction.BLOCK);
                return fetish.equals("witchsladder") ? p.noCollision() : p;
            });
        }
        FACTORIES.put("leechchest", com.witcheryport.block.LeechChestBlock::new);
        PROPERTIES.put("leechchest", p -> p.strength(25.0F).noOcclusion().sound(SoundType.STONE));
        FACTORIES.put("mirrorblock", p -> new com.witcheryport.block.MirrorBlock(p, false));
        FACTORIES.put("mirrorblock2", p -> new com.witcheryport.block.MirrorBlock(p, true));
        PROPERTIES.put("mirrorblock", p -> p.strength(1.0F, 9999.0F).noOcclusion().sound(SoundType.GLASS).pushReaction(PushReaction.BLOCK));
        PROPERTIES.put("mirrorblock2", p -> p.strength(-1, 9999).noOcclusion().noLootTable().sound(SoundType.GLASS).pushReaction(PushReaction.BLOCK));
        PROPERTIES.put("mirrorwall", p -> p.strength(-1, 9999).noLootTable().sound(SoundType.GLASS).pushReaction(PushReaction.BLOCK));
        // legacy BlockFumeFunnel: iron, hardness 3.5; the model joins the oven below and beside it
        for (String funnel : new String[] {"fumefunnel", "filteredfumefunnel"}) {
            FACTORIES.put(funnel, com.witcheryport.block.FumeFunnelBlock::new);
            PROPERTIES.put(funnel, p -> p.strength(3.5F).noOcclusion().sound(SoundType.METAL));
        }
        FACTORIES.put("witchwood", WoodTypedBlock::new);
        FACTORIES.put("witchlog", WoodTypedLog::new);
        FACTORIES.put("witchleaves", p -> new WoodTypedLeaves(0.01F, p));
        FACTORIES.put("witchsapling", WoodTypedSapling::new);
        // legacy hardness 0 and grass sounds, i.e. the vanilla sapling; random ticks let it grow on its own
        PROPERTIES.put("witchsapling", p -> plant(p).randomTicks());
        FACTORIES.put("wickerbundle", WickerBundleBlock::new);
        FACTORIES.put("shadedglass", ColoredBlock::new);
        FACTORIES.put("shadedglass_active", ColoredBlock::new);

        for (String wood : new String[] {"rowan", "alder", "hawthorn"}) {
            FACTORIES.put("stairswood" + wood, p -> new StairBlock(Blocks.OAK_PLANKS.defaultBlockState(), p));
        }
        FACTORIES.put("icestairs", p -> new StairBlock(Blocks.ICE.defaultBlockState(), p));
        FACTORIES.put("snowstairs", p -> new StairBlock(Blocks.SNOW_BLOCK.defaultBlockState(), p));
        for (String slab : new String[] {"witchwoodslab", "iceslab", "snowslab"}) {
            FACTORIES.put(slab, SlabBlock::new);
        }
        FACTORIES.put("rowanwooddoor", com.witcheryport.block.RowanDoorBlock::new);
        for (String door : new String[] {"alderwooddoor", "icedoor"}) {
            FACTORIES.put(door, p -> new DoorBlock(BlockSetType.OAK, p));
        }
        FACTORIES.put("icefence", FenceBlock::new);
        FACTORIES.put("icefencegate", p -> new FenceGateBlock(WoodType.OAK, p));
        FACTORIES.put("icepressureplate", com.witcheryport.block.IcePressurePlateBlock::new);
        FACTORIES.put("snowpressureplate", p -> new PressurePlateBlock(BlockSetType.OAK, p));
        // legacy hardness: witch wood 2 (planks), rowan door 5, alder door 3, perpetual ice 2, snow 0.2. Ice pieces see
        // through (translucent vanilla ice texture) and stay slippery; doors and plates as their vanilla counterparts.
        for (String wood : new String[] {"stairswoodrowan", "stairswoodalder", "stairswoodhawthorn", "witchwoodslab"}) {
            PROPERTIES.put(wood, p -> p.strength(2.0F, 3.0F).sound(SoundType.WOOD).ignitedByLava());
        }
        PROPERTIES.put("rowanwooddoor", p -> p.strength(5.0F).noOcclusion().sound(SoundType.WOOD).ignitedByLava().pushReaction(PushReaction.DESTROY));
        PROPERTIES.put("alderwooddoor", p -> p.strength(3.0F).noOcclusion().sound(SoundType.WOOD).ignitedByLava().pushReaction(PushReaction.DESTROY));
        PROPERTIES.put("icedoor", p -> p.strength(2.0F).noOcclusion().sound(SoundType.GLASS).pushReaction(PushReaction.DESTROY));
        for (String ice : new String[] {"icestairs", "iceslab", "icefence", "icefencegate"}) {
            PROPERTIES.put(ice, p -> p.strength(2.0F, 5.0F).friction(0.98F).noOcclusion().sound(SoundType.GLASS));
        }
        for (String snow : new String[] {"snowstairs", "snowslab"}) {
            PROPERTIES.put(snow, p -> p.strength(0.2F).sound(SoundType.SNOW));
        }
        PROPERTIES.put("icepressureplate", p -> p.strength(0.5F).noCollision().noOcclusion().sound(SoundType.GLASS).pushReaction(PushReaction.DESTROY));
        PROPERTIES.put("snowpressureplate", p -> p.strength(0.5F).noCollision().sound(SoundType.SNOW).pushReaction(PushReaction.DESTROY));
        // cursed copies left by triggered brews (block/CursedBlocks)
        FACTORIES.put("cbuttonwood", p -> new com.witcheryport.block.CursedBlocks.Button(BlockSetType.OAK, 30, p));
        FACTORIES.put("cbuttonstone", p -> new com.witcheryport.block.CursedBlocks.Button(BlockSetType.STONE, 20, p));
        FACTORIES.put("clever", com.witcheryport.block.CursedBlocks.Lever::new);
        FACTORIES.put("cwoodpressureplate", p -> new com.witcheryport.block.CursedBlocks.Plate(BlockSetType.OAK, p));
        FACTORIES.put("cstonepressureplate", p -> new com.witcheryport.block.CursedBlocks.Plate(BlockSetType.STONE, p));
        FACTORIES.put("csnowpressureplate", p -> new com.witcheryport.block.CursedBlocks.Plate(BlockSetType.OAK, p));
        FACTORIES.put("cwoodendoor", p -> new com.witcheryport.block.CursedBlocks.Door(BlockSetType.OAK, p));
        for (String cursed : new String[] {"cbuttonwood", "cbuttonstone", "clever"}) {
            PROPERTIES.put(cursed, p -> p.strength(0.5F).noCollision().pushReaction(PushReaction.DESTROY));
        }
        for (String cursed : new String[] {"cwoodpressureplate", "cstonepressureplate", "csnowpressureplate"}) {
            PROPERTIES.put(cursed, p -> p.strength(0.5F).noCollision().forceSolidOn().pushReaction(PushReaction.DESTROY));
        }
        PROPERTIES.put("cwoodendoor", p -> p.strength(3.0F).noOcclusion().sound(SoundType.WOOD).pushReaction(PushReaction.DESTROY));

        // block 2: plants with behaviour, brew blocks and simple decor
        FACTORIES.put("bramble", BrambleBlock::new);
        PROPERTIES.put("bramble", p -> p.strength(20.0F, 1000.0F).noCollision().noOcclusion().sound(SoundType.GRASS).pushReaction(PushReaction.DESTROY));
        FACTORIES.put("voidbramble", VoidBrambleBlock::new);
        PROPERTIES.put("voidbramble", p -> p.strength(-1.0F, 1000.0F).noCollision().noOcclusion().lightLevel(s -> 2).sound(SoundType.GRASS)
                .pushReaction(PushReaction.BLOCK));
        FACTORIES.put("glintweed", p -> new SpreadingPlantBlock(p, true));
        PROPERTIES.put("glintweed", p -> plant(p).lightLevel(s -> 14));
        FACTORIES.put("embermoss", p -> new SpreadingPlantBlock(p, false));
        PROPERTIES.put("embermoss", p -> plant(p).lightLevel(s -> 6));
        FACTORIES.put("spanishmoss", SpanishMossBlock::new);
        PROPERTIES.put("spanishmoss", p -> p.strength(0.2F).noCollision().randomTicks().sound(SoundType.VINE).ignitedByLava()
                .pushReaction(PushReaction.DESTROY).replaceable());
        FACTORIES.put("leapinglily", LeapingLilyBlock::new);
        PROPERTIES.put("leapinglily", p -> p.instabreak().noOcclusion().lightLevel(s -> 6).sound(SoundType.LILY_PAD).pushReaction(PushReaction.DESTROY));
        FACTORIES.put("plantmine", PlantMineBlock::new);
        PROPERTIES.put("plantmine", p -> plant(p).strength(6.0F, 1000.0F).randomTicks());
        FACTORIES.put("bloodrose", BloodRoseBlock::new);
        PROPERTIES.put("bloodrose", WitcheryBlocks::plant);
        FACTORIES.put("crittersnare", CritterSnareBlock::new);
        PROPERTIES.put("crittersnare", WitcheryBlocks::plant);
        FACTORIES.put("grassper", GrassperBlock::new);
        PROPERTIES.put("grassper", p -> p.strength(0.0F).noCollision().noOcclusion().sound(SoundType.GRASS).pushReaction(PushReaction.DESTROY));
        FACTORIES.put("somniancotton", SomnianCottonBlock::new);
        PROPERTIES.put("somniancotton", p -> plant(p).randomTicks());
        FACTORIES.put("web", net.minecraft.world.level.block.WebBlock::new);
        PROPERTIES.put("web", p -> p.strength(8.0F).noCollision().noOcclusion().noLootTable().pushReaction(PushReaction.DESTROY));
        FACTORIES.put("vine", BrewVineBlock::new);
        PROPERTIES.put("vine", p -> p.strength(0.2F).noCollision().noOcclusion().noLootTable().sound(SoundType.VINE).pushReaction(PushReaction.DESTROY));
        FACTORIES.put("cactus", BrewCactusBlock::new);
        PROPERTIES.put("cactus", p -> p.strength(0.4F).noOcclusion().noLootTable().sound(SoundType.WOOL).pushReaction(PushReaction.DESTROY));
        FACTORIES.put("lilypad", BrewLilyPadBlock::new);
        PROPERTIES.put("lilypad", p -> p.instabreak().noOcclusion().sound(SoundType.LILY_PAD).pushReaction(PushReaction.DESTROY));
        FACTORIES.put("pitdirt", PitBlock::new);
        PROPERTIES.put("pitdirt", p -> p.strength(0.5F).sound(SoundType.GRAVEL));
        FACTORIES.put("pitgrass", PitBlock::new);
        PROPERTIES.put("pitgrass", p -> p.strength(0.6F).sound(SoundType.GRASS));
        FACTORIES.put("perpetualice", net.minecraft.world.level.block.HalfTransparentBlock::new);
        PROPERTIES.put("perpetualice", p -> p.strength(2.0F, 5.0F).friction(0.98F).noOcclusion().sound(SoundType.GLASS)
                .isValidSpawn((s, l, pos, type) -> false).isRedstoneConductor((s, l, pos) -> false));
        FACTORIES.put("stockade", StockadeBlock::new);
        PROPERTIES.put("stockade", p -> p.strength(25.0F, 20.0F).noOcclusion().sound(SoundType.WOOD).ignitedByLava());
        FACTORIES.put("icestockade", StockadeBlock::new);
        PROPERTIES.put("icestockade", p -> p.strength(25.0F, 20.0F).noOcclusion().sound(SoundType.GLASS).friction(0.98F));
        FACTORIES.put("glowglobe", GlowGlobeBlock::new);
        PROPERTIES.put("glowglobe", p -> p.instabreak().noCollision().noOcclusion().lightLevel(s -> 14).sound(SoundType.GLASS).noLootTable()
                .pushReaction(PushReaction.DESTROY));
        FACTORIES.put("light", MagicLightBlock::new);
        PROPERTIES.put("light", p -> p.replaceable().noCollision().noLootTable().air().lightLevel(s -> 15));
        PROPERTIES.put("bloodedwool", p -> p.strength(0.8F).sound(SoundType.WOOL).ignitedByLava());
        FACTORIES.put("alluringskull", p -> new MountedHeadBlock(p, true));
        PROPERTIES.put("alluringskull", p -> p.strength(-1.0F, 1000.0F).lightLevel(s -> 7).noOcclusion().pushReaction(PushReaction.BLOCK));
        FACTORIES.put("wolfhead", p -> new MountedHeadBlock(p, false));
        PROPERTIES.put("wolfhead", p -> p.strength(1.0F).noOcclusion().pushReaction(PushReaction.DESTROY));
        FACTORIES.put("demonheart", DemonHeartBlock::new);
        PROPERTIES.put("demonheart", p -> p.strength(1.0F).lightLevel(s -> 3).noOcclusion().sound(SoundType.GRAVEL));
        FACTORIES.put("chalice", p -> new AltarDecorBlock(p, true));
        PROPERTIES.put("chalice", p -> p.strength(3.0F).noOcclusion().sound(SoundType.METAL).pushReaction(PushReaction.DESTROY));
        FACTORIES.put("candelabra", p -> new AltarDecorBlock(p, false));
        PROPERTIES.put("candelabra", p -> p.strength(2.0F).noOcclusion().lightLevel(s -> 15).sound(SoundType.METAL).pushReaction(PushReaction.DESTROY));
        FACTORIES.put("poppetshelf", com.witcheryport.block.PoppetShelfBlock::new);
        PROPERTIES.put("poppetshelf", p -> p.strength(2.5F).noOcclusion().sound(SoundType.STONE));
        FACTORIES.put("infinityegg", InfinityEggBlock::new);
        PROPERTIES.put("infinityegg", p -> p.strength(3.0F, 15.0F).lightLevel(s -> 2).noOcclusion().sound(SoundType.STONE));

        // block 5: divination
        FACTORIES.put("crystalball", com.witcheryport.block.CrystalBallBlock::new);
        PROPERTIES.put("crystalball", p -> p.strength(2.0F).noOcclusion().sound(SoundType.GLASS).pushReaction(PushReaction.DESTROY));
        FACTORIES.put("dreamcatcher", com.witcheryport.block.DreamCatcherBlock::new);
        PROPERTIES.put("dreamcatcher", p -> p.strength(1.0F).noCollision().noOcclusion().noLootTable().sound(SoundType.WOOD).pushReaction(PushReaction.DESTROY));
        for (String statue : new String[] {"decursedirected", "decurseteleport"}) {
            FACTORIES.put(statue, com.witcheryport.block.DecurseStatueBlock::new);
            PROPERTIES.put(statue, p -> p.strength(2.5F, 9999).requiresCorrectToolForDrops().noOcclusion());
        }
        FACTORIES.put("statuegoddess", com.witcheryport.block.GoddessStatueBlock::new);
        PROPERTIES.put("statuegoddess", p -> p.strength(2.5F, 1000).requiresCorrectToolForDrops().noOcclusion());

        FACTORIES.put("spiritportal", com.witcheryport.block.SpiritPortalBlock::new);
        PROPERTIES.put("spiritportal", p -> p.noCollision().noOcclusion().noLootTable().strength(-1.0F)
                .lightLevel(state -> 11).pushReaction(PushReaction.BLOCK));
        for (WitcheryFluids.Def def : WitcheryFluids.DEFS.values()) {
            FACTORIES.put(def.block(), p -> {
                FlowingFluid fluid = WitcheryFluids.SOURCES.get(def.fluid()).get();
                return switch (def.block()) {
                    case "disease" -> new com.witcheryport.block.DiseaseBlock(fluid, p);
                    case "spiritflowing", "hollowtears" -> new com.witcheryport.block.SpiritLiquidBlock(fluid, p, def.block().equals("spiritflowing"));
                    default -> new LiquidBlock(fluid, p);
                };
            });
        }

        for (String name : LegacyContent.BLOCKS) {
            Function<Properties, ? extends Block> factory = FACTORIES.getOrDefault(name, Block::new);
            boolean liquid = WitcheryFluids.DEFS.values().stream().anyMatch(d -> d.block().equals(name));
            ALL.put(name, BLOCKS.registerBlock(name, factory,
                    p -> liquid ? p.replaceable().noCollision().strength(100.0F).noLootTable().pushReaction(PushReaction.DESTROY)
                            : name.startsWith("circle") ? p.strength(0.1F).noCollision()
                            : name.equals("barrier") ? p.strength(-1.0F, 3600000.0F).noOcclusion().noLootTable().pushReaction(PushReaction.BLOCK)
                            : name.equals("witchesovenidle") ? p.strength(3.5F).noOcclusion().sound(SoundType.METAL).lightLevel(state -> state.getValue(WitchesOvenBlock.LIT) ? 13 : 0)
                            : name.equals("distilleryidle") ? p.strength(3.5F).noOcclusion().sound(SoundType.METAL).lightLevel(state -> state.getValue(DistilleryBlock.LIT) ? 6 : 0)
                            : PROPERTIES.containsKey(name) ? PROPERTIES.get(name).apply(p)
                            : p.strength(1.5F)));
        }
        for (WitchWood wood : WitchWood.values()) {
            String species = wood.getSerializedName();
            registerWoodPiece(species + "_fence", FenceBlock::new, p -> p.forceSolidOn());
            registerWoodPiece(species + "_fence_gate", p -> new FenceGateBlock(WoodType.OAK, p), p -> p.forceSolidOn());
            if (wood != WitchWood.ROWAN) {
                registerWoodPiece("witchwoodslab_" + species, SlabBlock::new, p -> p);
            }
        }
    }

    private static void registerWoodPiece(String name, Function<Properties, ? extends Block> factory,
            java.util.function.UnaryOperator<Properties> properties) {
        ALL.put(name, BLOCKS.registerBlock(name, factory,
                p -> properties.apply(p.strength(2.0F, 3.0F).sound(SoundType.WOOD).ignitedByLava())));
    }

    /** Bushes: no collision, broken at a touch, grass sounds, washed away by pistons. */
    private static Properties plant(Properties p) {
        return p.instabreak().noCollision().noOcclusion().sound(SoundType.GRASS).pushReaction(PushReaction.DESTROY);
    }

    private WitcheryBlocks() {
    }
}
