package com.witcheryport.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Spanish moss (legacy BlockSpanishMoss): a vine that grows twice as fast and burns very well, but cannot be climbed
 * (it is not in {@code #minecraft:climbable}). The client tints it with the foliage colour.
 */
public class SpanishMossBlock extends VineBlock {
    public SpanishMossBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        super.randomTick(state, level, pos, random);
        // the first growth may have changed or removed this block
        BlockState now = level.getBlockState(pos);
        if (now.is(this)) {
            super.randomTick(now, level, pos, random);
        }
    }

    @Override
    public int getFlammability(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return 100;
    }

    @Override
    public int getFireSpreadSpeed(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return 15;
    }
}
