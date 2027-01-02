package com.witcheryport.worldgen;

import com.witcheryport.Witchery;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class WitcheryStructures {
    private static final DeferredRegister<StructureType<?>> TYPES =
            DeferredRegister.create(Registries.STRUCTURE_TYPE, Witchery.MODID);
    private static final DeferredRegister<StructurePieceType> PIECES =
            DeferredRegister.create(Registries.STRUCTURE_PIECE, Witchery.MODID);
    private static final DeferredRegister<StructurePlacementType<?>> PLACEMENTS =
            DeferredRegister.create(Registries.STRUCTURE_PLACEMENT, Witchery.MODID);

    public static final DeferredHolder<StructureType<?>, StructureType<WickerStructure>> WICKER =
            TYPES.register("wicker_man", () -> () -> WickerStructure.CODEC);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> WICKER_PIECE =
            PIECES.register("wicker_man", () -> (StructurePieceType.ContextlessType) WickerStructure.Piece::new);
    public static final DeferredHolder<StructureType<?>, StructureType<WitchBuildingStructure>> WITCH_BUILDING =
            TYPES.register("witch_building", () -> () -> WitchBuildingStructure.CODEC);
    public static final DeferredHolder<StructurePieceType, StructurePieceType> WITCH_BUILDING_PIECE =
            PIECES.register("witch_building", () -> (StructurePieceType.ContextlessType) WitchBuildingStructure.Piece::new);

    public static final DeferredHolder<StructurePlacementType<?>, StructurePlacementType<IndependentPlacement>> INDEPENDENT_PLACEMENT =
            PLACEMENTS.register("independent_grid", () -> () -> IndependentPlacement.CODEC);

    public static final DeferredHolder<StructurePieceType, StructurePieceType> WALL_GENERATOR_PIECE =
            PIECES.register("wallgen", () -> (StructurePieceType.ContextlessType) VillageWallSelection.Piece::new);

    private static final DeferredRegister<net.minecraft.world.level.levelgen.feature.Feature<?>> FEATURES =
            DeferredRegister.create(Registries.FEATURE, Witchery.MODID);

    static final DeferredHolder<net.minecraft.world.level.levelgen.feature.Feature<?>, CottonFeature> COTTON =
            FEATURES.register("spirit_cotton", CottonFeature::new);

    private WitcheryStructures() {}

    public static void register(IEventBus bus) {
        TYPES.register(bus);
        FEATURES.register(bus);
        PIECES.register(bus);
        PLACEMENTS.register(bus);
        BookshopLoot.register(bus);
    }
}
