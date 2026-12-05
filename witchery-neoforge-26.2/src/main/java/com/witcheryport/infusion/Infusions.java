package com.witcheryport.infusion;

import java.util.function.Supplier;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.witcheryport.Witchery;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * The infusion a player carries: which kind (legacy ids kept) and how many charges of it are left. Charges are spent by
 * the infusion's powers and refilled by the recharge rite.
 */
public final class Infusions {
    public static final int NONE = 0;
    public static final int LIGHT = 1;
    public static final int OVERWORLD = 2;
    public static final int OTHERWHERE = 3;
    public static final int INFERNAL = 4;

    public record State(int id, int charges, int max) {
        public static final State EMPTY = new State(NONE, 0, 0);
        public static final MapCodec<State> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.INT.optionalFieldOf("id", NONE).forGetter(State::id),
                Codec.INT.optionalFieldOf("charges", 0).forGetter(State::charges),
                Codec.INT.optionalFieldOf("max", 0).forGetter(State::max)).apply(i, State::new));
    }

    public static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, Witchery.MODID);

    public static final Supplier<AttachmentType<State>> STATE = ATTACHMENTS.register("infusion",
            () -> AttachmentType.<State>builder(() -> State.EMPTY).serialize(State.CODEC).sync(net.minecraft.network.codec.ByteBufCodecs.fromCodecWithRegistries(State.CODEC.codec())).copyOnDeath().build());

    private Infusions() {
    }

    public static State get(Player player) {
        return player.getData(STATE.get());
    }

    public static int id(Player player) {
        return get(player).id();
    }

    public static int charges(Player player) {
        return get(player).charges();
    }

    /** Gives the player a fresh infusion of the given kind, replacing any other, filled to {@code charges}. */
    public static void infuse(Player player, int id, int charges) {
        player.setData(STATE.get(), new State(id, charges, charges));
        announce(player);
    }

    /** Adds charges up to the player's maximum; returns whether anything was added. */
    public static boolean recharge(Player player, int amount) {
        State state = get(player);
        if (state.id() == NONE || state.charges() >= state.max()) {
            return false;
        }
        player.setData(STATE.get(), new State(state.id(), Math.min(state.charges() + amount, state.max()), state.max()));
        announce(player);
        return true;
    }

    /**
     * Spends charges for a power. Creative players spend nothing. Tells the player why it failed when
     * {@code showMessages} is set.
     */
    public static boolean acquire(Player player, int id, int cost, boolean showMessages) {
        State state = get(player);
        if (state.id() == NONE || state.id() != id) {
            if (showMessages) {
                overlay(player, Component.translatable("witchery.infuse.infusionrequired").withStyle(net.minecraft.ChatFormatting.RED));
            }
            return false;
        }
        if (player.getAbilities().instabuild) {
            return true;
        }
        if (state.charges() < cost) {
            if (showMessages) {
                overlay(player, Component.translatable("witchery.infuse.nocharges").withStyle(net.minecraft.ChatFormatting.RED));
            }
            return false;
        }
        player.setData(STATE.get(), new State(state.id(), state.charges() - cost, state.max()));
        return true;
    }

    public static void clear(Player player) {
        player.setData(STATE.get(), State.EMPTY);
    }

    /** Removes a fraction of maximum infusion energy, up to the charges currently available. */
    public static void drain(Player player, float fraction) {
        State state = get(player);
        if (state.charges() > 0) {
            int reduction = Math.max((int) (state.max() * fraction), 1);
            player.setData(STATE.get(), new State(state.id(), Math.max(0, state.charges() - reduction), state.max()));
        }
    }

    private static void announce(Player player) {
        if (player instanceof ServerPlayer serverPlayer) {
            State state = get(player);
            overlay(serverPlayer, Component.translatable("witchery.infuse.charges", state.charges(), state.max()));
            serverPlayer.level().playSound(null, serverPlayer.blockPosition(), SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.PLAYERS, 0.6F, 1.5F);
        }
    }

    /** Shows a line above the hotbar. */
    public static void message(Player player, Component message) {
        overlay(player, message);
    }

    private static void overlay(Player player, Component message) {
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.sendSystemMessage(message, true);
        }
    }
}
