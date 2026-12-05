package com.witcheryport.client;

import org.jspecify.annotations.Nullable;

import com.witcheryport.Witchery;
import com.witcheryport.item.ScryingItem;
import com.witcheryport.network.RemoteViewPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;

@EventBusSubscriber(modid = Witchery.MODID, value = Dist.CLIENT)
public final class RemoteCamera {
    private static @Nullable ClientLevel level;
    private static int entityId;
    private static long expiresAt;

    private RemoteCamera() {
    }

    @SubscribeEvent
    static void register(RegisterClientPayloadHandlersEvent event) {
        event.register(RemoteViewPayload.TYPE, (payload, context) -> {
            if (context.player().level() instanceof ClientLevel world) {
                entityId = payload.entityId();
                level = entityId == 0 ? null : world;
                expiresAt = world.getGameTime() + 30;
            }
        });
    }

    @SubscribeEvent
    static void loggedOut(ClientPlayerNetworkEvent.LoggingOut event) {
        level = null;
        entityId = 0;
        expiresAt = 0;
    }

    public static @Nullable Entity target(Minecraft client) {
        var player = client.player;
        var world = client.level;
        if (world == null || world != level || world.getGameTime() > expiresAt) {
            level = null;
            return null;
        }
        if (player == null || !player.isAlive() || client.gui.screen() != null || !player.isUsingItem()
                || !(player.getUseItem().getItem() instanceof ScryingItem)) return null;
        Entity target = world.getEntity(entityId);
        return target != null && target.isAlive() ? target : null;
    }
}
