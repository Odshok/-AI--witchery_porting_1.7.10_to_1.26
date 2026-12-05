package com.witcheryport.coven;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.witcheryport.Witchery;

import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** The coven of a player: up to six witches who stand with them at a circle and strengthen the rituals performed there. */
public final class Coven {
    public static final int MAX_SIZE = 6;

    /** A witch of the coven: her name (also her entity name) and her skin. */
    public record Member(String name, int skin) {
        public static final Codec<Member> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("name").forGetter(Member::name),
                Codec.INT.fieldOf("skin").forGetter(Member::skin)).apply(i, Member::new));
    }

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Witchery.MODID);

    private static final Codec<List<Member>> MEMBERS_CODEC = Member.CODEC.listOf();

    public static final Supplier<AttachmentType<List<Member>>> MEMBERS = ATTACHMENTS.register("coven",
            () -> AttachmentType.<List<Member>>builder(() -> new ArrayList<>()).serialize(MEMBERS_CODEC.fieldOf("members")).copyOnDeath().build());

    private Coven() {
    }

    public static List<Member> members(Player player) {
        return player.getData(MEMBERS.get());
    }

    public static int size(Player player) {
        return members(player).size();
    }


    public static boolean isFull(Player player) {
        return size(player) >= MAX_SIZE;
    }

    /** Adds a witch to the coven; false if she is already in it (by name) or the coven is full. */
    public static boolean add(Player player, Member member) {
        List<Member> list = new ArrayList<>(members(player));
        if (list.size() >= MAX_SIZE || list.stream().anyMatch(existing -> existing.name().equalsIgnoreCase(member.name()))) {
            return false;
        }
        list.add(member);
        player.setData(MEMBERS.get(), list);
        return true;
    }

    public static void remove(Player player, String name) {
        List<Member> list = new ArrayList<>(members(player));
        if (list.removeIf(existing -> existing.name().equalsIgnoreCase(name))) {
            player.setData(MEMBERS.get(), list);
        }
    }
}
