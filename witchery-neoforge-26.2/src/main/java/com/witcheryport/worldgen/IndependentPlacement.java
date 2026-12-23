package com.witcheryport.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.witcheryport.Config;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;

/** The legacy nonInRange grid, also usable by vanilla's locate command. */
public final class IndependentPlacement extends RandomSpreadStructurePlacement {
    public static final MapCodec<IndependentPlacement> CODEC = Codec.INT.fieldOf("salt")
            .xmap(IndependentPlacement::new, IndependentPlacement::salt);

    private IndependentPlacement(int salt) {
        super(8 + Math.clamp(Config.WORLD_GEN_FREQUENCY.get(), 1, 64), 8, RandomSpreadType.LINEAR, salt);
    }

    @Override
    public StructurePlacementType<?> type() {
        return WitcheryStructures.INDEPENDENT_PLACEMENT.get();
    }
}
