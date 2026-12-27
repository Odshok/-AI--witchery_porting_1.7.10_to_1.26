package com.witcheryport.block;

import com.mojang.serialization.MapCodec;
import com.witcheryport.curse.Curses;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SpellParticleOption;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

public final class GoddessStatueBlock extends OwnedStatueBlock {
    private static final MapCodec<GoddessStatueBlock> CODEC = simpleCodec(GoddessStatueBlock::new);
    private static final VoxelShape NORTH_SOUTH = box(0, 0, 1.6, 16, 32, 14.4);
    private static final VoxelShape EAST_WEST = box(1.6, 0, 0, 14.4, 32, 16);

    public GoddessStatueBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return CODEC;
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        var level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        if (pos.getY() >= level.getMaxY() || !level.isEmptyBlock(pos.above())) return null;
        return super.getStateForPlacement(context);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return state.getValue(FACING).getAxis() == Direction.Axis.Z ? NORTH_SOUTH : EAST_WEST;
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        return useWithoutItem(state, level, pos, player, hit);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel server) {
            if (!Curses.hasAny(player)) {
                server.playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_SNARE.value(), SoundSource.PLAYERS, 1, 1);
                return InteractionResult.SUCCESS;
            }
            for (String curse : Curses.ALL) {
                if (Curses.has(player, curse)) {
                    Curses.set(player, curse, 0);
                    player.sendSystemMessage(cureMessage(curse).withStyle(ChatFormatting.BLUE));
                }
            }
            Curses.clearSymptoms(player);
            server.playSound(null, player.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 1, 1);
            server.sendParticles(SpellParticleOption.create(ParticleTypes.INSTANT_EFFECT, 0xFFFFFF, 1.0F),
                    player.getX(), player.getY() + 1, player.getZ(), 8, 0.5, 1.0, 0.5, 0.02);
        }
        return InteractionResult.SUCCESS;
    }

    private static MutableComponent cureMessage(String curse) {
        return switch (curse) {
            case Curses.CURSED -> Component.translatable("tile.witcheryStatusGoddess.curemisfortune");
            case Curses.INSANITY -> Component.translatable("tile.witcheryStatusGoddess.cureinsanity");
            case Curses.SINKING -> Component.translatable("tile.witcheryStatusGoddess.curesinking");
            case Curses.OVERHEATING -> Component.translatable("tile.witcheryStatusGoddess.cureoverheating");
            case Curses.WAKING_NIGHTMARE -> Component.translatable("tile.witcheryStatusGoddess.curenightmare");
            default -> throw new IllegalArgumentException("Unknown curse " + curse);
        };
    }
}
