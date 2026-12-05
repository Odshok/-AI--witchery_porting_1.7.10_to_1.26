package com.witcheryport.block;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Somnian cotton (legacy BlockCotton): a bush of dirt and grass. TODO with the spirit world (later block): there it
 * spreads next to flowing spirit, and in a nightmare it drops disturbed cotton instead of itself.
 */
public class SomnianCottonBlock extends VegetationBlock {
    public static final MapCodec<SomnianCottonBlock> CODEC = simpleCodec(SomnianCottonBlock::new);
    private static final VoxelShape SHAPE = Block.column(12.0, 0.0, 13.0);

    public SomnianCottonBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends VegetationBlock> codec() {
        return CODEC;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }
}
