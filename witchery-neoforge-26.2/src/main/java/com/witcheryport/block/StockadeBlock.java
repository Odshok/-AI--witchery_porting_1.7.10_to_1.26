package com.witcheryport.block;

import java.util.Map;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Stockade and ice stockade (legacy BlockStockade): a palisade of sharpened stakes. Joins its neighbours and fence
 * gates like a fence; the stakes get their points unless another stockade stands on top. Whatever walks on the points
 * is hurt, and the wood is very hard to cut.
 */
public class StockadeBlock extends Block {
    public static final MapCodec<StockadeBlock> CODEC = simpleCodec(StockadeBlock::new);
    public static final BooleanProperty NORTH = BlockStateProperties.NORTH;
    public static final BooleanProperty EAST = BlockStateProperties.EAST;
    public static final BooleanProperty SOUTH = BlockStateProperties.SOUTH;
    public static final BooleanProperty WEST = BlockStateProperties.WEST;
    public static final BooleanProperty UP = BlockStateProperties.UP;
    private static final VoxelShape POST_LOW = Block.box(4.8, 0.0, 4.8, 11.2, 14.4, 11.2);
    private static final VoxelShape POST = Block.box(4.8, 0.0, 4.8, 11.2, 16.0, 11.2);
    private static final Map<Direction, VoxelShape> ARMS = Shapes.rotateHorizontal(Block.boxZ(6.4, 0.0, 16.0, 0.8, 8.0));

    public StockadeBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(NORTH, false).setValue(EAST, false).setValue(SOUTH, false).setValue(WEST, false)
                .setValue(UP, false));
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(NORTH, EAST, SOUTH, WEST, UP);
    }

    private boolean connectsTo(BlockState neighbour) {
        return neighbour.is(this) || neighbour.getBlock() instanceof FenceGateBlock;
    }

    private BlockState withConnections(BlockState state, BlockGetter level, BlockPos pos) {
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            state = state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(direction), connectsTo(level.getBlockState(pos.relative(direction))));
        }
        return state.setValue(UP, level.getBlockState(pos.above()).is(this));
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return withConnections(defaultBlockState(), context.getLevel(), context.getClickedPos());
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction,
            BlockPos neighbourPos, BlockState neighbourState, RandomSource random) {
        if (direction == Direction.UP) {
            return state.setValue(UP, neighbourState.is(this));
        }
        if (direction.getAxis().isHorizontal()) {
            return state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(direction), connectsTo(neighbourState));
        }
        return state;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        boolean joined = false;
        VoxelShape shape = Shapes.empty();
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            if (state.getValue(PipeBlock.PROPERTY_BY_DIRECTION.get(direction))) {
                shape = Shapes.or(shape, ARMS.get(direction));
                joined = true;
            }
        }
        return Shapes.or(shape, joined || state.getValue(UP) ? POST : POST_LOW);
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType type) {
        return false;
    }

    @Override
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        if (level instanceof net.minecraft.server.level.ServerLevel server && entity instanceof LivingEntity) {
            entity.hurtServer(server, level.damageSources().cactus(), 3.0F);
        }
        super.stepOn(level, pos, state, entity);
    }
}
