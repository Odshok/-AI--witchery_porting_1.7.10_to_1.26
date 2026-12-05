package com.witcheryport.block;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Glow globe (legacy BlockGlowGlobe): a small floating ball of light with a flickering flame, left by a symbol spell
 * (block 7). It cannot be walked into, breaks at a touch and leaves nothing behind.
 */
public class GlowGlobeBlock extends Block {
    public static final MapCodec<GlowGlobeBlock> CODEC = simpleCodec(GlowGlobeBlock::new);
    private static final VoxelShape SHAPE = Block.box(6.4, 6.4, 6.4, 9.6, 9.6, 9.6);

    public GlowGlobeBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
        return ItemStack.EMPTY;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(3) != 0) {
            level.addParticle(ParticleTypes.FLAME, pos.getX() + 0.45 + random.nextInt(3) * 0.05, pos.getY() + 0.4 + random.nextInt(4) * 0.1,
                    pos.getZ() + 0.45 + random.nextInt(3) * 0.05, 0.0, 0.0, 0.0);
        }
    }
}
