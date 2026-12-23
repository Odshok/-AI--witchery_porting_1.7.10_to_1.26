package com.witcheryport.item;

import java.util.Comparator;
import java.util.Locale;
import java.util.function.Supplier;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.witcheryport.Witchery;
import com.witcheryport.block.VoidBrambleBlock;
import com.witcheryport.infusion.Infusions;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryDimensions;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.ritual.rite.MiscRites;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import org.jspecify.annotations.Nullable;

/** The ruby slippers' spoken return spell and its two independent cooldowns. */
@EventBusSubscriber(modid = Witchery.MODID)
public final class RubySlippers {
    private static final long WAYSTONE_COOLDOWN = 60_000L;
    private static final long HOME_COOLDOWN = 1_800_000L;
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Witchery.MODID);

    private record Cooldowns(long waystone, long home) {
        private static final Codec<Cooldowns> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.LONG.optionalFieldOf("waystone", 0L).forGetter(Cooldowns::waystone),
                Codec.LONG.optionalFieldOf("home", 0L).forGetter(Cooldowns::home)).apply(instance, Cooldowns::new));
    }

    private static final Supplier<AttachmentType<Cooldowns>> COOLDOWNS = ATTACHMENTS.register("ruby_slippers",
            () -> AttachmentType.builder(() -> new Cooldowns(0, 0)).serialize(Cooldowns.CODEC.fieldOf("cooldowns")).copyOnDeath().build());

    private RubySlippers() {
    }

    @SubscribeEvent
    static void onChat(ServerChatEvent event) {
        ServerPlayer player = event.getPlayer();
        if (!WitchClothesEvents.wears(player, EquipmentSlot.FEET, "rubyslippers") || player.isSpectator()
                || player.level().dimension().equals(WitcheryDimensions.SPIRIT_WORLD)) {
            return;
        }
        String words = event.getRawText().strip().toLowerCase(Locale.ROOT).replace("'", "").replace("’", "")
                .replaceFirst("[.!?]+$", "");
        if (!words.equals("theres no place like home") && !words.equals("нет места лучше, чем дом")) {
            return;
        }
        event.setCanceled(true);
        returnHome(player);
    }

    private static void returnHome(ServerPlayer player) {
        ServerLevel level = player.level();
        ItemEntity waystone = level.getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(3.0),
                        item -> item.getItem().is(WitcheryItems.ALL.get("ingredient_waystonebound").get()))
                .stream().min(Comparator.comparingDouble(player::distanceToSqr)).orElse(null);
        Cooldowns cooldowns = player.getData(COOLDOWNS);
        long now = System.currentTimeMillis();
        if (waystone != null) {
            if (onCooldown(player, cooldowns.waystone + WAYSTONE_COOLDOWN - now, false)) {
                return;
            }
            Destination destination = waystoneDestination(level, waystone);
            if (destination == null || !travel(player, destination, level == destination.level ? 40 : 80, true)) {
                return;
            }
            waystone.getItem().shrink(1);
            if (waystone.getItem().isEmpty()) {
                waystone.discard();
            } else {
                waystone.setItem(waystone.getItem().copy());
            }
            player.setData(COOLDOWNS, new Cooldowns(now, cooldowns.home));
        } else if (!onCooldown(player, cooldowns.home + HOME_COOLDOWN - now, true)) {
            TeleportTransition spawn = player.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.DO_NOTHING);
            Destination destination = new Destination(spawn.newLevel(), spawn.position());
            if (travel(player, destination, level == destination.level ? 80 : 120, false)) {
                player.setData(COOLDOWNS, new Cooldowns(cooldowns.waystone, now));
            }
        }
    }

    private record Destination(ServerLevel level, Vec3 position) {
    }

    private static @Nullable Destination waystoneDestination(ServerLevel level, ItemEntity waystone) {
        var stack = waystone.getItem();
        var location = stack.get(WitcheryComponents.BOUND_LOCATION.get());
        if (location != null) {
            ServerLevel destination = level.getServer().getLevel(location.dimension());
            return destination == null ? null : new Destination(destination, Vec3.atBottomCenterOf(location.pos()));
        }
        var bound = stack.get(WitcheryComponents.BOUND_ENTITY.get());
        var target = bound == null ? null : Taglocks.find(level.getServer(), bound.id());
        if (target == null || !target.isAlive() || !(target.level() instanceof ServerLevel destination)) {
            return null;
        }
        return new Destination(destination, target.position());
    }

    private static boolean travel(ServerPlayer player, Destination destination, int cost, boolean usingWaystone) {
        if (WitcheryDimensions.blocksWaystone(player.level(), destination.level)) {
            player.sendSystemMessage(Component.translatable("witchery.ruby_slippers.blocked").withStyle(ChatFormatting.RED));
            return false;
        }
        var previous = Infusions.get(player);
        if (!Infusions.acquire(player, previous.id(), cost, true)) {
            return false;
        }
        boolean success = usingWaystone && player.getRandom().nextInt(100) == 0
                && VoidBrambleBlock.teleportRandomly(player.level(), player.blockPosition(), player, 500);
        if (!success) {
            // Allow a small vertical correction for safe waystone landings and for a spawn block changed since binding.
            for (int dy = 0; dy <= 2; dy++) {
                Vec3 position = destination.position.add(0, dy, 0);
                BlockPos block = BlockPos.containing(position);
                if (!destination.level.isInWorldBounds(block) || !destination.level.getWorldBorder().isWithinBounds(block)) {
                    continue;
                }
                destination.level.getChunk(block);
                if (destination.level.noCollision(player, player.getBoundingBox().move(position.subtract(player.position())))
                        && MiscRites.teleport(player, destination.level, position)) {
                    return true;
                }
            }
            player.setData(Infusions.STATE.get(), previous);
            player.sendSystemMessage(Component.translatable("witchery.ruby_slippers.blocked").withStyle(ChatFormatting.RED));
        }
        return success;
    }

    private static boolean onCooldown(ServerPlayer player, long remaining, boolean creativeExempt) {
        if (remaining <= 0 || creativeExempt && player.isCreative()) {
            return false;
        }
        player.sendSystemMessage(Component.translatable("witchery.ruby_slippers.cooldown", Math.max(1, (remaining + 59_999) / 60_000))
                .withStyle(ChatFormatting.RED));
        return true;
    }
}
