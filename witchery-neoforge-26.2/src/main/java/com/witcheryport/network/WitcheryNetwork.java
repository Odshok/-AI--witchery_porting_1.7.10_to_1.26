package com.witcheryport.network;

import com.witcheryport.Witchery;
import com.witcheryport.vampire.VampireEvents;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** The mod's packets. */
@EventBusSubscriber(modid = Witchery.MODID)
public final class WitcheryNetwork {
    private static final String VERSION = "1";

    private WitcheryNetwork() {
    }

    @SubscribeEvent
    static void syncRecipes(OnDatapackSyncEvent event) {
        var recipients = event.getRelevantPlayers()
                .filter(player -> NetworkRegistry.hasChannel(player.connection, OvenCataloguePayload.TYPE.id())).toList();
        if (!recipients.isEmpty()) {
            // Send first so JEI can register this catalogue when NeoForge's recipe sync starts it.
            var catalogue = OvenCataloguePayload.from(recipients.getFirst().level());
            recipients.forEach(player -> PacketDistributor.sendToPlayer(player, catalogue));
        }
        // A server recipe snapshot replaces JEI's fallback recipes for every standard category.
        event.sendRecipes(RecipeType.CRAFTING, RecipeType.STONECUTTING, RecipeType.SMELTING,
                RecipeType.SMOKING, RecipeType.BLASTING, RecipeType.CAMPFIRE_COOKING, RecipeType.SMITHING);
    }

    @SubscribeEvent
    static void onRegisterPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar(VERSION).optional().playToClient(OvenCataloguePayload.TYPE, OvenCataloguePayload.CODEC);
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
        event.registrar(VERSION).playToClient(GuideBookPayload.Open.TYPE, GuideBookPayload.Open.CODEC);
        event.registrar(VERSION).playToClient(com.witcheryport.item.CauldronCatalogueLink.TYPE,
                com.witcheryport.item.CauldronCatalogueLink.CODEC);
        event.registrar(VERSION).playToServer(GuideBookPayload.Close.TYPE, GuideBookPayload.Close.CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                com.witcheryport.book.GuideBookItem.close(player, payload);
            }
        });
    }
}
