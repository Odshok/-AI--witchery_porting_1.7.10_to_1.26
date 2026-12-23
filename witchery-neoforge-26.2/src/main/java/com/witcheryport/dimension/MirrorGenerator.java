package com.witcheryport.dimension;

import com.mojang.serialization.MapCodec;
import com.witcheryport.Config;
import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class MirrorGenerator extends FlatLevelSource {
    public static final MapCodec<MirrorGenerator> CODEC = FlatLevelGeneratorSettings.CODEC.fieldOf("settings")
            .xmap(MirrorGenerator::new, MirrorGenerator::settings);
    public static final DeferredRegister<MapCodec<? extends ChunkGenerator>> GENERATORS =
            DeferredRegister.create(Registries.CHUNK_GENERATOR, Witchery.MODID);

    static {
        GENERATORS.register("mirror", () -> CODEC);
    }

    public MirrorGenerator(FlatLevelGeneratorSettings settings) {
        super(settings);
    }

    @Override
    protected MapCodec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    static int roomLevels() {
        return Config.SHRINK_MIRROR_WORLD.get() ? 8 : 15;
    }

    static BlockPos entryInSection(BlockPos pos) {
        return new BlockPos((pos.getX() & ~15) + 4, (pos.getY() & ~15) + 8, (pos.getZ() & ~15) + 8);
    }

    @Override
    public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structures) {
        var wall = WitcheryBlocks.ALL.get("mirrorwall").get().defaultBlockState();
        int maxY = Config.SHRINK_MIRROR_WORLD.get() ? 128 : 255;
        var bounds = chunk.getPos();
        var pos = new BlockPos.MutableBlockPos();
        for (int y = 0; y < maxY; y++) {
            for (int x = 0; x < 16; x++) {
                for (int z = 0; z < 16; z++) {
                    if (x >= 4 && x <= 12 && z >= 4 && z <= 12 && (y & 15) >= 6 && (y & 15) <= 14) continue;
                    level.setBlock(pos.set(bounds.getMinBlockX() + x, y, bounds.getMinBlockZ() + z), wall, Block.UPDATE_CLIENTS);
                }
            }
        }
    }
}
