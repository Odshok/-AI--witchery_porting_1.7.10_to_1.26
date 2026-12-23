package com.witcheryport.block;

import com.witcheryport.registry.WitcheryBlockEntities;
import com.witcheryport.registry.WitcheryDimensions;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

public final class RefillingChestBlock extends ChestBlock {
    public RefillingChestBlock(Properties properties) {
        super(WitcheryBlockEntities.REFILLING_CHEST::get, SoundEvents.CHEST_OPEN, SoundEvents.CHEST_CLOSE, properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Chest(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide()) return super.getTicker(level, state, type);
        return level.dimension() == WitcheryDimensions.TORMENT
                ? createTickerHelper(type, WitcheryBlockEntities.REFILLING_CHEST.get(), Chest::tick) : null;
    }

    public static final class Chest extends ChestBlockEntity {
        private int remaining;

        public Chest(BlockPos pos, BlockState state) {
            super(WitcheryBlockEntities.REFILLING_CHEST.get(), pos, state);
        }

        private static void tick(Level level, BlockPos pos, BlockState state, Chest chest) {
            if (chest.remaining > 0 && --chest.remaining > 0) return;
            chest.remaining = 72000;
            chest.setChanged();
            if (!chest.isEmpty() || !(level instanceof ServerLevel server)) return;
            var loot = server.getServer().reloadableRegistries().getLootTable(BuiltInLootTables.SIMPLE_DUNGEON);
            var params = new LootParams.Builder(server).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(pos))
                    .create(LootContextParamSets.CHEST);
            var stacks = loot.getRandomItems(params);
            int count = 2 + level.getRandom().nextInt(4);
            for (int i = 0; i < count && !stacks.isEmpty(); i++) {
                int slot = level.getRandom().nextInt(chest.getContainerSize());
                while (!chest.getItem(slot).isEmpty()) slot = (slot + 1) % chest.getContainerSize();
                chest.setItem(slot, stacks.remove(level.getRandom().nextInt(stacks.size())));
            }
        }

        @Override
        protected void loadAdditional(ValueInput input) {
            super.loadAdditional(input);
            remaining = input.getIntOr("remaining", 0);
        }

        @Override
        protected void saveAdditional(ValueOutput output) {
            super.saveAdditional(output);
            output.putInt("remaining", remaining);
        }
    }
}
