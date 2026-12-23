package com.witcheryport.block;

import com.mojang.serialization.MapCodec;
import com.witcheryport.block.entity.WorshipStatueBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import com.witcheryport.registry.WitcheryBlockEntities;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;

/** A statue retains the player selected by rite 90 when carried and placed again. */
public final class WorshipStatueBlock extends FacingBlock implements EntityBlock {
    // Old worlds have no block entity in the chunk packet. Keep their static model until placed again.
    public static final BooleanProperty HAS_MODEL = BooleanProperty.create("has_model");
    public static final MapCodec<WorshipStatueBlock> CODEC = simpleCodec(WorshipStatueBlock::new);

    public WorshipStatueBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(HAS_MODEL, false));
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new WorshipStatueBlockEntity(pos, state);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(HAS_MODEL);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return super.getStateForPlacement(context).setValue(HAS_MODEL, true);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide() || type != WitcheryBlockEntities.WORSHIP_STATUE.get()) return null;
        return (world, pos, blockState, tile) -> WorshipStatueBlockEntity.serverTick(world, pos, blockState, (WorshipStatueBlockEntity) tile);
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(Items.NETHER_STAR)) return InteractionResult.TRY_WITH_EMPTY_HAND;
        if (level instanceof ServerLevel server && level.getBlockEntity(pos) instanceof WorshipStatueBlockEntity tile) {
            tile.tryManualSummon(server, player, stack);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel server && level.getBlockEntity(pos) instanceof WorshipStatueBlockEntity tile) {
            tile.ritualFeedback(server, false);
        }
        return InteractionResult.PASS;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return state.getValue(HAS_MODEL) ? RenderShape.INVISIBLE : RenderShape.MODEL;
    }
}
