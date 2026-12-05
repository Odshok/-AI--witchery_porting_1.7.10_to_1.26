package com.witcheryport.block;

import com.witcheryport.registry.WitcheryBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LilyPadBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/**
 * The lily pads a brew spreads over water (legacy BlockWitchLilyPad): a pad with growth left puts a pad with one less
 * on a free water block next to it every second, so a pad of growth 3 grows into a little raft. Breaking one gives a
 * lily pad one time in four.
 */
public class BrewLilyPadBlock extends LilyPadBlock {
    public static final IntegerProperty GROWTH = IntegerProperty.create("growth", 0, 3);
    /** Legacy DIRECTIONS: the diagonals are listed twice so they come up as often as the sides. */
    private static final int[][] DIRECTIONS = {{-1, -1}, {-1, -1}, {-1, 0}, {-1, 1}, {-1, 1}, {0, -1}, {0, 1}, {1, -1}, {1, -1}, {1, 0}, {1, 1}, {1, 1}};

    public BrewLilyPadBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(GROWTH, 0));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(GROWTH);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (state.getValue(GROWTH) > 0) {
            level.scheduleTick(pos, this, 20);
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        int growth = state.getValue(GROWTH);
        if (growth <= 0) {
            return;
        }
        int[] d = DIRECTIONS[random.nextInt(DIRECTIONS.length)];
        BlockPos next = pos.offset(d[0], 0, d[1]);
        if (level.isEmptyBlock(next) && canSurvive(defaultBlockState(), level, next)) {
            if (random.nextInt(growth) == 0) {
                state = state.setValue(GROWTH, growth - 1);
                level.setBlock(pos, state, Block.UPDATE_ALL);
            }
            level.setBlock(next, defaultBlockState().setValue(GROWTH, growth - 1), Block.UPDATE_ALL);
        }
        if (state.getValue(GROWTH) > 0) {
            level.scheduleTick(pos, this, 20);
        }
    }

    @Override
    protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
        return new ItemStack(Items.LILY_PAD);
    }

    /** A pad with this much growth left, for the brews that lay them (block 3). */
    public static BlockState withGrowth(int growth) {
        return WitcheryBlocks.ALL.get("lilypad").get().defaultBlockState().setValue(GROWTH, growth);
    }
}
