package com.witcheryport.network;

import com.witcheryport.Witchery;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** A server-selected viewpoint, with zero used to end the view. */
public record RemoteViewPayload(int entityId) implements CustomPacketPayload {
    public static final Type<RemoteViewPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Witchery.MODID, "remote_view"));
    public static final StreamCodec<FriendlyByteBuf, RemoteViewPayload> CODEC =
            StreamCodec.composite(ByteBufCodecs.VAR_INT, RemoteViewPayload::entityId, RemoteViewPayload::new);

    @Override
    public Type<RemoteViewPayload> type() {
        return TYPE;
    }
}
