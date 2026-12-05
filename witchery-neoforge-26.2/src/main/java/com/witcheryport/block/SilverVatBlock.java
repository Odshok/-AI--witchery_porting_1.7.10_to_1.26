package com.witcheryport.block;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.MapCodec;
import com.witcheryport.block.entity.SilverVatBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Catches silver dust when the gold output of a machine beside the vat grows. */
public final class SilverVatBlock extends BaseEntityBlock {
    private static final MapCodec<SilverVatBlock> CODEC = simpleCodec(SilverVatBlock::new);
    public static final IntegerProperty DUST_PILES = IntegerProperty.create("dust_piles", 0, 8);
    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 10.24, 16);

    public SilverVatBlock(Properties properties) {
        super(properties);
        BlockState state = stateDefinition.any().setValue(DUST_PILES, 0);
        for (Direction side : Direction.Plane.HORIZONTAL) {
            state = state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side), false);
        }
        registerDefaultState(state);
    }

    @Override
    protected MapCodec<SilverVatBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        for (Direction side : Direction.Plane.HORIZONTAL) builder.add(PipeBlock.PROPERTY_BY_DIRECTION.get(side));
        builder.add(DUST_PILES);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SilverVatBlockEntity(pos, state);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return connect(defaultBlockState(), context.getLevel(), context.getClickedPos());
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
            Direction direction, BlockPos neighbor, BlockState neighborState, RandomSource random) {
        return direction.getAxis().isHorizontal()
                ? state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(direction), neighborState.hasBlockEntity()) : state;
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!oldState.is(this) && level instanceof ServerLevel server) server.scheduleTick(pos, this, 1);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.getBlockEntity(pos) instanceof SilverVatBlockEntity vat) {
            vat.captureInitialOutputs(level);
            level.setBlock(pos, connect(state, level, pos), Block.UPDATE_CLIENTS);
        }
    }

    private static BlockState connect(BlockState state, Level level, BlockPos pos) {
        for (Direction side : Direction.Plane.HORIZONTAL) {
            state = state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(side), level.getBlockState(pos.relative(side)).hasBlockEntity());
        }
        return state;
    }

    /** NeoForge forwards neighboring inventories' output changes here, including when a furnace finishes an ingot. */
    @Override
    public void onNeighborChange(BlockState state, LevelReader level, BlockPos pos, BlockPos neighbor) {
        if (level instanceof ServerLevel server && level.getBlockEntity(pos) instanceof SilverVatBlockEntity vat) {
            for (Direction side : Direction.Plane.HORIZONTAL) {
                if (pos.relative(side).equals(neighbor)) {
                    vat.observeOutput(server, side);
                    return;
                }
            }
        }
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        return useWithoutItem(state, level, pos, player, hit);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel server && level.getBlockEntity(pos) instanceof SilverVatBlockEntity vat && !vat.isEmpty()) {
            ItemStack dust = vat.removeItem(0, vat.getItem(0).getCount());
            ItemEntity drop = new ItemEntity(server, player.getX(), player.getY() + 1, player.getZ(), dust, 0, 0, 0);
            drop.setNoPickUpDelay();
            if (!server.addFreshEntity(drop)) vat.setItem(0, dust);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos, Direction direction) {
        return AbstractContainerMenu.getRedstoneSignalFromBlockEntity(level.getBlockEntity(pos));
    }
}
