package com.witcheryport.registry;

import com.witcheryport.Witchery;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/** Keys shared by mechanics that refer to Witchery dimensions. */
public final class WitcheryDimensions {
    public static final ResourceKey<Level> TORMENT = ResourceKey.create(Registries.DIMENSION,
            Identifier.fromNamespaceAndPath(Witchery.MODID, "torment"));
    public static final ResourceKey<Level> SPIRIT_WORLD = ResourceKey.create(Registries.DIMENSION,
            Identifier.fromNamespaceAndPath(Witchery.MODID, "spiritworld"));
    public static final ResourceKey<Level> MIRROR = ResourceKey.create(Registries.DIMENSION,
            Identifier.fromNamespaceAndPath(Witchery.MODID, "mirror"));

    /** Bound waystones can travel within these dimensions, but cannot cross their boundaries. */
    public static boolean blocksWaystone(Level from, Level to) {
        return (from.dimension() == SPIRIT_WORLD) != (to.dimension() == SPIRIT_WORLD)
                || (from.dimension() == MIRROR) != (to.dimension() == MIRROR);
    }

    private WitcheryDimensions() {
    }
}
