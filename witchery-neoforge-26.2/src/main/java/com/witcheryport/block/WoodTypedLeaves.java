package com.witcheryport.block;

import com.mojang.serialization.MapCodec;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.TintedParticleLeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

public class WoodTypedLeaves extends TintedParticleLeavesBlock {
    public static final MapCodec<TintedParticleLeavesBlock> CODEC = simpleCodec(p -> new WoodTypedLeaves(0.01F, p));

    public WoodTypedLeaves(float leafParticleChance, Properties properties) {
        super(leafParticleChance, properties);
        registerDefaultState(defaultBlockState().setValue(WoodTypedBlock.WOOD_TYPE, WitchWood.ROWAN));
    }

    @Override
    public MapCodec<TintedParticleLeavesBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(WoodTypedBlock.WOOD_TYPE);
    }

    /** Pick block (middle click) gives the item of this wood, not the rowan base item. */
    @Override
    protected net.minecraft.world.item.ItemStack getCloneItemStack(net.minecraft.world.level.LevelReader level, net.minecraft.core.BlockPos pos,
            BlockState state, boolean includeData) {
        return WoodTypedBlock.cloneStack(state, super.getCloneItemStack(level, pos, state, includeData));
    }
}
