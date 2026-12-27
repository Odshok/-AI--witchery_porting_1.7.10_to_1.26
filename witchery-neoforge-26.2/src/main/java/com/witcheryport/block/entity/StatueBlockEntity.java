package com.witcheryport.block.entity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.jspecify.annotations.Nullable;

import java.util.UUID;

public class StatueBlockEntity extends BlockEntity {
    private @Nullable UUID ownerId;
    private String ownerName = "";

    public StatueBlockEntity(BlockPos pos, BlockState state) {
        super(BuiltInRegistries.BLOCK_ENTITY_TYPE.getValue(BuiltInRegistries.BLOCK.getKey(state.getBlock())), pos, state);
    }

    public void placedBy(Player player) {
        ownerId = player.getUUID();
        ownerName = player.getGameProfile().name();
        setChanged();
    }

    public boolean isOwner(Player player) {
        return ownerId != null ? ownerId.equals(player.getUUID())
                : !ownerName.isBlank() && ownerName.equals(player.getGameProfile().name());
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.storeNullable("OwnerUUID", UUIDUtil.CODEC, ownerId);
        output.putString("WITCPlacer", ownerName);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        ownerId = input.read("OwnerUUID", UUIDUtil.CODEC).orElse(null);
        ownerName = input.getStringOr("WITCPlacer", "");
    }
}
