package com.witcheryport.item;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;

import com.witcheryport.Config;
import com.witcheryport.Witchery;
import com.witcheryport.network.LocatorTargetsPayload;
import com.witcheryport.registry.WitcheryComponents.BoundEntity;
import com.witcheryport.registry.WitcheryDimensions;

import it.unimi.dsi.fastutil.HashCommon;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Player compass (legacy ItemEntityLocator, id playercompass): crafted with a filled taglock kit, its needle points
 * to the creature the taglock came from and spins when that creature cannot be found.
 * DEVIATION (agreed 2026-11-16): the legacy needle only found creatures the client had loaded; here the server sends the
 * holder where the creatures are every {@link #SEND_PERIOD} ticks, within {@code playerCompassRange}.
 */
@EventBusSubscriber(modid = Witchery.MODID)
public class PlayerCompassItem extends Item {
    /** Needle frames besides the unbound one (textures playercompass1..32; 0 is unbound). */
    public static final int FRAMES = 32;
    /** Ticks between position updates sent to a holder (2 a second). */
    public static final int SEND_PERIOD = 10;
    /** Client side: positions older than this many ticks are forgotten, so a compass picked up again spins at first. */
    public static final long FORGET_TICKS = 2 * SEND_PERIOD + 10;

    /** Client side: the last known position of each creature and the client game time it came in. */
    private static final Map<UUID, Known> KNOWN = new ConcurrentHashMap<>();

    private record Known(double x, double z, long at) {
    }

    public PlayerCompassItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
        builder.accept(PoppetItem.bindingLine(stack, false));
    }

    /** The creatures the player's bound compasses point to, in inventory order without repeats. */
    public static Set<UUID> boundIn(ServerPlayer player) {
        Set<UUID> ids = new LinkedHashSet<>();
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            BoundEntity bound = stack.getItem() instanceof PlayerCompassItem ? Taglocks.get(stack, 1) : null;
            if (bound != null) {
                ids.add(bound.id());
            }
        }
        return ids;
    }

    /** ItemEntityLocator also allows a dreamer to locate an Overworld target at 1:1 coordinates, never the reverse. */
    public static List<LocatorTargetsPayload.Target> locate(ServerPlayer player, Set<UUID> ids, double range) {
        List<LocatorTargetsPayload.Target> targets = new ArrayList<>();
        for (UUID id : ids) {
            Entity entity = player.level().getEntity(id);
            if (entity == null && player.level().dimension() == WitcheryDimensions.SPIRIT_WORLD) {
                entity = player.level().getServer().overworld().getEntity(id);
            }
            if (entity != null && entity.isAlive() && entity.distanceToSqr(player) <= range * range) {
                targets.add(new LocatorTargetsPayload.Target(id, entity.getX(), entity.getZ()));
            }
        }
        return targets;
    }

    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.tickCount % SEND_PERIOD == 0) {
            Set<UUID> ids = boundIn(player);
            if (!ids.isEmpty()) {
                PacketDistributor.sendToPlayer(player, new LocatorTargetsPayload(locate(player, ids, Config.PLAYER_COMPASS_RANGE.get())));
            }
        }
    }

    /** Client side: a list of positions came in at client game time {@code now}. */
    public static void accept(List<LocatorTargetsPayload.Target> targets, long now) {
        for (LocatorTargetsPayload.Target target : targets) {
            KNOWN.put(target.id(), new Known(target.x(), target.z(), now));
        }
        KNOWN.values().removeIf(known -> now - known.at() > FORGET_TICKS);
    }

    /**
     * Client side: the needle frame (0 to 32) for a compass held by someone at {@code x}, {@code z} facing {@code yaw}:
     * 0 unbound, 1..32 pointing at the creature, a random frame every {@value #SEND_PERIOD} ticks while it is not found.
     */
    public static int frame(ItemStack stack, double x, double z, float yaw, long now, int seed) {
        BoundEntity bound = Taglocks.get(stack, 1);
        if (bound == null) {
            return 0;
        }
        Known known = KNOWN.get(bound.id());
        if (known == null || now - known.at() > FORGET_TICKS) {
            return 1 + (int) Math.floorMod(HashCommon.mix(now / SEND_PERIOD * 31L + seed + bound.id().getLeastSignificantBits()), (long) FRAMES);
        }
        return needle(known.x() - x, known.z() - z, yaw);
    }

    /** The frame 1..32 that points along dx, dz for a holder facing yaw (legacy ItemEntityLocator.onUpdate). */
    public static int needle(double dx, double dz, float yaw) {
        double turn = -(((yaw % 360.0) - 90.0) * Math.PI / 180.0 - Math.atan2(dz, dx));
        int i = (int) ((turn / (Math.PI * 2.0) + 1.0) * FRAMES) % FRAMES;
        while (i < 0) {
            i = (i + FRAMES) % FRAMES;
        }
        return i + 1;
    }

    /** For tests: forget every known position. */
    public static void forgetAll() {
        KNOWN.clear();
    }

    /** For tests: whether a position for this creature is known. */
    public static boolean knows(@Nullable UUID id) {
        return id != null && KNOWN.containsKey(id);
    }
}
