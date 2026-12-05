package com.witcheryport.block;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.MapCodec;
import com.witcheryport.block.entity.AltarBlockEntity;
import com.witcheryport.registry.WitcheryBlockEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import com.witcheryport.client.WitcheryClientEvents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;

/**
 * A six-block altar. Six connected altar blocks (each touching two or three others) form the multiblock;
 * the first block becomes its core and gathers magical power from the surrounding nature.
 */
public class AltarBlock extends BaseEntityBlock {
    public static final MapCodec<AltarBlock> CODEC = simpleCodec(AltarBlock::new);
    /** Set while the block is part of a complete altar; the joined blocks are drawn with the red textures. */
    public static final net.minecraft.world.level.block.state.properties.BooleanProperty JOINED = net.minecraft.world.level.block.state.properties.BooleanProperty.create("joined");

    public AltarBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH).setValue(JOINED, false));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(HorizontalDirectionalBlock.FACING, JOINED);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new AltarBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() ? null : createTickerHelper(type, WitcheryBlockEntities.ALTAR.get(), AltarBlockEntity::serverTick);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!level.isClientSide() && !oldState.is(this)) {
            // the block entity does not exist yet during onPlace; rebuild on the next tick (also covers commands and pistons)
            level.scheduleTick(pos, this, 1);
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        updateMultiblock(level, pos, null);
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        updateMultiblock(level, pos, pos);
        super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.getBlockEntity(pos) instanceof AltarBlockEntity altar && altar.isValid()) {
            if (level.isClientSide()) {
                WitcheryClientEvents.openAltar(pos);
            } else {
                AltarBlockEntity core = altar.getCoreEntity();
                if (core != null) {
                    core.updateArtefacts();
                    core.updatePower(true);
                }
            }
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    /**
     * Rebuilds the multiblock around {@code origin}. A complete altar is six connected blocks, each with two or
     * three altar neighbours. {@code exclude} is a block being removed and no longer counts.
     */
    private void updateMultiblock(Level level, BlockPos origin, @Nullable BlockPos exclude) {
        if (level.isClientSide()) {
            return;
        }
        List<BlockPos> visited = new ArrayList<>();
        List<BlockPos> toVisit = new ArrayList<>();
        toVisit.add(origin);
        boolean valid = true;

        while (!toVisit.isEmpty()) {
            BlockPos pos = toVisit.remove(0);
            boolean removed = pos.equals(exclude);
            int neighbours = 0;
            for (Direction dir : Direction.Plane.HORIZONTAL) {
                BlockPos next = pos.relative(dir);
                if (level.getBlockState(next).is(this)) {
                    if (!visited.contains(next) && !toVisit.contains(next)) {
                        toVisit.add(next);
                    }
                    neighbours++;
                }
            }
            if (removed) {
                // the removed block only seeds the search from its neighbours
                continue;
            }
            if (neighbours < 2 || neighbours > 3) {
                valid = false;
            }
            visited.add(pos);
        }

        BlockPos core = valid && visited.size() == AltarBlockEntity.ELEMENTS_IN_COMPLETE_ALTAR ? visited.get(0) : null;
        for (BlockPos pos : visited) {
            if (level.getBlockEntity(pos) instanceof AltarBlockEntity altar) {
                altar.setCore(core);
            }
        }
        if (exclude != null && level.getBlockEntity(exclude) instanceof AltarBlockEntity removed) {
            removed.setCore(null);
        }
    }
}
