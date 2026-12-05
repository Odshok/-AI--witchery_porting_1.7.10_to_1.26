package com.witcheryport.block;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

public class WoodTypedLog extends RotatedPillarBlock {
    public WoodTypedLog(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(WoodTypedBlock.WOOD_TYPE, WitchWood.ROWAN));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(WoodTypedBlock.WOOD_TYPE);
    }

    /** Pick block (middle click) gives the item of this wood, not the rowan base item. */
    @Override
    protected net.minecraft.world.item.ItemStack getCloneItemStack(net.minecraft.world.level.LevelReader level, net.minecraft.core.BlockPos pos,
            BlockState state, boolean includeData) {
        return WoodTypedBlock.cloneStack(state, super.getCloneItemStack(level, pos, state, includeData));
    }
}
