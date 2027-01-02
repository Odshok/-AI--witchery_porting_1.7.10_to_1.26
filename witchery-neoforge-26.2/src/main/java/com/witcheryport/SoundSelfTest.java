package com.witcheryport;

import com.mojang.authlib.GameProfile;
import com.witcheryport.registry.WitcheryEntities;
import com.witcheryport.registry.WitcheryItems;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.PlayerList;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Audio emitted by normal gameplay, captured at the recipients of the vanilla sound packets. */
public final class SoundSelfTest {
    private static final String SCREAM = "witchery:mob.banshee.banshee_scream";
    private static final String CHALK = "witchery:random.chalk";

    private SoundSelfTest() {}

    public static int run(CommandSourceStack source) {
        var level = source.getLevel();
        var at = BlockPos.containing(source.getPosition()).atY(level.getMaxY() - 25);
        if (!level.hasChunksAt(at.offset(-6, 0, -6), at.offset(18, 0, 6))
                || !level.isEmptyBlock(at) || !level.isEmptyBlock(at.above())
                || !level.getEntitiesOfClass(LivingEntity.class, new AABB(at).inflate(6)).isEmpty()) {
            source.sendFailure(Component.literal("Sounds selftest requires loaded, empty sky at " + at));
            return 0;
        }
        var origin = new Vec3(at.getX() + 0.25, at.getY() + 0.125, at.getZ() + 0.75);
        var trigger = new Listener(level, "SoundTrigger", origin.add(2, 0, 0));
        var nearby = new Listener(level, "SoundNearby", origin.add(8, 0, 0));
        var far = new Listener(level, "SoundFar", origin.add(16, 0, 0));
        var listeners = List.of(trigger, nearby, far);
        try {
            var audience = mutableAudience(level.getServer().getPlayerList());
            try {
                audience.addAll(listeners);
                level.addNewPlayer(trigger);
                scream(level, origin, listeners);
                chalk(level, at, listeners);
            } finally {
                audience.removeAll(listeners);
                if (level.players().contains(trigger)) level.removePlayerImmediately(trigger, Entity.RemovalReason.DISCARDED);
            }
            String result = "Sounds selftest passed (banshee and chalk, position, channel, range and one packet per event)";
            Witchery.LOGGER.info(result);
            source.sendSuccess(() -> Component.literal(result), false);
            return 1;
        } catch (Exception error) {
            Witchery.LOGGER.error("Sounds selftest failed", error);
            source.sendFailure(Component.literal("Sounds selftest failed: " + error.getMessage()));
            return 0;
        }
    }

    private static void scream(ServerLevel level, Vec3 origin, List<Listener> listeners) {
        var banshee = WitcheryEntities.BANSHEE.get().create(level, EntitySpawnReason.COMMAND);
        check(banshee != null, "could not create banshee");
        banshee.snapTo(origin);
        banshee.setNoAi(true);
        banshee.setNoGravity(true);
        banshee.setPersistenceRequired();
        try {
            check(level.addFreshEntity(banshee), "could not add banshee");
            // Both the first scream and the periodic timer are due on this tick.
            banshee.tickCount = 300;
            banshee.aiStep();
            expect(listeners, SCREAM, SoundSource.HOSTILE, origin, 1.0F, 0.7F, 1.0F, 1);
            banshee.tickCount = 301;
            banshee.aiStep();
            expect(listeners, SCREAM, SoundSource.HOSTILE, origin, 1.0F, 0.7F, 1.0F, 1);
            banshee.tickCount = 360;
            banshee.aiStep();
            expect(listeners, SCREAM, SoundSource.HOSTILE, origin, 1.0F, 0.7F, 1.0F, 2);
            banshee.setSilent(true);
            banshee.tickCount = 420;
            banshee.aiStep();
            expect(listeners, SCREAM, SoundSource.HOSTILE, origin, 1.0F, 0.7F, 1.0F, 2);
        } finally {
            banshee.discard();
        }
    }

    private static void chalk(ServerLevel level, BlockPos at, List<Listener> listeners) {
        var drawer = listeners.getFirst();
        listeners.getLast().snapTo(Vec3.atCenterOf(at).add(18, 0, 0));
        level.setBlockAndUpdate(at, Blocks.STONE.defaultBlockState());
        var stack = new ItemStack(WitcheryItems.ALL.get("chalkritual").get());
        drawer.setItemInHand(InteractionHand.MAIN_HAND, stack);
        try {
            var hit = new BlockHitResult(Vec3.atCenterOf(at).add(0, 0.5, 0), Direction.UP, at, false);
            stack.getItem().useOn(new UseOnContext(drawer, InteractionHand.MAIN_HAND, hit));
            check(!level.isEmptyBlock(at.above()), "chalk did not draw a glyph");
            expect(listeners, CHALK, SoundSource.BLOCKS, Vec3.atCenterOf(at), 1.0F, 1.0F, 1.0F, 1);
            var invalid = new BlockHitResult(Vec3.atCenterOf(at), Direction.NORTH, at, false);
            stack.getItem().useOn(new UseOnContext(drawer, InteractionHand.MAIN_HAND, invalid));
            expect(listeners, CHALK, SoundSource.BLOCKS, Vec3.atCenterOf(at), 1.0F, 1.0F, 1.0F, 1);
        } finally {
            level.removeBlock(at.above(), false);
            level.removeBlock(at, false);
        }
    }

    private static void expect(List<Listener> listeners, String event, SoundSource source, Vec3 at,
            float volume, float minPitch, float maxPitch, int nearbyCount) {
        for (var listener : listeners) {
            var packets = listener.sounds.stream()
                    .filter(packet -> packet.getSound().value().location().toString().equals(event)).toList();
            int expected = listener == listeners.getLast() ? 0 : nearbyCount;
            check(packets.size() == expected, event + " sent " + packets.size() + " times to " + listener.getGameProfile().name());
            for (var packet : packets) {
                check(packet.getSource() == source, event + " played in the wrong channel");
                check(packet.getVolume() == volume && packet.getPitch() >= minPitch && packet.getPitch() <= maxPitch,
                        event + " volume or pitch did not match");
                check(packet.getX() == at.x && packet.getY() == at.y && packet.getZ() == at.z,
                        event + " played at the wrong position");
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static List<ServerPlayer> mutableAudience(PlayerList playerList) throws ReflectiveOperationException {
        // PlayerList exposes an unmodifiable list; add fixture listeners without real login or player saves.
        var field = PlayerList.class.getDeclaredField("players");
        field.setAccessible(true);
        return (List<ServerPlayer>) field.get(playerList);
    }

    private static void check(boolean passed, String message) {
        if (!passed) throw new IllegalStateException(message);
    }

    private static final class Listener extends FakePlayer {
        private final List<ClientboundSoundPacket> sounds = new ArrayList<>();

        Listener(ServerLevel level, String name, Vec3 position) {
            super(level, new GameProfile(UUID.randomUUID(), name));
            snapTo(position);
            setInvulnerable(true);
            connection = new ServerGamePacketListenerImpl(level.getServer(), new net.minecraft.network.Connection(PacketFlow.SERVERBOUND), this,
                    CommonListenerCookie.createInitial(getGameProfile(), false)) {
                @Override public void send(Packet<?> packet) {
                    if (packet instanceof ClientboundSoundPacket sound) sounds.add(sound);
                }

                @Override public void send(Packet<?> packet, io.netty.channel.ChannelFutureListener listener) {
                    send(packet);
                }
            };
            connection.markClientLoaded();
        }
    }
}
