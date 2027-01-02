package com.witcheryport.item;

import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.witcheryport.Config;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryComponents.BoundEntity;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * The creatures a taglock kit, a poppet or another item is bound to (legacy ItemTaglockKit). Index 1 is the creature
 * whose hair the item holds ({@code bound_entity}); index 2 is the second creature of a vampiric poppet ({@code bound_target}).
 */
public final class Taglocks {
    private Taglocks() {
    }

    public static boolean allowCollection(ServerLevel level, Player collector, LivingEntity target) {
        if (!(target instanceof ServerPlayer player) || collector.getUUID().equals(player.getUUID())) return true;
        if (Config.RESTRICT_TAGLOCK_COLLECTION_ON_NON_PVP_SERVERS.get() && !level.isPvpAllowed()
                || Config.RESTRICT_TAGLOCK_COLLECTION_FOR_OPS.get()
                        && level.getServer().getPlayerList().isOp(new NameAndId(player.getGameProfile()))) {
            collector.sendOverlayMessage(Component.translatable("witchery.taglock.restricted"));
            return false;
        }
        return true;
    }

    private static DataComponentType<BoundEntity> component(int index) {
        return index == 2 ? WitcheryComponents.BOUND_TARGET.get() : WitcheryComponents.BOUND_ENTITY.get();
    }

    public static @Nullable BoundEntity get(ItemStack stack, int index) {
        return stack.get(component(index));
    }

    public static boolean has(ItemStack stack, int index) {
        return stack.has(component(index));
    }

    /** Binds (or with null clears) the creature at this index. */
    public static void set(ItemStack stack, int index, @Nullable BoundEntity bound) {
        if (bound == null) {
            stack.remove(component(index));
        } else {
            stack.set(component(index), bound);
        }
    }

    /** True when the item at this index holds the hair of exactly this creature (legacy containsTaglockForEntity). */
    public static boolean isBoundTo(ItemStack stack, Entity entity, int index) {
        BoundEntity bound = get(stack, index);
        return bound != null && bound.id().equals(entity.getUUID());
    }

    /** The name of the bound creature, or an empty string (legacy getBoundEntityDisplayName). */
    public static String name(ItemStack stack, int index) {
        BoundEntity bound = get(stack, index);
        return bound == null ? "" : bound.name();
    }

    /** The bound creature, wherever it is: an online player or a loaded creature in any dimension. */
    public static @Nullable LivingEntity find(MinecraftServer server, @Nullable UUID id) {
        if (id == null) {
            return null;
        }
        ServerPlayer player = server.getPlayerList().getPlayer(id);
        if (player != null) {
            return player;
        }
        for (ServerLevel level : server.getAllLevels()) {
            Entity entity = level.getEntity(id);
            if (entity instanceof LivingEntity living) {
                return living;
            }
        }
        return null;
    }

    /** The creature bound at this index of the item, if it can be found (legacy getBoundEntity). */
    public static @Nullable LivingEntity find(MinecraftServer server, ItemStack stack, int index) {
        BoundEntity bound = get(stack, index);
        return bound == null ? null : find(server, bound.id());
    }
}
