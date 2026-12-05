package com.witcheryport.network;

import com.witcheryport.Witchery;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Client to server: the player pressed the key that cycles their vampire power. */
public record CyclePowerPayload() implements CustomPacketPayload {
    public static final Type<CyclePowerPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Witchery.MODID, "cycle_power"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CyclePowerPayload> CODEC = StreamCodec.unit(new CyclePowerPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
