package com.witcheryport.block;

import com.witcheryport.block.entity.StatueBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import org.jspecify.annotations.Nullable;

public abstract class OwnedStatueBlock extends FacingBlock implements EntityBlock {
    protected OwnedStatueBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new StatueBlockEntity(pos, state);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity by, ItemStack stack) {
        if (level instanceof ServerLevel && by instanceof Player player
                && level.getBlockEntity(pos) instanceof StatueBlockEntity statue) {
            statue.placedBy(player);
        }
    }

    @Override
    protected void attack(BlockState state, Level level, BlockPos pos, Player player) {
        if (level instanceof ServerLevel server && player.isShiftKeyDown()
                && level.getBlockEntity(pos) instanceof StatueBlockEntity statue && statue.isOwner(player)) {
            takeColumn(server, pos);
        }
    }

    // Creative breaking skips attack on the server. Use the normal authorized removal path.
    @Override
    public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player,
            ItemStack tool, boolean willHarvest, FluidState fluid) {
        if (level instanceof ServerLevel server && player.getAbilities().instabuild) {
            return takeColumn(server, pos);
        }
        return super.onDestroyedByPlayer(state, level, pos, player, tool, willHarvest, fluid);
    }

    private boolean takeColumn(ServerLevel level, BlockPos start) {
        // Only the clicked statue determines ownership, even in a mixed-owner column.
        BlockPos pos = start;
        while (pos.getY() <= level.getMaxY() && level.getBlockState(pos).is(this) && level.removeBlock(pos, false)) {
            level.addFreshEntity(new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                    new ItemStack(this)));
            pos = pos.above();
        }
        return !pos.equals(start);
    }
}
