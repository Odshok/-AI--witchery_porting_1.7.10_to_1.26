package com.witcheryport.brew;

import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** The ingredients (as action keys, in the order they went in) and the colour of a brew: what a brew bottle and a cauldron carry. */
public record BrewData(List<String> items, int color) {
    public static final BrewData EMPTY = new BrewData(List.of(), 0);

    public static final Codec<BrewData> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.listOf().fieldOf("items").forGetter(BrewData::items),
            Codec.INT.optionalFieldOf("color", 0).forGetter(BrewData::color)).apply(i, BrewData::new));

    public static final StreamCodec<RegistryFriendlyByteBuf, BrewData> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), BrewData::items,
            ByteBufCodecs.VAR_INT, BrewData::color,
            BrewData::new);
}
