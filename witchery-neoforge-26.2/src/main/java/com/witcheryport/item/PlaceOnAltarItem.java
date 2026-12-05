package com.witcheryport.item;

import com.witcheryport.block.PlacedItemBlock;
import com.witcheryport.registry.WitcheryBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/** An item that can be laid on top of an altar (arthana, mystic branch, kobolddite pentacle). */
public class PlaceOnAltarItem extends Item {
    public PlaceOnAltarItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos clicked = context.getClickedPos();
        BlockPos above = clicked.above();
        if (context.getClickedFace() == Direction.UP
                && level.getBlockState(clicked).is(WitcheryBlocks.ALL.get("altar").get())
                && level.isInWorldBounds(above)
                && level.getBlockState(above).isAir()) {
            if (!level.isClientSide()) {
                PlacedItemBlock.place(context.getItemInHand(), context.getPlayer(), level, above);
                context.getItemInHand().shrink(1);
            }
            return InteractionResult.SUCCESS;
        }
        return super.useOn(context);
    }
}
