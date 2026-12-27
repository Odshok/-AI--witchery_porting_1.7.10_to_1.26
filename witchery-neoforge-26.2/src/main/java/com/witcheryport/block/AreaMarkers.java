package com.witcheryport.block;

import com.witcheryport.Config;
import com.witcheryport.Witchery;
import com.witcheryport.block.entity.AreaMarkerBlockEntity;
import com.witcheryport.registry.WitcheryBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/** Loaded protective markers, indexed by world and chunk, on the server thread. */
@EventBusSubscriber(modid = Witchery.MODID)
public final class AreaMarkers {
    public enum Cause { DIRECTED_CURSE, TELEPORT_PULL, DIRECTED_BREW }

    // Positions only: the values must not retain a level or a block entity.
    private static final Map<ServerLevel, Map<Long, Set<BlockPos>>> INDEX = new WeakHashMap<>();

    private AreaMarkers() {}

    public static boolean isProtected(LivingEntity target, Cause cause) {
        for (AreaMarkerBlockEntity marker : nearby(target)) {
            if (target instanceof Player player && marker.hasKiller(player.getUUID())) continue;
            boolean directed = isDirected(marker.getBlockState());
            if (directed && Config.DECURSE_DIRECTED_ENABLED.get() && cause != Cause.TELEPORT_PULL) return true;
            if (!directed && Config.DECURSE_TELEPORT_PULL_ENABLED.get() && cause != Cause.DIRECTED_CURSE) return true;
        }
        return false;
    }

    /** Called after the cancellable player death hook, with the player credited by the damage source. */
    public static void recordKill(ServerPlayer victim, DamageSource source) {
        if (!(source.getEntity() instanceof Player killer) || killer.getUUID().equals(victim.getUUID())) return;
        // Even disabled markers remember kills in their configured area.
        for (AreaMarkerBlockEntity marker : nearby(killer)) {
            marker.rememberKiller(killer.getUUID());
        }
    }

    public static void register(ServerLevel level, BlockPos pos) {
        INDEX.computeIfAbsent(level, key -> new HashMap<>())
                .computeIfAbsent(ChunkPos.pack(pos), key -> new HashSet<>()).add(pos.immutable());
    }

    public static void unregister(ServerLevel level, BlockPos pos) {
        var chunks = INDEX.get(level);
        if (chunks == null) return;
        long chunk = ChunkPos.pack(pos);
        var positions = chunks.get(chunk);
        if (positions == null) return;
        positions.remove(pos);
        if (positions.isEmpty()) chunks.remove(chunk);
        if (chunks.isEmpty()) INDEX.remove(level);
    }

    private static boolean isDirected(BlockState state) {
        return state.is(WitcheryBlocks.ALL.get("decursedirected").get());
    }

    private static List<AreaMarkerBlockEntity> nearby(LivingEntity target) {
        if (!(target.level() instanceof ServerLevel level)) return List.of();
        var chunks = INDEX.get(level);
        if (chunks == null) return List.of();

        int directedRadius = Config.DECURSE_DIRECTED_PROTECT_RADIUS.get();
        int teleportRadius = Config.DECURSE_TELEPORT_PULL_PROTECT_RADIUS.get();
        int maximum = Math.max(directedRadius, teleportRadius);
        int minX = SectionPos.blockToSectionCoord(Mth.floor(target.getX() - maximum));
        int maxX = SectionPos.blockToSectionCoord(Mth.floor(target.getX() + maximum));
        int minZ = SectionPos.blockToSectionCoord(Mth.floor(target.getZ() - maximum));
        int maxZ = SectionPos.blockToSectionCoord(Mth.floor(target.getZ() + maximum));
        List<AreaMarkerBlockEntity> found = new ArrayList<>();
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                var positions = chunks.get(ChunkPos.pack(x, z));
                if (positions == null) continue;
                LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
                if (chunk == null) continue;
                for (BlockPos pos : List.copyOf(positions)) {
                    BlockState state = chunk.getBlockState(pos);
                    if (!(state.getBlock() instanceof DecurseStatueBlock)) {
                        unregister(level, pos);
                        continue;
                    }
                    int radius = isDirected(state) ? directedRadius : teleportRadius;
                    double dx = target.getX() - pos.getX();
                    double dz = target.getZ() - pos.getZ();
                    if (dx * dx + dz * dz <= radius * radius
                            && chunk.getBlockEntity(pos, LevelChunk.EntityCreationType.IMMEDIATE) instanceof AreaMarkerBlockEntity marker
                            && !marker.isRemoved()) {
                        found.add(marker);
                    }
                }
            }
        }
        return found;
    }

    @SubscribeEvent
    static void chunkLoaded(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        LevelChunk chunk = event.getChunk();
        // Older port worlds may contain the block without its block entity. Inspect only
        // sections with marker states, and defer accessing the world until a query.
        var sections = chunk.getSections();
        for (int i = 0; i < sections.length; i++) {
            var section = sections[i];
            if (!section.maybeHas(state -> state.getBlock() instanceof DecurseStatueBlock)) continue;
            int baseY = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
            for (int y = 0; y < 16; y++) {
                for (int x = 0; x < 16; x++) {
                    for (int z = 0; z < 16; z++) {
                        if (section.getBlockState(x, y, z).getBlock() instanceof DecurseStatueBlock) {
                            register(level, new BlockPos(chunk.getPos().getMinBlockX() + x, baseY + y,
                                    chunk.getPos().getMinBlockZ() + z));
                        }
                    }
                }
            }
        }
    }

    @SubscribeEvent
    static void chunkUnloaded(ChunkEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            var chunks = INDEX.get(level);
            if (chunks != null) {
                chunks.remove(ChunkPos.pack(event.getChunk().getPos().x(), event.getChunk().getPos().z()));
                if (chunks.isEmpty()) INDEX.remove(level);
            }
        }
    }

    @SubscribeEvent
    static void levelUnloaded(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) INDEX.remove(level);
    }

    @SubscribeEvent
    static void serverStopped(ServerStoppedEvent event) {
        INDEX.clear();
    }
}
