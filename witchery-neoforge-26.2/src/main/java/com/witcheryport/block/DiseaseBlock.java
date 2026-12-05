package com.witcheryport.block;

import com.witcheryport.effect.WitchEffectEvents;
import com.witcheryport.registry.WitcheryEffects;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;

/**
 * A puddle of disease (legacy {@code BlockDisease}), left behind by the diseased. It does not spread; every second it has a
 * one in ten chance to dry up. Creatures that walk through it may catch the disease for one to four minutes.
 */
public class DiseaseBlock extends LiquidBlock {
    /** Legacy config {@code DiseaseBlockRemovalChance}: one in this many each second. */
    public static final int REMOVAL_CHANCE = 10;

    public DiseaseBlock(FlowingFluid fluid, Properties properties) {
        super(fluid, properties);
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!oldState.is(this)) {
            level.scheduleTick(pos, this, 20);
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (random.nextInt(REMOVAL_CHANCE) == 0) {
            level.removeBlock(pos, false);
        } else {
            level.scheduleTick(pos, this, 20);
        }
    }

    @Override
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier applier, boolean intersects) {
        super.entityInside(state, level, pos, entity, applier, intersects);
        if (!level.isClientSide() && entity instanceof LivingEntity living && !WitchEffectEvents.isImmuneToDisease(living)
                && !living.hasEffect(WitcheryEffects.ALL.get("diseased")) && level.getRandom().nextInt(3) == 0) {
            living.addEffect(new MobEffectInstance(WitcheryEffects.ALL.get("diseased"), (1 + level.getRandom().nextInt(4)) * 1200));
        }
    }
}
