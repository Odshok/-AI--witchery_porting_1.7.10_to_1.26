package com.witcheryport.entity;

import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryEntities;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;

@EventBusSubscriber(modid = Witchery.MODID)
public final class WitcheryEntityEvents {
    private WitcheryEntityEvents() {
    }

    @SubscribeEvent
    static void onSpawnPlacements(RegisterSpawnPlacementsEvent event) {
        event.register(WitcheryEntities.COVEN_WITCH.get(), net.minecraft.world.entity.SpawnPlacementTypes.ON_GROUND, net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                net.minecraft.world.entity.Mob::checkMobSpawnRules, RegisterSpawnPlacementsEvent.Operation.OR);
        event.register(WitcheryEntities.OWL.get(), net.minecraft.world.entity.SpawnPlacementTypes.ON_GROUND, net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,
                Owl::checkOwlSpawnRules, RegisterSpawnPlacementsEvent.Operation.OR);
        event.register(WitcheryEntities.GOBLIN.get(), net.minecraft.world.entity.SpawnPlacementTypes.ON_GROUND, net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Goblin::checkGoblinSpawnRules, RegisterSpawnPlacementsEvent.Operation.OR);
    }

    @SubscribeEvent
    @SuppressWarnings("unchecked")
    static void onAttributes(EntityAttributeCreationEvent event) {
        WitcheryEntities.LIVING.values().forEach(type -> event.put(type.get(), PlaceholderMob.createAttributes().build()));
        WitcheryEntities.REAL_ATTRIBUTES.forEach((name, attributes) -> {
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.fromNamespaceAndPath(Witchery.MODID, name));
            event.put((EntityType<? extends LivingEntity>) type, attributes.get());
        });
    }
}
