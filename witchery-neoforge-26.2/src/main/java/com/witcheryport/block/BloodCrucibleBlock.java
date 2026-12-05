package com.witcheryport.block;

import com.mojang.serialization.MapCodec;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.vampire.Vampirism;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Stores blood from four hunts and exchanges it for an ultimate offering. */
public final class BloodCrucibleBlock extends Block {
    private static final MapCodec<BloodCrucibleBlock> CODEC = simpleCodec(BloodCrucibleBlock::new);
    public static final IntegerProperty FILL = IntegerProperty.create("fill", 0, 4);
    private static final VoxelShape SHAPE = Block.box(4, 0, 4, 12, 4.96, 12);

    public BloodCrucibleBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FILL, 0));
    }

    @Override
    protected MapCodec<BloodCrucibleBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FILL);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    /** A returning vampire deposits in the first crucible within six blocks along each axis of its coffin. */
    public static void collectFromHunt(ServerLevel level, BlockPos coffin) {
        for (int x = -6; x <= 6; x++) {
            for (int z = -6; z <= 6; z++) {
                if (!level.hasChunkAt(coffin.offset(x, 0, z))) continue;
                for (int y = -6; y <= 6; y++) {
                    BlockPos pos = coffin.offset(x, y, z);
                    BlockState state = level.getBlockState(pos);
                    if (state.getBlock() instanceof BloodCrucibleBlock) {
                        int fill = state.getValue(FILL);
                        if (fill < 4) level.setBlockAndUpdate(pos, state.setValue(FILL, fill + 1));
                        return;
                    }
                }
            }
        }
    }

    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (level instanceof ServerLevel server) {
            int kind = ultimateFor(stack);
            if (Vampirism.level(player) >= 10 && kind != Vampirism.ULTIMATE_NONE && (state.getValue(FILL) == 4 || player.isCreative())) {
                server.setBlockAndUpdate(pos, state.setValue(FILL, 0));
                stack.shrink(1);
                Vampirism.setUltimate(player, kind, 5);
                server.sendParticles(new DustParticleOptions(0xAA0000, 1.0F),
                        pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5, 16, 0.3, 0.2, 0.3, 0);
                server.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5F, 1.0F);
            } else {
                fizzle(server, pos);
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel server) fizzle(server, pos);
        return InteractionResult.SUCCESS;
    }

    private static int ultimateFor(ItemStack offering) {
        if (offering.is(WitcheryItems.ALL.get("ingredient_artichoke").get())) return Vampirism.ULTIMATE_STORM;
        if (offering.is(WitcheryItems.ALL.get("ingredient_batwool").get())) return Vampirism.ULTIMATE_SWARM;
        return offering.is(Items.BONE) ? Vampirism.ULTIMATE_FARM : Vampirism.ULTIMATE_NONE;
    }

    private static void fizzle(ServerLevel level, BlockPos pos) {
        level.sendParticles(ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 0.3, pos.getZ() + 0.5, 12, 0.3, 0.2, 0.3, 0.02);
        level.playSound(null, pos, SoundEvents.NOTE_BLOCK_SNARE.value(), SoundSource.BLOCKS, 1.0F, 1.0F);
    }
}
