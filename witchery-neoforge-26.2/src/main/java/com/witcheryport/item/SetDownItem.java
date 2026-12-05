package com.witcheryport.item;

import java.util.Map;

import org.jspecify.annotations.Nullable;

import com.witcheryport.block.AltarDecorBlock;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * An ingredient item that can be set down as a block (legacy ItemGeneral.placeBlock): the chalice (empty or filled),
 * the candelabra and, when sneaking, the demon heart. The block keeps its own block item, so this one is not
 * registered as the item of the block.
 */
public class SetDownItem extends BlockItem {
    private final boolean filled;
    private final boolean sneaking;

    public SetDownItem(Block block, boolean filled, boolean sneaking, Item.Properties properties) {
        super(block, properties);
        this.filled = filled;
        this.sneaking = sneaking;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (sneaking && (context.getPlayer() == null || !context.getPlayer().isShiftKeyDown())) {
            return InteractionResult.PASS;
        }
        return super.useOn(context);
    }

    @Override
    protected @Nullable BlockState getPlacementState(BlockPlaceContext context) {
        BlockState placed = super.getPlacementState(context);
        return placed != null && placed.hasProperty(AltarDecorBlock.FILLED) ? placed.setValue(AltarDecorBlock.FILLED, filled) : placed;
    }

    @Override
    public void registerBlocks(Map<Block, Item> map, Item item) {
        // the block already has an item of its own
    }
}
