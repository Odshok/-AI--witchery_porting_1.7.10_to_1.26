package com.witcheryport.dimension;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;

/** BlockFlowingSpirit used five quanta (source and four steps) and never displaced other liquids. */
public final class SpiritFluid {
    private SpiritFluid() {}

    public static final class Source extends BaseFlowingFluid.Source {
        public Source(Properties properties) { super(properties); }

        @Override
        protected void spreadTo(LevelAccessor level, BlockPos pos, BlockState state, Direction direction, FluidState target) {
            if (state.getFluidState().isEmpty()) super.spreadTo(level, pos, state, direction, target);
        }
    }

    public static final class Flowing extends BaseFlowingFluid.Flowing {
        public Flowing(Properties properties) { super(properties); }

        @Override
        protected Map<Direction, FluidState> getSpread(ServerLevel level, BlockPos pos, BlockState state) {
            return state.getFluidState().getAmount() <= 4 ? Map.of() : super.getSpread(level, pos, state);
        }

        @Override
        protected void spreadTo(LevelAccessor level, BlockPos pos, BlockState state, Direction direction, FluidState target) {
            if (state.getFluidState().isEmpty()) super.spreadTo(level, pos, state, direction, target);
        }
    }
}
