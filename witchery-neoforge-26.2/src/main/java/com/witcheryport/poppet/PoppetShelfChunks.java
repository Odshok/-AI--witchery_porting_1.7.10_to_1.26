package com.witcheryport.poppet;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.witcheryport.Witchery;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.world.chunk.RegisterTicketControllersEvent;
import net.neoforged.neoforge.common.world.chunk.TicketController;

/**
 * A poppet shelf keeps its own chunk loaded (legacy ForgeChunkManager ticket of TileEntityPoppetShelf), so that the
 * poppets on it always protect. The ticket is owned by the shelf's position, kept across restarts by NeoForge, and
 * released only when the shelf is removed; on world load tickets of positions no longer listed in PoppetShelves are
 * dropped.
 */
@EventBusSubscriber(modid = Witchery.MODID)
public final class PoppetShelfChunks {
    public static final TicketController TICKETS = new TicketController(Identifier.fromNamespaceAndPath(Witchery.MODID, "poppet_shelf"),
            (level, helper) -> {
                Set<BlockPos> listed = Set.copyOf(PoppetShelves.get(level).list());
                List<BlockPos> stale = new ArrayList<>();
                for (BlockPos owner : helper.getBlockTickets().keySet()) {
                    if (!listed.contains(owner)) {
                        stale.add(owner);
                    }
                }
                stale.forEach(helper::removeAllTickets);
            });

    private PoppetShelfChunks() {
    }

    @SubscribeEvent
    static void onRegister(RegisterTicketControllersEvent event) {
        event.register(TICKETS);
    }

    /** Keeps the chunk of the shelf at {@code pos} loaded (again: forcing twice is harmless). */
    public static void force(ServerLevel level, BlockPos pos) {
        TICKETS.forceChunk(level, pos, pos.getX() >> 4, pos.getZ() >> 4, true, false);
    }

    /** The shelf at {@code pos} is gone: its chunk may unload again. */
    public static void release(ServerLevel level, BlockPos pos) {
        TICKETS.forceChunk(level, pos, pos.getX() >> 4, pos.getZ() >> 4, false, false);
    }
}
