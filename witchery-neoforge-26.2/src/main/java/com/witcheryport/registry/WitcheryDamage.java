package com.witcheryport.registry;

import org.jspecify.annotations.Nullable;

import com.witcheryport.Witchery;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;

public final class WitcheryDamage {
    public static final ResourceKey<DamageType> DEMONIC = ResourceKey.create(Registries.DAMAGE_TYPE,
            Identifier.fromNamespaceAndPath(Witchery.MODID, "demonic"));

    private WitcheryDamage() {
    }

    public static DamageSource demonic(ServerLevel level, @Nullable Entity direct, @Nullable Entity owner) {
        return new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(DEMONIC), direct, owner);
    }
}
