package com.witcheryport.block.entity;

import java.util.Optional;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.witcheryport.power.PowerSources;
import com.witcheryport.registry.WitcheryBlockEntities;

import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * Remembers one player for a block. The void bramble keeps who planted it (only they can pull it up) and smothers ritual
 * circles around it; the blood rose keeps the last player who brushed it (a taglock kit takes their hair from it).
 */
public class OwnedBlockEntity extends BlockEntity {
    private @Nullable UUID player;
    private String playerName = "";

    public OwnedBlockEntity(BlockPos pos, BlockState state) {
        super(WitcheryBlockEntities.OWNED.get(), pos, state);
    }

    public @Nullable UUID getPlayer() {
        return player;
    }

    public String getPlayerName() {
        return playerName;
    }

    public void setPlayer(@Nullable Player player) {
        this.player = player == null ? null : player.getUUID();
        this.playerName = player == null ? "" : player.getName().getString();
        setChanged();
    }

    public boolean isPlayer(Player player) {
        return player.getUUID().equals(this.player);
    }

    private boolean isVoidBramble() {
        return getBlockState().is(com.witcheryport.registry.WitcheryBlocks.ALL.get("voidbramble").get());
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide() && isVoidBramble()) {
            PowerSources.registerNull(level, worldPosition);
        }
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if (level != null && !level.isClientSide()) {
            PowerSources.removeNull(level, worldPosition);
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (player != null) {
            output.store("Player", UUIDUtil.CODEC, player);
            output.putString("PlayerName", playerName);
        }
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        Optional<UUID> stored = input.read("Player", UUIDUtil.CODEC);
        player = stored.orElse(null);
        playerName = input.getStringOr("PlayerName", "");
    }
}
