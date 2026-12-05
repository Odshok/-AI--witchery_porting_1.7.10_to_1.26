package com.witcheryport.network;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.witcheryport.Witchery;

import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Server to client, twice a second while the player carries a bound player compass: where the compasses' creatures
 * are. A creature missing from the list is out of reach (another dimension, too far, not loaded).
 */
public record LocatorTargetsPayload(List<Target> targets) implements CustomPacketPayload {
    public record Target(UUID id, double x, double z) {
        static final StreamCodec<RegistryFriendlyByteBuf, Target> CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, Target::id, ByteBufCodecs.DOUBLE, Target::x, ByteBufCodecs.DOUBLE, Target::z, Target::new);
    }

    public static final Type<LocatorTargetsPayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Witchery.MODID, "locator_targets"));
    public static final StreamCodec<RegistryFriendlyByteBuf, LocatorTargetsPayload> CODEC = StreamCodec.composite(
            Target.CODEC.apply(ByteBufCodecs.collection(ArrayList::new)), LocatorTargetsPayload::targets, LocatorTargetsPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
