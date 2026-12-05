package com.witcheryport.block;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.MapCodec;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.phys.BlockHitResult;

/** Newly placed and spell-converted doors require a key. Old port saves retain their unlocked default. */
public final class RowanDoorBlock extends DoorBlock {
    public static final BooleanProperty LOCKED = BooleanProperty.create("locked");
    public static final MapCodec<RowanDoorBlock> CODEC = simpleCodec(RowanDoorBlock::new);

    public RowanDoorBlock(Properties properties) {
        super(BlockSetType.OAK, properties);
        registerDefaultState(defaultBlockState().setValue(LOCKED, false));
    }

    @Override
    public MapCodec<RowanDoorBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(LOCKED);
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = super.getStateForPlacement(context);
        return state == null ? null : state.setValue(OPEN, false).setValue(POWERED, false).setValue(LOCKED, true);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity by, ItemStack stack) {
        super.setPlacedBy(level, pos, state, by, stack);
        if (!level.isClientSide() && by instanceof Player owner) {
            ItemStack key = new ItemStack(WitcheryItems.ALL.get("ingredient_doorkey").get());
            key.set(WitcheryComponents.BOUND_LOCATION, GlobalPos.of(level.dimension(), pos));
            Block.popResource(level, owner.blockPosition(), key);
        }
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (state.getValue(LOCKED)) {
            BlockPos lower = state.getValue(HALF) == DoubleBlockHalf.LOWER ? pos : pos.below();
            GlobalPos location = GlobalPos.of(level.dimension(), lower);
            var inventory = player.getInventory();
            var key = WitcheryItems.ALL.get("ingredient_doorkey").get();
            boolean hasKey = false;
            for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
                ItemStack stack = inventory.getItem(slot);
                if (stack.is(key) && location.equals(stack.get(WitcheryComponents.BOUND_LOCATION))) {
                    hasKey = true;
                    break;
                }
            }
            if (!hasKey) {
                return InteractionResult.PASS;
            }
        }
        return super.useWithoutItem(state, level, pos, player, hit);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block,
            @Nullable Orientation orientation, boolean movedByPiston) {
        if (!state.getValue(LOCKED)) {
            super.neighborChanged(state, level, pos, block, orientation, movedByPiston);
        }
    }
}
