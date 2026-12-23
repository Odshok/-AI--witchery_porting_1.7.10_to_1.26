package com.witcheryport.worldgen;

import com.mojang.serialization.MapCodec;
import com.witcheryport.Config;
import java.util.List;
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

public final class WickerStructure extends IndependentStructure {
    public static final MapCodec<WickerStructure> CODEC = simpleCodec(WickerStructure::new);

    public WickerStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    protected boolean enabled() {
        return Config.GENERATE_WICKER_MEN.get();
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        if (context.structureTemplateManager().get(WickerMan.TEMPLATE).isEmpty()) return Optional.empty();
        Rotation rotation = Rotation.values()[context.random().nextInt(Rotation.values().length)];
        boolean quarterTurn = rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90;
        int width = quarterTurn ? 5 : 6;
        int depth = quarterTurn ? 6 : 5;
        return findSite(context, width, 8, depth, 4).map(site -> {
            String mob = WickerMan.chooseSpawner(Config.STRAWMAN_SPAWNER_RULES.get(), context.random());
            long seed = context.random().nextLong();
            return new GenerationStub(site.min().offset(width / 2, 0, depth / 2),
                    builder -> builder.addPiece(new Piece(site.min(), width, depth, rotation, site.sand(), mob, seed)));
        });
    }

    @Override
    public StructureType<?> type() {
        return WitcheryStructures.WICKER.get();
    }

    public static final class Piece extends StructurePiece {
        private final Rotation rotation;
        private final boolean sand;
        private final String mob;
        private final long seed;

        Piece(BlockPos min, int width, int depth, Rotation rotation, boolean sand, String mob, long seed) {
            super(WitcheryStructures.WICKER_PIECE.get(), 0, new BoundingBox(min.getX(), min.getY(), min.getZ(),
                    min.getX() + width - 1, min.getY() + 7, min.getZ() + depth - 1));
            this.rotation = rotation;
            this.sand = sand;
            this.mob = mob;
            this.seed = seed;
        }

        public Piece(CompoundTag tag) {
            super(WitcheryStructures.WICKER_PIECE.get(), tag);
            rotation = Rotation.valueOf(tag.getStringOr("Rotation", "NONE"));
            sand = tag.getBooleanOr("Sand", false);
            mob = tag.getStringOr("Mob", "minecraft:zombie");
            seed = tag.getLongOr("Seed", 0);
        }

        @Override
        protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
            tag.putString("Rotation", rotation.name());
            tag.putBoolean("Sand", sand);
            tag.putString("Mob", mob);
            tag.putLong("Seed", seed);
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager manager, ChunkGenerator generator,
                                RandomSource random, BoundingBox clip, ChunkPos chunk, BlockPos reference) {
            BlockPos min = new BlockPos(boundingBox.minX(), boundingBox.minY(), boundingBox.minZ());
            WickerMan.place(level, min, rotation, sand, clip, RandomSource.create(seed), List.of(mob));
        }
    }
}
