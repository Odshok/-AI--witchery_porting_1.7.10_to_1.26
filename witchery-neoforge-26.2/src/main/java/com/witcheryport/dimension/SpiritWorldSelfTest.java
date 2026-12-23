package com.witcheryport.dimension;

import com.witcheryport.registry.WitcheryDimensions;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.Heightmap;

public final class SpiritWorldSelfTest {
    private SpiritWorldSelfTest() {}

    public static int run(CommandSourceStack source) {
        ServerLevel overworld = source.getServer().overworld();
        ServerLevel spirit = source.getServer().getLevel(WitcheryDimensions.SPIRIT_WORLD);
        if (spirit == null || spirit == overworld) return fail(source, "missing independent dimension");
        DimensionType type = spirit.dimensionType();
        if (spirit.getSeed() != overworld.getSeed() || type.coordinateScale() != 1.0
                || spirit.getMinY() != overworld.getMinY() || spirit.getHeight() != overworld.getHeight()) {
            return fail(source, "seed, scale or build limits");
        }
        var attributes = spirit.environmentAttributes();
        BlockPos sample = new BlockPos(100, 50, 0);
        var bed = attributes.getValue(EnvironmentAttributes.BED_RULE, sample);
        if (bed.canSetSpawn(spirit) || bed.canSleep(spirit) || bed.explodes()
                || attributes.getValue(EnvironmentAttributes.RESPAWN_ANCHOR_WORKS, sample)) {
            return fail(source, "respawn rules");
        }
        int sky = Nightmares.sky(spirit);
        if (!type.hasSkyLight() || type.hasCeiling() || type.skybox() != DimensionType.Skybox.OVERWORLD
                || attributes.getValue(EnvironmentAttributes.SUN_ANGLE, sample) != (sky == 0 ? 0f : 180f)
                || attributes.getValue(EnvironmentAttributes.STAR_BRIGHTNESS, sample) != 0f
                || attributes.getValue(EnvironmentAttributes.FOG_COLOR, sample) != (sky == 0 ? 0xffcc3399 : sky == 1 ? 0xff000f00 : 0xff0f0000)) {
            return fail(source, "dream sky or fog");
        }
        // Compare unmodified terrain, even when players have built at these coordinates.
        for (BlockPos pos : new BlockPos[]{sample, new BlockPos(-713, 70, 901), new BlockPos(2391, 64, -515)}) {
            if (surface(overworld, pos) != surface(spirit, pos)
                    || !overworld.getUncachedNoiseBiome(pos.getX() >> 2, pos.getY() >> 2, pos.getZ() >> 2)
                    .equals(spirit.getUncachedNoiseBiome(pos.getX() >> 2, pos.getY() >> 2, pos.getZ() >> 2))) {
                return fail(source, "terrain or biome at " + pos);
            }
        }
        source.sendSuccess(() -> Component.literal("Spirit World self-test passed"), true);
        return 1;
    }

    private static int surface(ServerLevel level, BlockPos pos) {
        var chunks = level.getChunkSource();
        return chunks.getGenerator().getBaseHeight(pos.getX(), pos.getZ(), Heightmap.Types.WORLD_SURFACE_WG,
                level, chunks.randomState());
    }

    private static int fail(CommandSourceStack source, String reason) {
        source.sendFailure(Component.literal("Spirit World self-test failed: " + reason));
        return 0;
    }
}
