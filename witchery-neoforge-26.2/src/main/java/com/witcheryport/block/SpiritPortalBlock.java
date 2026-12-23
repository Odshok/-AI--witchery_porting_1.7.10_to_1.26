package com.witcheryport.block;

import com.witcheryport.dimension.SpiritManifestation;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryDimensions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class SpiritPortalBlock extends Block {
    private static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;
    private static final VoxelShape X = box(0, 0, 6, 16, 16, 10);
    private static final VoxelShape Z = box(6, 0, 0, 10, 16, 16);

    public SpiritPortalBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(AXIS);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(AXIS) == Direction.Axis.X ? X : Z;
    }

    @Override
    protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
        return ItemStack.EMPTY;
    }

    private static boolean snow(LevelReader level, BlockPos pos) {
        return level.getBlockState(pos).is(Blocks.SNOW_BLOCK);
    }

    public static boolean open(ServerLevel level, BlockPos pos) {
        if (level.dimension() != WitcheryDimensions.SPIRIT_WORLD || !snow(level, pos.below())) return false;
        boolean x = snow(level, pos.east()) || snow(level, pos.west());
        boolean z = snow(level, pos.north()) || snow(level, pos.south());
        if (x == z) return false;
        Direction side = x ? Direction.EAST : Direction.SOUTH;
        BlockPos base = snow(level, pos.relative(side)) ? pos.relative(side.getOpposite()) : pos;
        BlockState portal = WitcheryBlocks.ALL.get("spiritportal").get().defaultBlockState().setValue(AXIS, side.getAxis());
        if (!valid(level, base, side, portal, true)) return false;
        for (int i = 0; i < 2; i++) for (int y = 0; y < 2; y++) {
            level.setBlock(base.relative(side, i).above(y), portal, UPDATE_CLIENTS | UPDATE_KNOWN_SHAPE);
        }
        return true;
    }

    private static boolean valid(LevelReader level, BlockPos base, Direction side, BlockState portal, boolean forming) {
        for (int i = 0; i < 2; i++) {
            BlockPos column = base.relative(side, i);
            if (!snow(level, column.below()) || !snow(level, column.above(2))
                    || !snow(level, base.above(i).relative(side, -1)) || !snow(level, base.above(i).relative(side, 2))) return false;
            for (int y = 0; y < 2; y++) {
                BlockState cell = level.getBlockState(column.above(y));
                if (forming ? !cell.isAir() && !cell.is(WitcheryBlocks.ALL.get("spiritflowing").get()) : cell != portal) return false;
            }
        }
        return true;
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
            Direction direction, BlockPos neighbor, BlockState neighborState, RandomSource random) {
        return intact(level, pos, state) ? state : Blocks.AIR.defaultBlockState();
    }

    private static boolean intact(LevelReader level, BlockPos pos, BlockState state) {
        Direction side = state.getValue(AXIS) == Direction.Axis.X ? Direction.EAST : Direction.SOUTH;
        BlockPos base = level.getBlockState(pos.below()) == state ? pos.below() : pos;
        if (level.getBlockState(base.relative(side, -1)) == state) base = base.relative(side, -1);
        return valid(level, base, side, state, false);
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier effects, boolean precise) {
        if (entity instanceof ServerPlayer player && player.level() == level && level.dimension() == WitcheryDimensions.SPIRIT_WORLD
                && !player.isPassenger() && !player.isVehicle() && player.isAlive() && intact(level, pos, state)) {
            SpiritManifestation.enter(player);
        }
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        boolean x = state.getValue(AXIS) == Direction.Axis.X;
        for (int i = 0; i < 2; i++) {
            double face = random.nextBoolean() ? 0.25 : 0.75;
            level.addParticle(ParticleTypes.DRIPPING_WATER, pos.getX() + (x ? random.nextDouble() : face),
                    pos.getY() + random.nextDouble(), pos.getZ() + (x ? face : random.nextDouble()), 0, 0, 0);
        }
    }
}
