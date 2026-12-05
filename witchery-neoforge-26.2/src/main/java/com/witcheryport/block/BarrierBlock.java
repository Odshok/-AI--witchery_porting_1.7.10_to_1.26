package com.witcheryport.block;

import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.MapCodec;
import com.witcheryport.block.entity.BarrierBlockEntity;
import com.witcheryport.registry.WitcheryBlockEntities;
import com.witcheryport.registry.WitcheryBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** One cell of a ritual barrier: solid to creatures (and usually players) until its countdown ends. See {@link BarrierBlockEntity}. */
public class BarrierBlock extends BaseEntityBlock {
    public static final MapCodec<BarrierBlock> CODEC = simpleCodec(BarrierBlock::new);
    private static final VoxelShape SOLID = Block.box(1.0, 1.0, 1.0, 15.0, 15.0, 15.0);

    public BarrierBlock(Properties properties) {
        super(properties);
    }

    /**
     * Fills a cell with a barrier (or renews one that is already there).
     * @param ticks lifetime without renewal
     */
    public static void place(Level level, BlockPos pos, int ticks, boolean blocksPlayers, @Nullable UUID owner, boolean alreadyBarrier) {
        if (!alreadyBarrier) {
            level.setBlock(pos, WitcheryBlocks.ALL.get("barrier").get().defaultBlockState(), 3);
        }
        if (level.getBlockEntity(pos) instanceof BarrierBlockEntity barrier) {
            barrier.setup(ticks, blocksPlayers, owner);
        }
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (context instanceof EntityCollisionContext entityContext && entityContext.getEntity() instanceof Player player
                && level.getBlockEntity(pos) instanceof BarrierBlockEntity barrier && barrier.letsPass(player)) {
            return Shapes.empty();
        }
        return SOLID;
    }

    @Override
    protected boolean skipRendering(BlockState state, BlockState adjacentState, Direction direction) {
        return adjacentState.is(this) || super.skipRendering(state, adjacentState, direction);
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BarrierBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() ? null : createTickerHelper(type, WitcheryBlockEntities.BARRIER.get(), BarrierBlockEntity::serverTick);
    }
}
