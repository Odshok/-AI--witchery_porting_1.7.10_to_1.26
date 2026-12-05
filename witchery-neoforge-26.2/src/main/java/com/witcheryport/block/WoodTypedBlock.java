package com.witcheryport.block;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/** Planks-like block whose variant (rowan/alder/hawthorn) is a block state. */
public class WoodTypedBlock extends Block {
    public static final EnumProperty<WitchWood> WOOD_TYPE = EnumProperty.create("wood_type", WitchWood.class);

    public WoodTypedBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(WOOD_TYPE, WitchWood.ROWAN));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(WOOD_TYPE);
    }

    /** The alder/hawthorn item of a wood-typed block (`<block>_<wood>`), or the given rowan stack. */
    public static net.minecraft.world.item.ItemStack cloneStack(BlockState state, net.minecraft.world.item.ItemStack rowan) {
        WitchWood wood = state.getValue(WOOD_TYPE);
        if (wood == WitchWood.ROWAN) {
            return rowan;
        }
        String base = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        var item = com.witcheryport.registry.WitcheryItems.ALL.get(base + "_" + wood.getSerializedName());
        return item != null ? new net.minecraft.world.item.ItemStack(item.get()) : rowan;
    }

    /** Pick block (middle click) gives the item of this wood, not the rowan base item. */
    @Override
    protected net.minecraft.world.item.ItemStack getCloneItemStack(net.minecraft.world.level.LevelReader level, net.minecraft.core.BlockPos pos,
            BlockState state, boolean includeData) {
        return WoodTypedBlock.cloneStack(state, super.getCloneItemStack(level, pos, state, includeData));
    }
}
