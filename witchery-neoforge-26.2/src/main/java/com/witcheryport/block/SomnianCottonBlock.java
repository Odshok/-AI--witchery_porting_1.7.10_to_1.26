package com.witcheryport.block;

import com.mojang.serialization.MapCodec;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryDimensions;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Somnian cotton (legacy BlockCotton). Only a spirit source beside the roots enables spreading.
 */
public class SomnianCottonBlock extends VegetationBlock {
    public static final MapCodec<SomnianCottonBlock> CODEC = simpleCodec(SomnianCottonBlock::new);
    private static final VoxelShape SHAPE = Block.column(12.0, 0.0, 13.0);

    public SomnianCottonBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.dimension() != WitcheryDimensions.SPIRIT_WORLD || random.nextInt(6) != 0) return;
        Block spirit = WitcheryBlocks.ALL.get("spiritflowing").get();
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockState neighbor = level.getBlockState(pos.below().relative(side));
            if (neighbor.is(spirit) && neighbor.getFluidState().isSource()) {
                SpreadingPlantBlock.spread(level, pos, random, this, to -> {
                    BlockState soil = level.getBlockState(to.below());
                    return (soil.is(Blocks.DIRT) || soil.is(Blocks.GRASS_BLOCK)) && state.canSurvive(level, to);
                });
                return;
            }
        }
    }

    @Override
    protected java.util.List<net.minecraft.world.item.ItemStack> getDrops(BlockState state,
            net.minecraft.world.level.storage.loot.LootParams.Builder params) {
        if (com.witcheryport.dimension.Nightmares.sky(params.getLevel()) != 0) {
            return java.util.List.of(new net.minecraft.world.item.ItemStack(
                    com.witcheryport.registry.WitcheryItems.ALL.get("ingredient_disturbedcotton").get()));
        }
        return super.getDrops(state, params);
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
