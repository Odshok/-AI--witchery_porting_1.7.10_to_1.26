package com.witcheryport.block;

import com.mojang.serialization.MapCodec;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Chalice and candelabra (legacy BlockChalice, BlockCandelabra): altar decorations set down from their ingredient items.
 * They need a solid block under them and drop the item back. A filled chalice glimmers red and gives an altar under it
 * more power than an empty one; the candelabra burns with five flames.
 */
public class AltarDecorBlock extends Block {
    public static final MapCodec<AltarDecorBlock> CODEC = simpleCodec(p -> new AltarDecorBlock(p, false));
    public static final BooleanProperty FILLED = BooleanProperty.create("filled");
    private static final VoxelShape CHALICE = Block.box(4.8, 0.0, 5.92, 10.08, 7.36, 11.12);
    private static final VoxelShape CANDELABRA = Block.box(1.6, 0.0, 1.6, 14.4, 16.0, 14.4);
    private static final DustParticleOptions BLOOD = new DustParticleOptions(0xFF0000, 1.0F);

    private final boolean chalice;

    public AltarDecorBlock(Properties properties, boolean chalice) {
        super(properties);
        this.chalice = chalice;
        registerDefaultState(stateDefinition.any().setValue(FILLED, false));
    }

    @Override
    protected MapCodec<? extends Block> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        // only the chalice fills; the property is added for every instance, so the candelabra just never sets it
        builder.add(FILLED);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return chalice ? CHALICE : CANDELABRA;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        BlockPos below = pos.below();
        return level.getBlockState(below).isFaceSturdy(level, below, Direction.UP);
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction,
            BlockPos neighbourPos, BlockState neighbourState, RandomSource random) {
        return direction == Direction.DOWN && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState() : state;
    }

    /** The ingredient item this block is set down from and drops. */
    public static ItemStack itemOf(BlockState state) {
        String name = state.getBlock() instanceof AltarDecorBlock decor && decor.chalice
                ? state.getValue(FILLED) ? "ingredient_chalicefull" : "ingredient_chalice"
                : "ingredient_candelabra";
        return new ItemStack(WitcheryItems.ALL.get(name).get());
    }

    @Override
    protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
        return itemOf(state);
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (chalice) {
            if (state.getValue(FILLED)) {
                level.addParticle(BLOOD, pos.getX() + 0.45, pos.getY() + 0.4, pos.getZ() + 0.5, 0.0, 0.0, 0.0);
            }
            return;
        }
        double[][] flames = {{0.5, 1.05, 0.5}, {0.8, 0.9, 0.5}, {0.2, 0.9, 0.5}, {0.5, 0.9, 0.8}, {0.5, 0.9, 0.2}};
        for (double[] at : flames) {
            if (random.nextInt(4) != 0) {
                level.addParticle(ParticleTypes.FLAME, pos.getX() + at[0], pos.getY() + at[1], pos.getZ() + at[2], 0.0, 0.0, 0.0);
                level.addParticle(ParticleTypes.SMOKE, pos.getX() + at[0], pos.getY() + at[1], pos.getZ() + at[2], 0.0, 0.0, 0.0);
            }
        }
    }
}
