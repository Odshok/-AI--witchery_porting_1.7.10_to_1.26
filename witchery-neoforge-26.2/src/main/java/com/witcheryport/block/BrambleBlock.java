package com.witcheryport.block;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Wild bramble (legacy BlockBramble, meta 1): a thorny bush that pricks whoever walks through it. Cut without shears it
 * grows back around the spot, onto the air, snow and tall grass of the eight blocks next to it.
 */
public class BrambleBlock extends Block {
    public static final MapCodec<BrambleBlock> CODEC = simpleCodec(BrambleBlock::new);
    public static final BooleanProperty WILD = BooleanProperty.create("wild");
    private static final VoxelShape SHAPE = Block.box(0.8, 0.0, 0.8, 15.2, 16.0, 15.2);

    public BrambleBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(WILD, true));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(WILD);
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
        ItemStack stack = new ItemStack(this);
        stack.set(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY.with(WILD, state.getValue(WILD)));
        return stack;
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return !level.isEmptyBlock(pos.below());
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction,
            BlockPos neighbourPos, BlockState neighbourState, RandomSource random) {
        return canSurvive(state, level, pos) ? state : Blocks.AIR.defaultBlockState();
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier applier, boolean intersects) {
        if (level instanceof ServerLevel server) {
            if (state.getValue(WILD)) {
                entity.hurtServer(server, level.damageSources().cactus(), 1.0F);
            } else if (entity instanceof LivingEntity living && living.isAlive()) {
                VoidBrambleBlock.teleportRandomly(server, pos, living, 500);
            }
        }
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!state.getValue(WILD) && random.nextBoolean()) {
            level.addParticle(ParticleTypes.PORTAL, pos.getX() + random.nextFloat(), pos.getY() + 0.65,
                    pos.getZ() + random.nextFloat(), 0.0, -1.2, 0.0);
        }
    }

    @Override
    public void playerDestroy(Level level, Player player, BlockPos pos, BlockState state, @Nullable BlockEntity blockEntity, ItemStack tool) {
        playerDestroy(level, player, pos, state, blockEntity, tool, level.getRandom());
    }

    void playerDestroy(Level level, Player player, BlockPos pos, BlockState state, @Nullable BlockEntity blockEntity,
            ItemStack tool, RandomSource random) {
        super.playerDestroy(level, player, pos, state, blockEntity, tool);
        if (!level.isClientSide() && state.getValue(WILD) && !tool.is(Items.SHEARS)) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx != 0 || dz != 0) {
                        spreadTo(level, pos.offset(dx, 0, dz), state, random);
                    }
                }
            }
        }
    }

    /** Legacy spreadToIfEmpty: tries the block below, level and above; each try grows half the time. */
    private static void spreadTo(Level level, BlockPos column, BlockState bramble, RandomSource random) {
        for (int dy = -1; dy <= 1; dy++) {
            BlockPos pos = column.above(dy);
            BlockState there = level.getBlockState(pos);
            if ((there.isAir() || there.is(Blocks.SNOW) || there.is(Blocks.SHORT_GRASS)) && !level.isEmptyBlock(pos.below())
                    && random.nextInt(2) == 0) {
                level.setBlock(pos, bramble, Block.UPDATE_ALL);
                if (random.nextInt(3) != 0) {
                    break;
                }
            }
        }
    }
}
