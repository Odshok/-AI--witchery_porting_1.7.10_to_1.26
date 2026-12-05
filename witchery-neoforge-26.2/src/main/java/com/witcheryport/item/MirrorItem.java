package com.witcheryport.item;

import java.util.Map;

import org.jspecify.annotations.Nullable;

import com.witcheryport.block.MirrorBlock;
import com.witcheryport.registry.WitcheryBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;

/** The clicked wall face anchors the upper half, the second half hangs below it. */
public final class MirrorItem extends BlockItem {
    public MirrorItem(Item.Properties properties) {
        super(WitcheryBlocks.ALL.get("mirrorblock").get(), properties.stacksTo(1));
    }

    @Override
    public @Nullable BlockPlaceContext updatePlacementContext(BlockPlaceContext context) {
        Direction face = context.getClickedFace();
        BlockPos upper = context.getClickedPos();
        BlockPos lower = upper.below();
        if (!face.getAxis().isHorizontal() || !context.getLevel().isEmptyBlock(upper) || !context.getLevel().isEmptyBlock(lower)) {
            return null;
        }
        // BlockPlaceContext.at offsets again if its clicked position cannot be replaced.
        return BlockPlaceContext.at(context, lower, face);
    }

    @Override
    protected @Nullable BlockState getPlacementState(BlockPlaceContext context) {
        Level level = context.getLevel();
        BlockPos lower = context.getClickedPos();
        BlockPos upper = lower.above();
        Player player = context.getPlayer();
        Direction face = context.getClickedFace();
        if (level.isOutsideBuildHeight(lower) || level.isOutsideBuildHeight(upper)
                || !level.getWorldBorder().isWithinBounds(lower) || !level.getWorldBorder().isWithinBounds(upper)
                || !level.isEmptyBlock(lower) || !level.isEmptyBlock(upper)) return null;
        if (player != null && (!level.mayInteract(player, lower) || !level.mayInteract(player, upper)
                || !player.mayUseItemAt(lower, face, context.getItemInHand())
                || !player.mayUseItemAt(upper, face, context.getItemInHand()))) return null;

        BlockState state = getBlock().defaultBlockState().setValue(MirrorBlock.FACING, face)
                .setValue(MirrorBlock.PART, MirrorBlock.Part.LOWER);
        CollisionContext collision = player == null ? CollisionContext.empty() : CollisionContext.of(player);
        return canPlace(context, state) && level.isUnobstructed(state, upper, collision) ? state : null;
    }

    @Override
    public void registerBlocks(Map<Block, Item> map, Item item) {
        // Retain the block items stored in older saves. Placed halves pick this item through MirrorBlock.
    }
}
