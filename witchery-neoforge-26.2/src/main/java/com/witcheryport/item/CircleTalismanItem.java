package com.witcheryport.item;

import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.ritual.CircleConfig;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

/** A circle talisman: right-click the top of a block to draw the circle it remembers around that spot; the talisman is used up. */
public class CircleTalismanItem extends Item {
    public CircleTalismanItem(Properties properties) {
        super(properties.stacksTo(16));
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        Integer config = context.getItemInHand().get(WitcheryComponents.CIRCLE_CONFIG.get());
        if (config == null || config <= 0 || context.getClickedFace() != Direction.UP) {
            return InteractionResult.PASS;
        }
        if (context.getLevel() instanceof ServerLevel level) {
            BlockPos centre = context.getClickedPos().above();
            CircleConfig.draw(level, centre, config);
            level.playSound(null, centre, SoundEvents.SAND_PLACE, SoundSource.BLOCKS, 1.0F, 1.0F);
            if (context.getPlayer() == null || !context.getPlayer().getAbilities().instabuild) {
                context.getItemInHand().shrink(1);
            }
        }
        return InteractionResult.SUCCESS;
    }
}
