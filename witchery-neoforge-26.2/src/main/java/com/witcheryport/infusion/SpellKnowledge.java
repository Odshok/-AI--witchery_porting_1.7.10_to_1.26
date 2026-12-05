package com.witcheryport.infusion;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

import com.mojang.serialization.Codec;
import com.witcheryport.Witchery;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** The soul brews teach a symbol permanently. Values are the first tick on which it can be cast again. */
public final class SpellKnowledge {
    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Witchery.MODID);
    private static final Supplier<AttachmentType<Map<String, Long>>> KNOWN = ATTACHMENTS.register("spell_knowledge",
            () -> AttachmentType.<Map<String, Long>>builder(Map::of)
                    .serialize(Codec.unboundedMap(Codec.STRING, Codec.LONG).fieldOf("known")).copyOnDeath().build());

    private SpellKnowledge() {
    }

    public static void learn(ServerPlayer player, String spell) {
        if (!knows(player, spell)) {
            update(player, spell, 0);
        }
    }

    static boolean knows(ServerPlayer player, String spell) {
        return player.getData(KNOWN).containsKey(spell);
    }

    static long remaining(ServerPlayer player, String spell) {
        return player.getData(KNOWN).getOrDefault(spell, 0L) - time(player);
    }

    static void cooldown(ServerPlayer player, String spell, int ticks) {
        if (!player.isCreative()) {
            update(player, spell, time(player) + ticks);
        }
    }

    private static long time(ServerPlayer player) {
        return player.level().getServer().overworld().getGameTime();
    }

    private static void update(ServerPlayer player, String spell, long readyAt) {
        var newKnowledge = new HashMap<>(player.getData(KNOWN));
        newKnowledge.put(spell, readyAt);
        player.setData(KNOWN, Map.copyOf(newKnowledge));
    }
}
