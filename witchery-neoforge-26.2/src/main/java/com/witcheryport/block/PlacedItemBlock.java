package com.witcheryport.block;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.MapCodec;
import com.witcheryport.block.entity.PlacedItemBlockEntity;
import com.witcheryport.registry.WitcheryBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A flat item lying on a solid block. Used for the arthana, mystic branch and pentacle on an altar. */
public class PlacedItemBlock extends BaseEntityBlock {
    public static final MapCodec<PlacedItemBlock> CODEC = simpleCodec(PlacedItemBlock::new);
    private static final VoxelShape SHAPE = Block.box(3.2, 0.0, 3.2, 12.8, 0.8, 12.8);

    public PlacedItemBlock(Properties properties) {
        // the block model is invisible, so its own break particles would be specks of the placeholder texture;
        // breaking shows particles of the laid item instead (playerWillDestroy)
        super(properties.noTerrainParticles());
        registerDefaultState(stateDefinition.any().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH));
    }

    /** Lays {@code stack} (one item) at {@code pos}, facing away from the player. */
    public static void place(ItemStack stack, @Nullable Player player, Level level, BlockPos pos) {
        Direction facing = player != null ? player.getDirection().getOpposite() : Direction.NORTH;
        level.setBlock(pos, WitcheryBlocks.ALL.get("placeditem").get().defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING, facing), 3);
        if (level.getBlockEntity(pos) instanceof PlacedItemBlockEntity placed) {
            placed.setStack(stack.copyWithCount(1));
        }
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(HorizontalDirectionalBlock.FACING);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        // the laid item is drawn entirely by PlacedItemRenderer; the placeholder block model only caused z-fighting
        return RenderShape.INVISIBLE;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return net.minecraft.world.phys.shapes.Shapes.empty();
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        BlockPos below = pos.below();
        return level.getBlockState(below).isFaceSturdy(level, below, Direction.UP);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, @Nullable Orientation orientation, boolean movedByPiston) {
        if (!level.isClientSide() && !canSurvive(state, level, pos)) {
            dropStack(level, pos);
            level.removeBlock(pos, false);
        }
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide() && !player.isCreative()) {
            dropStack(level, pos);
        }
        if (level instanceof ServerLevel serverLevel && level.getBlockEntity(pos) instanceof PlacedItemBlockEntity laid && !laid.getStack().isEmpty()) {
            serverLevel.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, laid.getStack().getItem()),
                    pos.getX() + 0.5, pos.getY() + 0.1, pos.getZ() + 0.5, 16, 0.2, 0.05, 0.2, 0.05);
        }
        if (level.getBlockEntity(pos) instanceof PlacedItemBlockEntity placed) {
            placed.setStack(ItemStack.EMPTY);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override
    protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
        if (level.getBlockEntity(pos) instanceof PlacedItemBlockEntity placed && !placed.getStack().isEmpty()) {
            return placed.getStack().copy();
        }
        return ItemStack.EMPTY;
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new PlacedItemBlockEntity(pos, state);
    }

    private static void dropStack(Level level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof PlacedItemBlockEntity placed && !placed.getStack().isEmpty()) {
            Block.popResource(level, pos, placed.getStack().copy());
        }
    }
}
