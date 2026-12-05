package com.witcheryport.poppet;

import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The poppet shelf compass (legacy ItemPoppetShelfCompass): its needle shows how near the closest loaded poppet shelf
 * is, in six stages (0: none within 128 blocks; then 128, 64, 32, 16 and 8 blocks). Each side of the game remembers
 * the shelves whose block entities it has loaded; the client reads them for the item model property
 * {@code witchery:shelf_distance}.
 */
public final class ShelfCompass {
    /** Squared horizontal distances of stages 5 down to 1 (8, 16, 32, 64, 128 blocks). */
    private static final double[] LIMITS = {64.0, 256.0, 1024.0, 4096.0, 16384.0};
    private static final Map<Level, Set<BlockPos>> LOADED = new WeakHashMap<>();

    private ShelfCompass() {
    }

    public static synchronized void loaded(Level level, BlockPos pos) {
        LOADED.computeIfAbsent(level, l -> new HashSet<>()).add(pos.immutable());
    }

    public static synchronized void unloaded(Level level, BlockPos pos) {
        Set<BlockPos> set = LOADED.get(level);
        if (set != null) {
            set.remove(pos);
        }
    }

    /** The shelves loaded in this level, as a copy. */
    public static synchronized Set<BlockPos> shelves(Level level) {
        Set<BlockPos> set = LOADED.get(level);
        return set == null ? Collections.emptySet() : Set.copyOf(set);
    }

    /** The compass stage at {@code at}: 5 within 8 blocks of a shelf down to 0 beyond 128 or with none loaded. */
    public static int stage(Level level, Vec3 at) {
        double closest = Double.MAX_VALUE;
        for (BlockPos pos : shelves(level)) {
            // legacy: the shelf's corner, at the holder's own height (horizontal distance)
            double dx = pos.getX() - at.x;
            double dz = pos.getZ() - at.z;
            closest = Math.min(closest, dx * dx + dz * dz);
        }
        return stage(closest);
    }

    public static int stage(double distanceSq) {
        for (int i = 0; i < LIMITS.length; i++) {
            if (distanceSq < LIMITS[i]) {
                return 5 - i;
            }
        }
        return 0;
    }
}
