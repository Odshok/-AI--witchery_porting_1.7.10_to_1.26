package com.witcheryport.worldgen;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/** One start per building, sharing the independent structure set with the wicker man. */
public final class WitchBuildingStructure extends IndependentStructure {
    public static final MapCodec<WitchBuildingStructure> CODEC = RecordCodecBuilder.mapCodec(instance ->
            instance.group(settingsCodec(instance), WitchBuilding.CODEC.fieldOf("building")
                    .forGetter(structure -> structure.building)).apply(instance, WitchBuildingStructure::new));

    private final WitchBuilding building;

    public WitchBuildingStructure(StructureSettings settings, WitchBuilding building) {
        super(settings);
        this.building = building;
    }

    @Override
    protected boolean enabled() {
        return building.enabled();
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        if (context.structureTemplateManager().get(building.template).isEmpty()) return Optional.empty();
        Rotation rotation = Rotation.values()[context.random().nextInt(Rotation.values().length)];
        return findSite(context, building.size, building.height, building.size, 4)
                .filter(site -> building.dryCorners(context, site.min())).map(site -> {
            boolean spawnResident = building.residentRoll(context.random());
            long seed = context.random().nextLong();
            return new GenerationStub(site.min().offset(building.size / 2, 0, building.size / 2),
                    builder -> builder.addPiece(new Piece(site.min(), building, rotation, site.sand(), spawnResident, seed)));
        });
    }

    @Override
    public StructureType<?> type() {
        return WitcheryStructures.WITCH_BUILDING.get();
    }

    public static final class Piece extends StructurePiece {
        final WitchBuilding building;
        final Rotation rotation;
        final boolean sand;
        final boolean spawnResident;
        private final long seed;

        Piece(BlockPos min, WitchBuilding building, Rotation rotation, boolean sand, boolean spawnResident, long seed) {
            super(WitcheryStructures.WITCH_BUILDING_PIECE.get(), 0, new BoundingBox(min.getX(), min.getY(), min.getZ(),
                    min.getX() + building.size - 1, min.getY() + building.height - 1, min.getZ() + building.size - 1));
            this.building = building;
            this.rotation = rotation;
            this.sand = sand;
            this.spawnResident = spawnResident;
            this.seed = seed;
        }

        public Piece(CompoundTag tag) {
            super(WitcheryStructures.WITCH_BUILDING_PIECE.get(), tag);
            building = WitchBuilding.valueOf(tag.getStringOr("Building", "SHACK"));
            rotation = Rotation.valueOf(tag.getStringOr("Rotation", "NONE"));
            sand = tag.getBooleanOr("Sand", false);
            spawnResident = tag.getBooleanOr("SpawnWitch", false);
            seed = tag.getLongOr("Seed", 0);
        }

        @Override
        protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
            tag.putString("Building", building.name());
            tag.putString("Rotation", rotation.name());
            tag.putBoolean("Sand", sand);
            tag.putBoolean("SpawnWitch", spawnResident);
            tag.putLong("Seed", seed);
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager manager, ChunkGenerator generator,
                                RandomSource random, BoundingBox clip, ChunkPos chunk, BlockPos reference) {
            BlockPos min = new BlockPos(boundingBox.minX(), boundingBox.minY(), boundingBox.minZ());
            building.place(level, min, rotation, sand, clip, RandomSource.create(seed), spawnResident);
        }
    }
}
