package com.witcheryport.prediction;

import com.witcheryport.Witchery;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Checks held predictions (legacy Infusion event hooks) and remembers Nether visits for the Nether trip prediction. */
@EventBusSubscriber(modid = Witchery.MODID)
public final class PredictionEvents {
    private PredictionEvents() {
    }

    /** After every other handler, so a blow another mod or a poppet cancels does not count. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            Predictions.onHurt(player, event);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onBlockDrops(BlockDropsEvent event) {
        if (event.getBreaker() instanceof ServerPlayer player) {
            Predictions.onBlockDrops(player, event);
        }
    }

    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.level().getGameTime() % Predictions.TICK_CHECK_PERIOD == 0) {
            if (player.level().dimension() == Level.NETHER) {
                Predictions.setVisitedNether(player);
            }
            Predictions.onTick(player);
        }
    }

    /** Villagers walking to the player they fell for (prediction 9). */
    @SubscribeEvent
    static void onEntityTick(EntityTickEvent.Post event) {
        if (event.getEntity() instanceof Villager villager && !villager.level().isClientSide() && villager.hasData(Predictions.LOVER.get())) {
            PredictionKinds.FallInLove.tickLover(villager);
        }
    }

    @SubscribeEvent
    static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && (event.getTo() == Level.NETHER || event.getFrom() == Level.NETHER)) {
            Predictions.setVisitedNether(player);
        }
    }
}
