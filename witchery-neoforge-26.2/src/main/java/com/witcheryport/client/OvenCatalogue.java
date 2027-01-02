package com.witcheryport.client;

import com.witcheryport.Witchery;
import com.witcheryport.network.OvenCataloguePayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import org.jspecify.annotations.Nullable;

@EventBusSubscriber(modid = Witchery.MODID, value = Dist.CLIENT)
public final class OvenCatalogue {
    private static @Nullable ClientPacketListener connection;
    private static @Nullable OvenCataloguePayload current;

    private OvenCatalogue() {}

    @SubscribeEvent
    static void register(RegisterClientPayloadHandlersEvent event) {
        event.register(OvenCataloguePayload.TYPE, (payload, context) -> {
            if (ModList.get().isLoaded("jei") && context.listener() instanceof ClientPacketListener listener
                    && listener == Minecraft.getInstance().getConnection()) {
                connection = listener;
                current = payload;
            }
        });
    }

    @SubscribeEvent
    static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        if (connection != null && connection.getConnection() == event.getConnection()) {
            connection = null;
            current = null;
        }
    }

    public static @Nullable OvenCataloguePayload active() {
        return connection == Minecraft.getInstance().getConnection() ? current : null;
    }
}
