package com.witcheryport.block;

import java.util.Optional;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.MapCodec;
import com.witcheryport.block.entity.FetishBlockEntity;
import com.witcheryport.item.Taglocks;
import com.witcheryport.registry.WitcheryBlockEntities;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class FetishBlock extends BaseEntityBlock {
    private static final MapCodec<FetishBlock> CODEC = simpleCodec(FetishBlock::new);
    private static final VoxelShape SHAPE = Block.box(3.2, 0, 3.2, 12.8, 16, 12.8);
    public static final EnumProperty<DyeColor> COLOR = EnumProperty.create("color", DyeColor.class);
    public static final BooleanProperty POWERED = BlockStateProperties.POWERED;

    public FetishBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH)
                .setValue(COLOR, DyeColor.WHITE).setValue(POWERED, false));
    }

    @Override
    protected MapCodec<FetishBlock> codec() {
        return CODEC;
    }

    @Override
    public FetishBlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FetishBlockEntity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() ? null : createTickerHelper(type, WitcheryBlockEntities.FETISH.get(), FetishBlockEntity::serverTick);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(HorizontalDirectionalBlock.FACING, COLOR, POWERED);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockState state = defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, context.getHorizontalDirection().getOpposite());
        var dyed = context.getItemInHand().get(DataComponents.DYED_COLOR);
        if (dyed != null) {
            for (DyeColor color : DyeColor.values()) {
                if (dyeRgb(color) == (dyed.rgb() & 0xFFFFFF)) return state.setValue(COLOR, color);
            }
        }
        return state;
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        DyeColor dye = stack.get(DataComponents.DYE);
        if (dye != null) {
            if (!level.isClientSide()) {
                level.setBlockAndUpdate(pos, state.setValue(COLOR, dye));
                stack.consume(1, player);
            }
            return InteractionResult.SUCCESS;
        }
        boolean boline = stack.is(WitcheryItems.ALL.get("boline").get());
        boolean taglock = stack.is(WitcheryItems.ALL.get("taglockkit").get());
        boolean water = stack.is(Items.WATER_BUCKET);
        if (!boline && !taglock && !water) return super.useItemOn(stack, state, level, pos, player, hand, hit);

        if (level instanceof ServerLevel server && level.getBlockEntity(pos) instanceof FetishBlockEntity fetish) {
            if (boline) {
                fetish.cycleMode();
            } else if (water) {
                fetish.clearBindings();
                player.setItemInHand(hand, ItemUtils.createFilledResult(stack, player, new ItemStack(Items.BUCKET), false));
                level.playSound(null, pos, SoundEvents.PLAYER_SWIM, SoundSource.BLOCKS, 1, 1);
            } else {
                var target = stack.get(WitcheryComponents.BOUND_ENTITY.get());
                if (target != null) {
                    var type = stack.get(WitcheryComponents.TAGLOCK_CREATURE_TYPE.get());
                    if (type == null) {
                        var known = Taglocks.find(server.getServer(), target.id());
                        if (known != null && !known.hasCustomName()) type = EntityType.getKey(known.getType());
                    }
                    fetish.toggleBinding(target, Optional.ofNullable(type));
                    stack.consume(1, player);
                }
            }
            player.sendSystemMessage(fetish.alarmDescription());
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected boolean isSignalSource(BlockState state) {
        return true;
    }

    @Override
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return state.getValue(POWERED) ? 15 : 0;
    }

    @Override
    protected int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return direction == Direction.UP ? getSignal(state, level, pos, direction) : 0;
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        if (state.getValue(POWERED)) level.updateNeighborsAt(pos.below(), this);
    }

    public static int dyeRgb(DyeColor color) {
        return color == DyeColor.WHITE ? 0xFFFFFF : color.getTextureDiffuseColor() & 0xFFFFFF;
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(HorizontalDirectionalBlock.FACING, rotation.rotate(state.getValue(HorizontalDirectionalBlock.FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return rotate(state, mirror.getRotation(state.getValue(HorizontalDirectionalBlock.FACING)));
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }
}
