package com.witcheryport.block;

import java.util.List;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.MapCodec;
import com.witcheryport.block.entity.AltarBlockEntity;
import com.witcheryport.block.entity.CrystalBallBlockEntity;
import com.witcheryport.item.ScryingItem;
import com.witcheryport.power.PowerSources;
import com.witcheryport.prediction.Predictions;
import com.witcheryport.prediction.RemoteViewing;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Crystal ball (legacy BlockCrystalBall): a small glass ball that stands on a solid block. A fortune teller who
 * uses it, paying 500 power from an altar nearby, foretells the future of the nearest player (see prediction/).
 * It then rests for five seconds.
 */
public class CrystalBallBlock extends BaseEntityBlock {
    public static final MapCodec<CrystalBallBlock> CODEC = simpleCodec(CrystalBallBlock::new);
    private static final VoxelShape SHAPE = Block.box(4.8, 0.0, 4.8, 11.2, 9.6, 11.2);
    /** altar power paid for one gaze */
    public static final float POWER = 500.0F;

    public CrystalBallBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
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
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        BlockPos below = pos.below();
        return level.getBlockState(below).isFaceSturdy(level, below, Direction.UP);
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction,
            BlockPos neighbourPos, BlockState neighbourState, RandomSource random) {
        return direction == Direction.DOWN && !canSurvive(state, level, pos) ? Blocks.AIR.defaultBlockState() : state;
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CrystalBallBlockEntity(pos, state);
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        if (!(stack.getItem() instanceof ScryingItem)) return super.useItemOn(stack, state, level, pos, player, hand, hit);
        if (player instanceof ServerPlayer viewer && !RemoteViewing.begin(viewer, pos, hand)) return InteractionResult.FAIL;
        return InteractionResult.SUCCESS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel serverLevel && player instanceof ServerPlayer serverPlayer) {
            gaze(serverLevel, pos, serverPlayer);
        }
        return InteractionResult.SUCCESS;
    }

    /** What happened when someone gazed into the ball. */
    public enum Gaze {
        /** used less than 100 ticks ago */
        RECHARGING,
        /** no altar in range could pay */
        NO_POWER,
        /** power paid and the prediction made (it may still have failed for lack of skill) */
        GAZED
    }

    /**
     * Gazes into the ball at {@code pos} (legacy onBlockActivated): needs the ball rested and 500 power from the nearest
     * altar in range, then foretells the future of the nearest other player within 5 blocks, or the gazer's own.
     */
    public static Gaze gaze(ServerLevel level, BlockPos pos, ServerPlayer gazer) {
        if (!(level.getBlockEntity(pos) instanceof CrystalBallBlockEntity ball)) {
            return Gaze.NO_POWER;
        }
        if (!ball.canBeUsed()) {
            gazer.sendSystemMessage(Component.translatable("witchery.prediction.recharging").withStyle(ChatFormatting.GRAY));
            snare(level, gazer);
            return Gaze.RECHARGING;
        }
        if (!tryConsumePower(level, pos, gazer)) return Gaze.NO_POWER;
        Vec3 centre = Vec3.atCenterOf(pos);
        ServerPlayer target = gazer;
        double closest = Double.MAX_VALUE;
        // legacy measured the gazer's own distance for every candidate, so it took any other player; this takes the nearest
        for (ServerPlayer other : level.getEntitiesOfClass(ServerPlayer.class, new AABB(centre, centre).inflate(5.0, 2.0, 5.0))) {
            double distance = other.distanceToSqr(centre);
            if (other != gazer && distance < closest) {
                target = other;
                closest = distance;
            }
        }
        Predictions.make(target, gazer, true);
        ball.onUsed();
        level.sendParticles(ParticleTypes.EXPLOSION, centre.x, pos.getY() + 0.2, centre.z, 16, 0.2, 0.2, 0.2, 0.0);
        level.playSound(null, pos, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 0.5F, 1.0F);
        return Gaze.GAZED;
    }

    public static boolean tryConsumePower(ServerLevel level, BlockPos pos, ServerPlayer player) {
        List<AltarBlockEntity> altars = PowerSources.inRange(level, pos);
        if (!altars.isEmpty() && altars.getFirst().consumePower(POWER)) return true;
        player.sendSystemMessage(Component.translatable("witchery.prediction.nopower").withStyle(ChatFormatting.GRAY));
        snare(level, player);
        return false;
    }

    public static void snare(ServerLevel level, ServerPlayer player) {
        level.playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_SNARE.value(), SoundSource.PLAYERS, 1.0F, 1.0F);
    }
}
