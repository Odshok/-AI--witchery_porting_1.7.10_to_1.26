package com.witcheryport.block;

import com.mojang.serialization.MapCodec;
import com.witcheryport.registry.WitcheryItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DaylightDetectorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/** A sunlight-driven charger. The whole charge is saved in the block state. */
public final class DaylightCollectorBlock extends Block {
    public static final MapCodec<DaylightCollectorBlock> CODEC = simpleCodec(DaylightCollectorBlock::new);
    public static final IntegerProperty CHARGE = IntegerProperty.create("charge", 0, 15);
    private static final VoxelShape SHAPE = Block.box(3.2, 0, 3.2, 12.8, 12.8, 12.8);
    private static final Direction[] SENSOR_ORDER = {Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};

    public DaylightCollectorBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(CHARGE, 0));
    }

    @Override
    protected MapCodec<? extends Block> codec() { return CODEC; }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(CHARGE);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (state.getValue(CHARGE) != 0) return useWithoutItem(state, level, pos, player, hit);
        if (!stack.is(WitcheryItems.ALL.get("ingredient_quartzsphere").get())) return InteractionResult.PASS;
        if (!level.isClientSide()) {
            // Deliberately consume in creative mode too; one sphere equals one output.
            stack.shrink(1);
            level.setBlock(pos, state.setValue(CHARGE, 1), Block.UPDATE_CLIENTS);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        int charge = state.getValue(CHARGE);
        if (charge == 0) return InteractionResult.PASS;
        if (!level.isClientSide()) {
            ItemStack output = new ItemStack(WitcheryItems.ALL.get(charge == 15 ? "sungrenade" : "ingredient_quartzsphere").get());
            level.setBlock(pos, state.setValue(CHARGE, 0), Block.UPDATE_CLIENTS);
            level.addFreshEntity(new ItemEntity(level, player.getX(), player.getY() + 1, player.getZ(), output));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block,
            @Nullable Orientation orientation, boolean movedByPiston) {
        int charge = state.getValue(CHARGE);
        if (level.isClientSide() || charge == 0 || charge == 15) return;
        for (Direction direction : SENSOR_ORDER) {
            BlockState sensor = level.getBlockState(pos.relative(direction));
            if (!sensor.is(Blocks.DAYLIGHT_DETECTOR) || sensor.getValue(DaylightDetectorBlock.INVERTED)) continue;
            if (sensor.getValue(DaylightDetectorBlock.POWER) == charge + 1) {
                level.setBlock(pos, state.setValue(CHARGE, charge + 1), Block.UPDATE_CLIENTS);
            }
            break;
        }
    }
}
