package com.witcheryport.registry;

import com.witcheryport.Witchery;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/** Keys shared by mechanics that refer to Witchery dimensions. */
public final class WitcheryDimensions {
    public static final ResourceKey<Level> SPIRIT_WORLD = ResourceKey.create(Registries.DIMENSION,
            Identifier.fromNamespaceAndPath(Witchery.MODID, "spiritworld"));

    private WitcheryDimensions() {
    }
}
