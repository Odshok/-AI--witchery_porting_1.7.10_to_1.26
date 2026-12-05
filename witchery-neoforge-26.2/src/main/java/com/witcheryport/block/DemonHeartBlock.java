package com.witcheryport.block;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.MapCodec;
import com.witcheryport.registry.WitcheryBlockEntities;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Demon heart (legacy BlockDemonHeart): a still-beating heart set down by sneak-using a demon heart. It beats audibly,
 * smoulders now and then and gives the heart back when broken.
 */
public class DemonHeartBlock extends BaseEntityBlock {
    public static final MapCodec<DemonHeartBlock> CODEC = simpleCodec(DemonHeartBlock::new);
    private static final VoxelShape SHAPE = Block.box(4.0, 0.0, 4.0, 12.0, 12.8, 12.0);
    private static final SoundEvent HEARTBEAT = SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath("witchery", "random.heartbeat"));

    public DemonHeartBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(HorizontalDirectionalBlock.FACING);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
        return new ItemStack(WitcheryItems.ALL.get("ingredient_demonheart").get());
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new HeartBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() ? createTickerHelper(type, WitcheryBlockEntities.DEMON_HEART.get(), DemonHeartBlock::clientTick) : null;
    }

    /** Legacy TileEntityDemonHeart: a heartbeat every 25 ticks, heard only on the client. */
    private static void clientTick(Level level, BlockPos pos, BlockState state, HeartBlockEntity heart) {
        if (heart.ticks++ % 25 == 0) {
            level.playLocalSound(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, HEARTBEAT, SoundSource.BLOCKS, 0.8F, 1.0F, false);
        }
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(10) == 0) {
            double x = pos.getX() + 0.35 + 0.3 * random.nextDouble();
            double z = pos.getZ() + 0.35 + 0.3 * random.nextDouble();
            level.addParticle(ParticleTypes.FLAME, x, pos.getY() + 0.8, z, 0.0, 0.0, 0.0);
            level.addParticle(ParticleTypes.SMOKE, x, pos.getY() + 0.8, z, 0.0, 0.0, 0.0);
        }
    }

    /** Only counts ticks for the heartbeat; nothing is saved. */
    public static class HeartBlockEntity extends BlockEntity {
        private long ticks;

        public HeartBlockEntity(BlockPos pos, BlockState state) {
            super(WitcheryBlockEntities.DEMON_HEART.get(), pos, state);
        }
    }
}
