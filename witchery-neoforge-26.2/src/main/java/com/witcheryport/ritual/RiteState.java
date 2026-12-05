package com.witcheryport.ritual;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.witcheryport.Witchery;

import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.entity.item.ItemExpireEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * Small pieces of player and item state that rituals read and write: the manifest duration set by the manifest rite,
 * the vampire level the cure rite resets, and the items the prior incarnation rite recovers (a dead player's drops that
 * despawn are remembered, with where the player died).
 */
@EventBusSubscriber(modid = Witchery.MODID)
public final class RiteState {
    private static final ResourceKey<Level> SPIRIT_WORLD = ResourceKey.create(Registries.DIMENSION,
            Identifier.fromNamespaceAndPath(Witchery.MODID, "spiritworld"));
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Witchery.MODID);

    /** Seconds of manifestation the player was granted by the manifest rite. */
    public static final Supplier<AttachmentType<Integer>> MANIFEST = ATTACHMENTS.register("manifest",
            () -> AttachmentType.<Integer>builder(() -> 0).serialize(Codec.INT.fieldOf("ticks")).build());

    public static final Supplier<AttachmentType<Boolean>> MANIFEST_GHOST = ATTACHMENTS.register("manifest_ghost",
            () -> AttachmentType.<Boolean>builder(() -> false).serialize(Codec.BOOL.fieldOf("ghost")).build());

    private static final Supplier<AttachmentType<Boolean>> MANIFEST_SKIP = ATTACHMENTS.register("manifest_skip",
            () -> AttachmentType.<Boolean>builder(() -> false).serialize(Codec.BOOL.fieldOf("skip")).build());

    public static void keepManifestation(ServerPlayer player) {
        if (player.hasData(MANIFEST_GHOST) && player.getData(MANIFEST_GHOST)
                && player.hasData(MANIFEST) && !player.hasData(MANIFEST_SKIP)) {
            player.setData(MANIFEST_SKIP, true);
        }
    }

    /** Applies one five-second reduction and reports when the dream-world transition is due. */
    public static boolean reduceManifestation(ServerPlayer player) {
        if (!player.hasData(MANIFEST_GHOST) || !player.getData(MANIFEST_GHOST)) return false;
        int remaining = player.getData(MANIFEST);
        boolean skip = Boolean.TRUE.equals(player.removeData(MANIFEST_SKIP));
        if (remaining <= 5) {
            player.removeData(MANIFEST);
            return true;
        }
        if (!skip) {
            int next = remaining - 5;
            player.setData(MANIFEST, next);
            if ((next >= 60 && next <= 64) || (next >= 30 && next <= 34) || (next >= 15 && next <= 19)) {
                player.sendSystemMessage(Component.translatable("witchery.rite.manifestation.countdown", next)
                        .withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE));
            }
        }
        return false;
    }

    /** What the prior incarnation rite can give back: despawned death drops and the place of death. */
    public record Prior(List<ItemStack> items, Optional<Vec3> death) {
        public static final Prior EMPTY = new Prior(List.of(), Optional.empty());
        public static final MapCodec<Prior> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                ItemStack.OPTIONAL_CODEC.listOf().optionalFieldOf("items", List.of()).forGetter(Prior::items),
                Vec3.CODEC.optionalFieldOf("death").forGetter(Prior::death)).apply(i, Prior::new));
    }

    public static final Supplier<AttachmentType<Prior>> PRIOR = ATTACHMENTS.register("prior_incarnation",
            () -> AttachmentType.<Prior>builder(() -> Prior.EMPTY).serialize(Prior.CODEC).copyOnDeath().build());

    /** What the keep inventory effect saved from a player who died, until they respawn. */
    public static final Supplier<AttachmentType<List<ItemStack>>> KEPT_INVENTORY = ATTACHMENTS.register("kept_inventory",
            () -> AttachmentType.<List<ItemStack>>builder(() -> List.of()).serialize(ItemStack.OPTIONAL_CODEC.listOf().fieldOf("items")).copyOnDeath().build());

    /** On a dropped item: the player whose death dropped it. */
    public static final Supplier<AttachmentType<Optional<UUID>>> DROP_OWNER = ATTACHMENTS.register("drop_owner",
            () -> AttachmentType.<Optional<UUID>>builder(Optional::empty).serialize(UUIDUtil.CODEC.optionalFieldOf("owner")).build());

    private RiteState() {
    }

    @SubscribeEvent
    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.tickCount % 100 == 0
                && player.hasData(MANIFEST) && !player.level().dimension().equals(SPIRIT_WORLD)) {
            reduceManifestation(player);
        }
    }

    /** A dying player's drops are marked with the player and the place of death is noted; older recoveries are forgotten. */
    @SubscribeEvent
    static void onPlayerDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getDrops().isEmpty()) {
            return;
        }
        for (ItemEntity drop : event.getDrops()) {
            drop.setData(DROP_OWNER.get(), Optional.of(player.getUUID()));
        }
        player.setData(PRIOR.get(), new Prior(List.of(), Optional.of(player.position())));
    }

    /** A marked item that despawns is kept for its owner if they are online. */
    @SubscribeEvent
    static void onItemExpire(ItemExpireEvent event) {
        ItemEntity entity = event.getEntity();
        if (entity.level().isClientSide()) {
            return;
        }
        Optional<UUID> owner = entity.getData(DROP_OWNER.get());
        if (owner.isEmpty() || entity.level().getServer() == null) {
            return;
        }
        ServerPlayer player = entity.level().getServer().getPlayerList().getPlayer(owner.get());
        if (player != null) {
            Prior prior = player.getData(PRIOR.get());
            List<ItemStack> items = new ArrayList<>(prior.items());
            items.add(entity.getItem().copy());
            player.setData(PRIOR.get(), new Prior(items, prior.death()));
        }
    }
}
