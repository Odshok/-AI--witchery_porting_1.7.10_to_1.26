package com.witcheryport.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.LilyPadBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Leaping lily (legacy BlockLeapingLily): a lily pad that also grows on solid ground. Whoever stands on it gets
 * Speed I and Jump Boost V for half a second.
 */
public class LeapingLilyBlock extends LilyPadBlock {
    public LeapingLilyBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected boolean mayPlaceOn(BlockState state, BlockGetter level, BlockPos pos) {
        return super.mayPlaceOn(state, level, pos) || state.isFaceSturdy(level, pos, Direction.UP);
    }

    @Override
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return level.getFluidState(pos).isEmpty() && super.canSurvive(state, level, pos);
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier applier, boolean intersects) {
        super.entityInside(state, level, pos, entity, applier, intersects);
        if (level instanceof ServerLevel && entity instanceof LivingEntity living) {
            if (!living.hasEffect(MobEffects.SPEED)) {
                living.addEffect(new MobEffectInstance(MobEffects.SPEED, 10, 0));
            }
            if (!living.hasEffect(MobEffects.JUMP_BOOST)) {
                living.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 10, 4));
            }
        }
    }
}
