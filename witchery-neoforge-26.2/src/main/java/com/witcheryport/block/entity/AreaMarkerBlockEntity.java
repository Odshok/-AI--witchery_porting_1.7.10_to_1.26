package com.witcheryport.block.entity;

import com.witcheryport.block.AreaMarkers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** A marker's exclusion list belongs to that placed block, and survives chunk saves. */
public final class AreaMarkerBlockEntity extends StatueBlockEntity {
    private final Set<UUID> killers = new LinkedHashSet<>();

    public AreaMarkerBlockEntity(BlockPos pos, BlockState state) {
        super(pos, state);
    }

    public boolean hasKiller(UUID player) {
        return killers.contains(player);
    }

    public void rememberKiller(UUID player) {
        if (killers.add(player)) setChanged();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel server) AreaMarkers.register(server, worldPosition);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level instanceof ServerLevel server) AreaMarkers.unregister(server, worldPosition);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (!killers.isEmpty()) output.store("KillerUUIDs", UUIDUtil.CODEC.listOf(), List.copyOf(killers));
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        killers.clear();
        killers.addAll(input.read("KillerUUIDs", UUIDUtil.CODEC.listOf()).orElse(List.of()));
    }
}
