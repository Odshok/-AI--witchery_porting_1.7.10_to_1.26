package com.witcheryport.worldgen;

import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryDimensions;
import java.util.ArrayList;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;

/** Inspects actual, already generated chunks, without placing plants or requesting missing chunks. */
public final class CottonWorldgenSelfTest {
    private CottonWorldgenSelfTest() {}

    public static int run(CommandSourceStack source, int radius, boolean expected) {
        var world = source.getLevel();
        var center = ChunkPos.containing(BlockPos.containing(source.getPosition()));
        var cotton = WitcheryBlocks.ALL.get("somniancotton").get();
        var positions = new ArrayList<BlockPos>();
        for (int cx = center.x() - radius; cx <= center.x() + radius; cx++) {
            for (int cz = center.z() - radius; cz <= center.z() + radius; cz++) {
                var chunk = world.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) {
                    source.sendFailure(Component.literal("Cotton worldgen selftest needs loaded chunk " + cx + "," + cz));
                    return 0;
                }
                chunk.findBlocks(state -> state.is(cotton), (pos, state) -> positions.add(pos.immutable()));
            }
        }
        boolean valid = positions.stream().allMatch(pos -> world.dimension().equals(WitcheryDimensions.SPIRIT_WORLD)
                && CottonFeature.allowedBiome(world.getBiome(pos))
                && (world.getBlockState(pos.below()).is(Blocks.GRASS_BLOCK) || world.getBlockState(pos.below()).is(Blocks.DIRT))
                && world.getBlockState(pos).canSurvive(world, pos));
        boolean passed = valid && (!positions.isEmpty() == expected);
        String result = "Cotton worldgen selftest " + (passed ? "passed" : "FAILED") + ": " + world.dimension().identifier()
                + " " + positions.size() + " plants in " + ((radius * 2 + 1) * (radius * 2 + 1))
                + " chunks; first=" + (positions.isEmpty() ? "none" : positions.getFirst());
        if (passed) {
            Witchery.LOGGER.info(result);
            source.sendSuccess(() -> Component.literal(result), false);
            return 1;
        }
        Witchery.LOGGER.error(result);
        source.sendFailure(Component.literal(result));
        return 0;
    }
}
