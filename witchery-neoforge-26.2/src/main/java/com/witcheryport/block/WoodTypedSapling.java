package com.witcheryport.block;

import java.util.Map;
import java.util.Optional;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

/**
 * Rowan, alder and hawthorn saplings in one block (the wood type is a block state, as the legacy metadata was). Each wood
 * grows its own tree (data/witchery/worldgen/configured_feature): rowan the small WorldGenWitchTree, alder and hawthorn
 * the big WorldGenLargeWitchTree shapes. Bone meal works 3 times in 4 as in legacy.
 */
public class WoodTypedSapling extends SaplingBlock {
    public static final MapCodec<WoodTypedSapling> CODEC = simpleCodec(WoodTypedSapling::new);

    private static final Map<WitchWood, TreeGrower> GROWERS = Map.of(
            WitchWood.ROWAN, grower("rowan"),
            WitchWood.ALDER, grower("alder"),
            WitchWood.HAWTHORN, grower("hawthorn"));

    private static TreeGrower grower(String wood) {
        return new TreeGrower("witchery_" + wood, Optional.empty(),
                Optional.of(ResourceKey.create(Registries.CONFIGURED_FEATURE, Identifier.fromNamespaceAndPath("witchery", wood + "_tree"))),
                Optional.empty());
    }

    public WoodTypedSapling(Properties properties) {
        super(GROWERS.get(WitchWood.ROWAN), properties);
        registerDefaultState(defaultBlockState().setValue(WoodTypedBlock.WOOD_TYPE, WitchWood.ROWAN));
    }

    @Override
    public MapCodec<? extends SaplingBlock> codec() {
        return CODEC;
    }

    @Override
    public void advanceTree(ServerLevel level, BlockPos pos, BlockState state, RandomSource random) {
        if (state.getValue(STAGE) == 0) {
            level.setBlock(pos, state.cycle(STAGE), 260);
        } else {
            GROWERS.get(state.getValue(WoodTypedBlock.WOOD_TYPE)).growTree(level, level.getChunkSource().getGenerator(), pos, state, random);
        }
    }

    @Override
    public boolean isBonemealSuccess(Level level, RandomSource random, BlockPos pos, BlockState state) {
        return random.nextFloat() < 0.75F;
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
