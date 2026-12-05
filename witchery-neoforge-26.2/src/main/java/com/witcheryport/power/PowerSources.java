package com.witcheryport.power;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import com.witcheryport.block.entity.AltarBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Per-level registry of altar cores, used by the kettle, rituals and spells to draw magical power. */
public final class PowerSources {
    private static final Map<Level, Set<BlockPos>> SOURCES = new ConcurrentHashMap<>();

    private PowerSources() {
    }

    public static void register(Level level, BlockPos pos) {
        SOURCES.computeIfAbsent(level, l -> ConcurrentHashMap.newKeySet()).add(pos.immutable());
    }

    public static void remove(Level level, BlockPos pos) {
        Set<BlockPos> set = SOURCES.get(level);
        if (set != null) {
            set.remove(pos);
        }
    }

    public static void clear(Level level) {
        SOURCES.remove(level);
        NULL_SOURCES.remove(level);
    }

    /** Void brambles: no circle within {@link #NULL_RANGE} blocks of one can start a ritual (legacy INullSource). */
    private static final Map<Level, Set<BlockPos>> NULL_SOURCES = new ConcurrentHashMap<>();
    public static final double NULL_RANGE = 32.0;

    public static void registerNull(Level level, BlockPos pos) {
        NULL_SOURCES.computeIfAbsent(level, l -> ConcurrentHashMap.newKeySet()).add(pos.immutable());
    }

    public static void removeNull(Level level, BlockPos pos) {
        Set<BlockPos> set = NULL_SOURCES.get(level);
        if (set != null) {
            set.remove(pos);
        }
    }

    public static boolean isAreaNulled(Level level, BlockPos pos) {
        Set<BlockPos> set = NULL_SOURCES.get(level);
        return set != null && set.stream().anyMatch(source -> source.distSqr(pos) < NULL_RANGE * NULL_RANGE);
    }

    /** Altar cores whose range covers {@code pos}, nearest first. */
    public static List<AltarBlockEntity> inRange(Level level, BlockPos pos) {
        List<AltarBlockEntity> found = new ArrayList<>();
        Set<BlockPos> set = SOURCES.get(level);
        if (set == null) {
            return found;
        }
        for (BlockPos sourcePos : set) {
            BlockEntity be = level.getBlockEntity(sourcePos);
            if (be instanceof AltarBlockEntity altar && altar.isCore()) {
                double range = altar.getRange();
                if (sourcePos.distSqr(pos) <= range * range) {
                    found.add(altar);
                }
            }
        }
        found.sort((a, b) -> Double.compare(a.getBlockPos().distSqr(pos), b.getBlockPos().distSqr(pos)));
        return found;
    }

    /** Power currently stored in the nearest altar in range, or -1 when there is none. */
    public static float currentPowerNear(Level level, BlockPos pos) {
        List<AltarBlockEntity> sources = inRange(level, pos);
        return sources.isEmpty() ? -1.0F : sources.get(0).getPower();
    }

    /** Takes {@code amount} power from the nearest altar in range that can pay it. */
    public static boolean consume(Level level, BlockPos pos, float amount) {
        for (AltarBlockEntity altar : inRange(level, pos)) {
            if (altar.consumePower(amount)) {
                return true;
            }
        }
        return false;
    }
}
