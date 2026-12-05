package com.witcheryport.block;

import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.PressurePlateBlock;
import net.minecraft.world.level.block.state.properties.BlockSetType;

/** Only a creature wearing Icy Slippers can press perpetual ice. */
public final class IcePressurePlateBlock extends PressurePlateBlock {
    public IcePressurePlateBlock(Properties properties) {
        super(BlockSetType.OAK, properties);
    }

    @Override
    protected int getSignalStrength(Level level, BlockPos pos) {
        return level.getEntitiesOfClass(LivingEntity.class, TOUCH_AABB.move(pos), entity -> !entity.isSpectator()
                && !entity.isIgnoringBlockTriggers()
                && entity.getItemBySlot(EquipmentSlot.FEET).is(WitcheryItems.ALL.get("iceslippers").get())).isEmpty() ? 0 : 15;
    }
}
