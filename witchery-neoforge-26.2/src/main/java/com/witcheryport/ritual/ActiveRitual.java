package com.witcheryport.ritual;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** A ritual that has been started at a circle: its remaining steps and what it has taken so far. */
public class ActiveRitual {
    private final Ritual ritual;
    private final List<RitualStep> steps;
    private final @Nullable UUID player;
    private final int covenSize;
    private final List<RitualStep.SacrificedItem> sacrificedItems = new ArrayList<>();
    private @Nullable BlockPos location;

    public ActiveRitual(Ritual ritual, List<RitualStep> steps, @Nullable UUID player, int covenSize) {
        this.ritual = ritual;
        this.steps = steps;
        this.player = player;
        this.covenSize = covenSize;
    }

    public Ritual ritual() {
        return ritual;
    }

    public List<RitualStep> steps() {
        return steps;
    }

    public int covenSize() {
        return covenSize;
    }

    public List<RitualStep.SacrificedItem> sacrificedItems() {
        return sacrificedItems;
    }

    /** Where relocatable rites happen instead of at the circle (set by sacrificing a bound waystone), or null. */
    public @Nullable BlockPos getLocation() {
        return location;
    }

    public void setLocation(@Nullable BlockPos location) {
        this.location = location;
    }

    /** If a bound item (a waystone) was sacrificed and points into this dimension, relocatable steps happen there. */
    public void updateLocation(ServerLevel level) {
        if (location != null) {
            return;
        }
        for (RitualStep.SacrificedItem sacrificed : sacrificedItems) {
            net.minecraft.core.GlobalPos bound = sacrificed.stack().get(com.witcheryport.registry.WitcheryComponents.BOUND_LOCATION.get());
            if (bound != null && bound.dimension().equals(level.dimension())) {
                location = bound.pos();
                return;
            }
        }
    }

    public @Nullable ServerPlayer getInitiatingPlayer(ServerLevel level) {
        return player == null ? null : level.getServer().getPlayerList().getPlayer(player);
    }

    public void sendMessage(ServerLevel level, String translationKey) {
        ServerPlayer initiator = getInitiatingPlayer(level);
        if (initiator != null) {
            initiator.sendSystemMessage(Component.translatable(translationKey).withStyle(net.minecraft.ChatFormatting.RED));
        }
    }
}
