package com.witcheryport.block;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.MapCodec;
import com.witcheryport.block.entity.OwnedBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Blood rose (legacy BlockBloodRose): its thorns keep a drop of blood of the last player who brushed against it, and
 * the flower turns full. A taglock kit used on it takes that player's hair, as long as they are online.
 */
public class BloodRoseBlock extends VegetationBlock implements EntityBlock {
    public static final MapCodec<BloodRoseBlock> CODEC = simpleCodec(BloodRoseBlock::new);
    public static final BooleanProperty FULL = BooleanProperty.create("full");
    private static final VoxelShape SHAPE = Block.box(5.8, 0.0, 5.8, 10.2, 8.6, 10.2);

    public BloodRoseBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FULL, false));
    }

    @Override
    protected MapCodec<? extends VegetationBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FULL);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new OwnedBlockEntity(pos, state);
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier applier, boolean intersects) {
        if (level instanceof ServerLevel && entity instanceof Player player && level.getBlockEntity(pos) instanceof OwnedBlockEntity rose
                && !player.getUUID().equals(rose.getPlayer())) {
            rose.setPlayer(player);
            if (!state.getValue(FULL)) {
                level.setBlock(pos, state.setValue(FULL, true), Block.UPDATE_ALL);
            }
        }
    }

    /**
     * Legacy popUserExcept: the player whose blood is on the rose, if they are online; the rose is emptied then.
     * Tells {@code user} who is missing otherwise.
     */
    public static @Nullable ServerPlayer takeBlood(ServerLevel level, BlockPos pos, Player user) {
        if (!(level.getBlockEntity(pos) instanceof OwnedBlockEntity rose) || rose.getPlayer() == null) {
            return null;
        }
        ServerPlayer victim = level.getServer().getPlayerList().getPlayer(rose.getPlayer());
        if (victim == null) {
            user.sendOverlayMessage(Component.translatable("tile.witcheryLeechChest.playernotloggedin", rose.getPlayerName()));
            return null;
        }
        if (!com.witcheryport.item.Taglocks.allowCollection(level, user, victim)) return null;
        rose.setPlayer(null);
        BlockState state = level.getBlockState(pos);
        if (state.hasProperty(FULL)) {
            level.setBlock(pos, state.setValue(FULL, false), Block.UPDATE_ALL);
        }
        return victim;
    }
}
