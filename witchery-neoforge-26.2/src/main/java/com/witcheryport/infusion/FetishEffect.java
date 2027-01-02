package com.witcheryport.infusion;

import org.jspecify.annotations.Nullable;

import com.witcheryport.block.entity.FetishBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.chunk.LevelChunk;

/** The original effect IDs and matching priority of the spirit-binding rite. */
public enum FetishEffect {
    POPPET_ENHANCEMENT(1, "enhancedpoppets", 3, 1, 1, 1, 0, 0),
    SENTINEL(2, "sentinal", 3, 3, 0, 0, 8, 600),
    SCREAMER(3, "screamer", 3, 0, 2, 0, 16, 0),
    TWISTER(4, "twister", 3, 0, 0, 2, 8, 10),
    GHOST_WALKER(5, "ghostwalker", 3, 1, 1, 0, 8, 0),
    DEATH(6, "death", 0, 5, 5, 5, 0, 0);

    private static final int PROXIMITY_RANGE = 16;

    public final int id;
    public final int spirits;
    public final int spectres;
    public final int banshees;
    public final int poltergeists;
    public final int radius;
    public final int cooldown;
    private final String name;

    FetishEffect(int id, String name, int spirits, int spectres, int banshees, int poltergeists, int radius, int cooldown) {
        this.id = id;
        this.name = name;
        this.spirits = spirits;
        this.spectres = spectres;
        this.banshees = banshees;
        this.poltergeists = poltergeists;
        this.radius = radius;
        this.cooldown = cooldown;
    }

    public static @Nullable FetishEffect byId(int id) {
        for (FetishEffect effect : values()) {
            if (effect.id == id) return effect;
        }
        return null;
    }

    public Component displayName() {
        return Component.translatable("witchery.fetish." + name + ".name");
    }

    public boolean isInBook() {
        return this != DEATH;
    }

    /** Legacy isNearTo uses a sphere around the player's position and only considers loaded fetishes in that world. */
    public boolean isNearTo(Player player) {
        if (!(player.level() instanceof ServerLevel level)) return false;
        int minX = Mth.floor(player.getX() - PROXIMITY_RANGE) >> 4;
        int maxX = Mth.floor(player.getX() + PROXIMITY_RANGE) >> 4;
        int minZ = Mth.floor(player.getZ() - PROXIMITY_RANGE) >> 4;
        int maxZ = Mth.floor(player.getZ() + PROXIMITY_RANGE) >> 4;
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) continue;
                for (var blockEntity : chunk.getBlockEntities().values()) {
                    if (!(blockEntity instanceof FetishBlockEntity fetish) || fetish.isRemoved() || fetish.spiritEffect() != id) continue;
                    BlockPos pos = fetish.getBlockPos();
                    if (player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5)
                            <= PROXIMITY_RANGE * PROXIMITY_RANGE) return true;
                }
            }
        }
        return false;
    }
}
