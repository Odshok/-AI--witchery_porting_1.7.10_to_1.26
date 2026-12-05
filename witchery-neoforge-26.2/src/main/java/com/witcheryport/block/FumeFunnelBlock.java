package com.witcheryport.block;

import com.mojang.serialization.MapCodec;
import com.witcheryport.registry.WitcheryBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/**
 * Fume funnel (plain or filtered) of the witches' oven. The legacy tile renderer (ModelFumeFunnel) drew a chimney when
 * an oven stood below, otherwise the wide body (plus the filter of the filtered funnel), and a pipe towards each oven
 * on its left or right; here those are block state flags read by the multipart model.
 */
public class FumeFunnelBlock extends FacingBlock {
    public static final MapCodec<FacingBlock> CODEC = simpleCodec(FumeFunnelBlock::new);
    public static final BooleanProperty LEFT = BooleanProperty.create("left");
    public static final BooleanProperty RIGHT = BooleanProperty.create("right");
    public static final BooleanProperty ON_OVEN = BooleanProperty.create("on_oven");

    public FumeFunnelBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(LEFT, false).setValue(RIGHT, false).setValue(ON_OVEN, false));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(LEFT, RIGHT, ON_OVEN);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return connect(super.getStateForPlacement(context), context.getLevel(), context.getClickedPos());
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction,
            BlockPos neighbourPos, BlockState neighbourState, RandomSource random) {
        return connect(state, level, pos);
    }

    /** Legacy renderLeft/RightGubbinsIfConnected: left is clockwise of the facing (east of a north-facing funnel). */
    private static BlockState connect(BlockState state, BlockGetter level, BlockPos pos) {
        Direction facing = state.getValue(FACING);
        return state.setValue(LEFT, isOven(level.getBlockState(pos.relative(facing.getClockWise()))))
                .setValue(RIGHT, isOven(level.getBlockState(pos.relative(facing.getCounterClockWise()))))
                .setValue(ON_OVEN, isOven(level.getBlockState(pos.below())));
    }

    private static boolean isOven(BlockState state) {
        return state.is(WitcheryBlocks.ALL.get("witchesovenidle").get());
    }
}
