package com.witcheryport.network;

import com.witcheryport.Witchery;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.biome.Biome;

/** Client to server: the page the player left the book of biomes open on (legacy PacketItemUpdate). */
public record BiomePagePayload(InteractionHand hand, ResourceKey<Biome> biome) implements CustomPacketPayload {
    public static final Type<BiomePagePayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Witchery.MODID, "biome_page"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BiomePagePayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL.map(offHand -> offHand ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND,
                    hand -> hand == InteractionHand.OFF_HAND), BiomePagePayload::hand,
            ResourceKey.streamCodec(Registries.BIOME), BiomePagePayload::biome,
            BiomePagePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
