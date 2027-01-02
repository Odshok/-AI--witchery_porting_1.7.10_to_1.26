package com.witcheryport.entity;

import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryDimensions;
import com.witcheryport.Config;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.random.Weighted;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;

@EventBusSubscriber(modid = Witchery.MODID)
public final class WitcheryEntityEvents {
    private WitcheryEntityEvents() {
    }

    @SubscribeEvent
    static void hobgoblinSpawnWeight(LevelEvent.PotentialSpawns event) {
        if (!(event.getLevel() instanceof ServerLevel) || event.getMobCategory() != MobCategory.CREATURE) return;
        int weight = Config.HOBGOBLIN_SPAWN_WEIGHT.get();
        if (weight == Config.HOBGOBLIN_SPAWN_WEIGHT.getDefault()) return;
        for (var entry : java.util.List.copyOf(event.getSpawnerDataList())) {
            if (entry.value().type() == WitcheryEntities.GOBLIN.get()) {
                event.removeSpawnerData(entry);
                event.addSpawnerData(new Weighted<>(entry.value(), weight));
            }
        }
    }

    @SubscribeEvent
    static void spiritSpawns(LevelEvent.PotentialSpawns event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != WitcheryDimensions.SPIRIT_WORLD) return;
        // Restrict natural spawns only. Never delete existing entities when their chunk loads.
        var entries = event.getSpawnerDataList();
        for (int i = entries.size() - 1; i >= 0; i--) {
            var entry = entries.get(i);
            var type = entry.value().type();
            String namespace = BuiltInRegistries.ENTITY_TYPE.getKey(type).getNamespace();
            if (type == EntityTypes.ENDERMAN || !namespace.equals("minecraft") && !namespace.equals(Witchery.MODID)) {
                event.removeSpawnerData(entry);
            }
        }
        if (event.getMobCategory() != MobCategory.AMBIENT) return;
        var biome = level.getBiome(event.getPos());
        if (biome.is(Tags.Biomes.IS_BADLANDS) || biome.is(Tags.Biomes.IS_FOREST) || biome.is(Tags.Biomes.IS_PLAINS)
                || biome.is(Tags.Biomes.IS_MOUNTAIN) || biome.is(Tags.Biomes.IS_HILL) || biome.is(Tags.Biomes.IS_SWAMP)
                || biome.is(Tags.Biomes.IS_SANDY) || biome.is(Tags.Biomes.IS_SNOWY) || biome.is(Tags.Biomes.IS_WASTELAND)) {
            event.addSpawnerData(new Weighted<>(new MobSpawnSettings.SpawnerData(WitcheryEntities.SPIRIT.get(), 2, 5),
                    Config.SPIRIT_SPAWN_WEIGHT.get()));
        }
    }

    @SubscribeEvent
    static void onSpawnPlacements(RegisterSpawnPlacementsEvent event) {
        event.register(WitcheryEntities.SPIRIT.get(), net.minecraft.world.entity.SpawnPlacementTypes.ON_GROUND,
                net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                Spirit::checkSpiritSpawnRules, RegisterSpawnPlacementsEvent.Operation.OR);
        event.register(WitcheryEntities.COVEN_WITCH.get(), net.minecraft.world.entity.SpawnPlacementTypes.ON_GROUND, net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                (type, level, reason, pos, random) -> {
                    if (!net.minecraft.world.entity.Mob.checkMobSpawnRules(type, level, reason, pos, random)) return false;
                    int weight = Config.COVEN_WITCH_SPAWN_WEIGHT.get();
                    return weight == 1 || reason != EntitySpawnReason.NATURAL && reason != EntitySpawnReason.CHUNK_GENERATION
                            || random.nextInt(weight) == 0;
                }, RegisterSpawnPlacementsEvent.Operation.OR);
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
