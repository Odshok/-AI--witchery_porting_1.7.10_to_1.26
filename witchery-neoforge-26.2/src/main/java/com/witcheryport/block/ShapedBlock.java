package com.witcheryport.block;

import java.util.function.Function;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A block drawn by a legacy tile-entity model that now is a plain block model: it keeps the legacy bounding box
 * (setBlockBounds) as its outline and collision, until the block gets its own behaviour class.
 */
public class ShapedBlock extends Block {
    public static final MapCodec<ShapedBlock> CODEC = simpleCodec(p -> new ShapedBlock(p, Block.box(0, 0, 0, 16, 16, 16)));

    private final VoxelShape shape;

    public ShapedBlock(Properties properties, VoxelShape shape) {
        super(properties);
        this.shape = shape;
    }

    /** Factory for the block registry, the box in block pixels (legacy bounds x 16). */
    public static Function<Properties, Block> shaped(double x1, double y1, double z1, double x2, double y2, double z2) {
        VoxelShape shape = Block.box(x1, y1, z1, x2, y2, z2);
        return p -> new ShapedBlock(p, shape);
    }

    /** The same for a block with a horizontal facing (the box is symmetric, so it is not turned). */
    public static Function<Properties, Block> shapedFacing(double x1, double y1, double z1, double x2, double y2, double z2) {
        VoxelShape shape = Block.box(x1, y1, z1, x2, y2, z2);
        return p -> new Facing(p, shape);
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shape;
    }

    public static class Facing extends FacingBlock {
        public static final MapCodec<FacingBlock> CODEC = simpleCodec(p -> new Facing(p, Block.box(0, 0, 0, 16, 16, 16)));

        private final VoxelShape shape;

        public Facing(Properties properties, VoxelShape shape) {
            super(properties);
            this.shape = shape;
        }

        @Override
        protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
            return CODEC;
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return shape;
        }
    }
}
