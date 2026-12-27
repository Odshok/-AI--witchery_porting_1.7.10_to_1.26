package com.witcheryport.block;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.MapCodec;
import com.witcheryport.registry.WitcheryBlockEntities;
import com.witcheryport.registry.WitcheryBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The hole a tidal or lava hold brew leaves in water or lava (legacy {@code BlockSlurp}): an invisible, empty block that
 * remembers what was there and puts it back when its time is up.
 */
public class SlurpBlock extends BaseEntityBlock {
    public static final MapCodec<SlurpBlock> CODEC = simpleCodec(SlurpBlock::new);

    public SlurpBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.INVISIBLE;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return Shapes.empty();
    }

    /** Holds back the water or lava at {@code pos} for {@code ticks}. */
    public static void replace(ServerLevel level, BlockPos pos, int ticks) {
        BlockState saved = level.getBlockState(pos);
        if (saved.is(WitcheryBlocks.ALL.get("slurp").get())) {
            return;
        }
        level.setBlock(pos, WitcheryBlocks.ALL.get("slurp").get().defaultBlockState(), 2);
        if (level.getBlockEntity(pos) instanceof Entity slurp) {
            slurp.saved = saved;
            slurp.timeout = ticks;
            slurp.setChanged();
        }
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Entity(pos, state);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() ? null : createTickerHelper(type, WitcheryBlockEntities.SLURP.get(), Entity::serverTick);
    }

    public static class Entity extends BlockEntity {
        private BlockState saved = Blocks.AIR.defaultBlockState();
        private int timeout;
        private int ticks;

        public Entity(BlockPos pos, BlockState state) {
            super(WitcheryBlockEntities.SLURP.get(), pos, state);
        }

        public BlockState getSaved() {
            return saved;
        }

        static void serverTick(Level level, BlockPos pos, BlockState state, Entity slurp) {
            if (slurp.isRemoved()) {
                return;
            }
            if (++slurp.ticks >= slurp.timeout) {
                if (level.getBlockEntity(pos) == slurp) {
                    level.setBlock(pos, slurp.saved, 3);
                }
            } else {
                // Persist elapsed loaded time even if nothing else in the chunk changes.
                level.blockEntityChanged(pos);
            }
        }

        @Override
        protected void saveAdditional(ValueOutput output) {
            super.saveAdditional(output);
            output.putInt("Timeout", timeout);
            output.putInt("Ticks", ticks);
            output.store("Saved", BlockState.CODEC, saved);
        }

        @Override
        protected void loadAdditional(ValueInput input) {
            super.loadAdditional(input);
            timeout = input.getIntOr("Timeout", 0);
            ticks = input.getIntOr("Ticks", 0);
            saved = input.read("Saved", BlockState.CODEC).orElse(Blocks.AIR.defaultBlockState());
        }
    }
}
