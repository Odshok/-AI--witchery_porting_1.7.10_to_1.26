package com.witcheryport.block;

import com.mojang.serialization.MapCodec;
import com.witcheryport.block.entity.LeechChestBlockEntity;
import com.witcheryport.registry.WitcheryBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.context.UseOnContext;
import com.witcheryport.item.TaglockKitItem;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class LeechChestBlock extends FacingBlock implements EntityBlock {
    public static final MapCodec<LeechChestBlock> CODEC = simpleCodec(LeechChestBlock::new);
    private static final VoxelShape SHAPE = Block.box(1,0,1,15,14,15);

    public LeechChestBlock(Properties properties) { super(properties); }
    @Override protected MapCodec<LeechChestBlock> codec() { return CODEC; }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) { return SHAPE; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new LeechChestBlockEntity(pos,state); }

    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (type != WitcheryBlockEntities.LEECH_CHEST.get()) return null;
        return (world, pos, blockState, entity) -> LeechChestBlockEntity.tick(world, pos, blockState, (LeechChestBlockEntity) entity);
    }

    @Override protected boolean triggerEvent(BlockState state, Level level, BlockPos pos, int event, int value) {
        return level.getBlockEntity(pos) instanceof LeechChestBlockEntity chest && chest.triggerEvent(event,value);
    }

    @Override protected boolean isSignalSource(BlockState state) { return true; }

    @Override protected int ownSignal(BlockState state, BlockGetter level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof LeechChestBlockEntity chest ? Mth.clamp(chest.openCount(),0,15) : 0;
    }

    @Override protected int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return direction == Direction.UP ? state.getSignal(level,pos,direction) : 0;
    }

    @Override protected boolean hasAnalogOutputSignal(BlockState state) { return true; }

    @Override protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos, Direction direction) {
        return AbstractContainerMenu.getRedstoneSignalFromContainer(
                getMenuProvider(state,level,pos) instanceof LeechChestBlockEntity chest ? chest : null);
    }

    @Override protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        level.updateNeighborsAt(pos.below(),this);
    }

    @Override protected MenuProvider getMenuProvider(BlockState state, Level level, BlockPos pos) {
        if (blocked(level,pos)) return null;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos neighbor = pos.relative(side);
            if (level.hasChunkAt(neighbor) && level.getBlockState(neighbor).is(this) && blocked(level,neighbor)) return null;
        }
        return level.getBlockEntity(pos) instanceof LeechChestBlockEntity chest ? chest : null;
    }

    private static boolean blocked(Level level, BlockPos pos) {
        BlockPos above = pos.above();
        return level.getBlockState(above).isFaceSturdy(level,above,Direction.DOWN)
                || !level.getEntitiesOfClass(Cat.class,new AABB(above),Cat::isInSittingPose).isEmpty();
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        var offhand = player.getOffhandItem();
        if (offhand.getItem() instanceof TaglockKitItem kit) {
            return kit.onItemUseFirst(offhand, new UseOnContext(player, InteractionHand.OFF_HAND, hit));
        }
        if (!level.isClientSide() && getMenuProvider(state,level,pos) instanceof LeechChestBlockEntity chest) player.openMenu(chest);
        return InteractionResult.SUCCESS;
    }
}
