package com.witcheryport.network;

import com.witcheryport.Witchery;
import com.witcheryport.vampire.VampireEvents;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** The mod's packets. */
@EventBusSubscriber(modid = Witchery.MODID)
public final class WitcheryNetwork {
    private static final String VERSION = "1";

    private WitcheryNetwork() {
    }

    @SubscribeEvent
    static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar(VERSION).playToServer(CyclePowerPayload.TYPE, CyclePowerPayload.CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                context.enqueueWork(() -> VampireEvents.cycle(player));
            }
        });
        event.registrar(VERSION).playToServer(WerewolfActionPayload.TYPE, WerewolfActionPayload.CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                context.enqueueWork(() -> {
                    if (payload.action() == WerewolfActionPayload.SHIFT) {
                        com.witcheryport.werewolf.WerewolfEvents.shift(player);
                    } else if (payload.action() == WerewolfActionPayload.HOWL) {
                        com.witcheryport.werewolf.WerewolfEvents.howl(player);
                    } else if (payload.action() == WerewolfActionPayload.VAMPIRE_USE) {
                        VampireEvents.use(player);
                    }
                });
            }
        });
        event.registrar(VERSION).playToServer(BiomePagePayload.TYPE, BiomePagePayload.CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                context.enqueueWork(() -> com.witcheryport.item.BiomeBookItem.turnTo(player, payload.hand(), payload.biome()));
            }
        });
        event.registrar(VERSION).playToClient(LocatorTargetsPayload.TYPE, LocatorTargetsPayload.CODEC, (payload, context) ->
                context.enqueueWork(() -> com.witcheryport.item.PlayerCompassItem.accept(payload.targets(), context.player().level().getGameTime())));
        event.registrar(VERSION).playToClient(RemoteViewPayload.TYPE, RemoteViewPayload.CODEC);
    }
}
