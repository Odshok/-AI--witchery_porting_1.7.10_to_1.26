package com.witcheryport.werewolf;

import java.util.ArrayList;
import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.witcheryport.entity.HornedHuntsman;
import com.witcheryport.entity.Wolfman;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;

/** Tracks the altar's trials from accepting one through reporting its completion. */
public final class WolfTrials {
    public record Progress(boolean started, int count, List<Long> howledChunks) {
        static final Progress EMPTY = new Progress(false, 0, List.of());
        static final Codec<Progress> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.BOOL.optionalFieldOf("started", false).forGetter(Progress::started),
                Codec.INT.optionalFieldOf("count", 0).forGetter(Progress::count),
                Codec.LONG.listOf().optionalFieldOf("howled_chunks", List.of()).forGetter(Progress::howledChunks))
                .apply(instance, Progress::new));

        public Progress {
            howledChunks = List.copyOf(howledChunks);
        }
    }

    private WolfTrials() {
    }

    public static void start(Player player) {
        WerewolfPlayer.setTrial(player, new Progress(true, 0, List.of()));
    }

    public static int required(int level) {
        return switch (level) {
            case 4, 9 -> 1;
            case 5 -> 10;
            case 6 -> 16;
            case 7 -> 6;
            case 8 -> 30;
            default -> 0;
        };
    }

    private static boolean active(Player player, int level, int form) {
        var state = WerewolfPlayer.get(player);
        return state.level() == level && state.form() == form && state.trial().started();
    }

    private static void advance(Player player) {
        var state = WerewolfPlayer.get(player);
        var quest = state.trial();
        if (quest.count() < required(state.level())) {
            WerewolfPlayer.setTrial(player, new Progress(true, quest.count() + 1, quest.howledChunks()));
        }
    }

    static void onKill(Player player, LivingEntity target, boolean direct) {
        var state = WerewolfPlayer.get(player);
        if (!state.trial().started() || state.trial().count() >= required(state.level())) return;
        boolean wolf = state.form() == WerewolfPlayer.FORM_WOLF;
        boolean qualifies = switch (state.level()) {
            case 4 -> target instanceof HornedHuntsman;
            case 5 -> direct && wolf && !player.onGround() && target instanceof Enemy;
            case 8 -> direct && state.form() == WerewolfPlayer.FORM_WOLFMAN && target.is(EntityTypes.ZOMBIFIED_PIGLIN);
            case 9 -> direct && wolf && (target instanceof Villager || target instanceof Player);
            default -> false;
        };
        if (qualifies) advance(player);
    }

    static boolean howl(ServerPlayer player) {
        if (!active(player, 6, WerewolfPlayer.FORM_WOLF) || !player.level().isDarkOutside()) return false;
        player.level().playSound(null, player.blockPosition(), Wolfman.HOWL, SoundSource.PLAYERS, 1.0F, 1.0F);
        var quest = WerewolfPlayer.get(player).trial();
        long chunk = ChunkPos.pack(player.getBlockX() >> 4, player.getBlockZ() >> 4);
        if (quest.howledChunks().contains(chunk)) {
            player.sendSystemMessage(Component.translatable("witchery.werewolf.chunkvisited"), true);
        } else if (quest.count() < required(6)) {
            var visited = new ArrayList<>(quest.howledChunks());
            visited.add(chunk);
            WerewolfPlayer.setTrial(player, new Progress(true, quest.count() + 1, visited));
        }
        return true;
    }

    static boolean canBefriend(Player player, Wolf wolf) {
        return active(player, 7, WerewolfPlayer.FORM_WOLF) && wolf.isAlive() && !wolf.isTame() && !wolf.isAngry();
    }

    static void befriend(ServerPlayer player, Wolf wolf) {
        if (wolf.getRandom().nextInt(3) == 0) {
            wolf.tame(player);
            wolf.getNavigation().stop();
            wolf.setTarget(null);
            wolf.setOrderedToSit(true);
            wolf.setHealth(wolf.getMaxHealth());
            player.level().broadcastEntityEvent(wolf, (byte) 7);
            advance(player);
        } else {
            player.level().broadcastEntityEvent(wolf, (byte) 6);
            if (wolf.getRandom().nextInt(10) == 0) {
                wolf.setTarget(player);
                wolf.startPersistentAngerTimer();
            }
        }
    }
}
