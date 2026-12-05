package com.witcheryport.network;

import com.witcheryport.Witchery;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client to server: the player pressed the werewolf shift key (action 0), the howl key (action 1) or the vampire power key (action 2). */
public record WerewolfActionPayload(int action) implements CustomPacketPayload {
    public static final int SHIFT = 0;
    public static final int HOWL = 1;
    public static final int VAMPIRE_USE = 2;

    public static final Type<WerewolfActionPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Witchery.MODID, "werewolf_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, WerewolfActionPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, WerewolfActionPayload::action, WerewolfActionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
