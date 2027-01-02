package com.witcheryport.infusion;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.witcheryport.Witchery;

import net.minecraft.core.UUIDUtil;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** The soul brews teach a symbol permanently. Values are the first tick on which it can be cast again. */
public final class SpellKnowledge {
    static final String TORMENTUM = "tormentum";
    private static final int TORMENTUM_COOLDOWN = 36_000;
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

    public static boolean knows(ServerPlayer player, String spell) {
        return player.getData(KNOWN).containsKey(spell);
    }

    static long remaining(ServerPlayer player, String spell) {
        long readyAt = player.getData(KNOWN).getOrDefault(spell, 0L);
        if (spell.equals(TORMENTUM)) {
            readyAt = Math.max(readyAt, TormentCooldowns.get(player.level().getServer()).readyAt(player.getUUID()));
        }
        return readyAt - time(player);
    }

    public record TormentCast(UUID caster, long impactTick) {
        public static final Codec<TormentCast> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                UUIDUtil.CODEC.fieldOf("caster").forGetter(TormentCast::caster),
                Codec.LONG.fieldOf("impact_tick").forGetter(TormentCast::impactTick)
        ).apply(instance, TormentCast::new));
    }

    static TormentCast tormentCast(ServerPlayer player) {
        return new TormentCast(player.getUUID(), time(player));
    }

    public static void cooldown(MinecraftServer server, TormentCast cast) {
        // A later arrival from this impact (even after a restart) has the same impact tick.
        // Ignore impacts that were already in flight when the cooldown began.
        var cooldowns = TormentCooldowns.get(server);
        if (cast.impactTick() < cooldowns.readyAt(cast.caster())) return;
        cooldowns.deadlines.put(cast.caster(), server.overworld().getGameTime() + TORMENTUM_COOLDOWN);
        cooldowns.setDirty();
    }

    private static long time(ServerPlayer player) {
        return player.level().getServer().overworld().getGameTime();
    }

    private static void update(ServerPlayer player, String spell, long readyAt) {
        var newKnowledge = new HashMap<>(player.getData(KNOWN));
        newKnowledge.put(spell, readyAt);
        player.setData(KNOWN, Map.copyOf(newKnowledge));
    }

    /** A transfer can succeed after its caster disconnects. Keep its deadline with the world. */
    private static final class TormentCooldowns extends SavedData {
        private static final Codec<TormentCooldowns> CODEC = Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.LONG)
                .xmap(TormentCooldowns::new, data -> data.deadlines);
        private static final SavedDataType<TormentCooldowns> TYPE = new SavedDataType<>(
                Identifier.fromNamespaceAndPath(Witchery.MODID, "tormentum_cooldowns"),
                () -> new TormentCooldowns(Map.of()), CODEC);

        private final Map<UUID, Long> deadlines;

        private TormentCooldowns(Map<UUID, Long> deadlines) {
            this.deadlines = new HashMap<>(deadlines);
        }

        private static TormentCooldowns get(MinecraftServer server) {
            return server.overworld().getDataStorage().computeIfAbsent(TYPE);
        }

        private long readyAt(UUID caster) {
            return deadlines.getOrDefault(caster, 0L);
        }
    }
}
