package com.witcheryport.network;

import java.util.AbstractList;
import java.util.List;

import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.neoforged.neoforge.network.connection.ConnectionType;

/** NeoForge reads this list in its main-thread recipe handler, after the tag update has run. */
public final class DeferredRecipeList extends AbstractList<RecipeHolder<?>> {
    private final StreamCodec<RegistryFriendlyByteBuf, List<RecipeHolder<?>>> codec;
    private final RegistryAccess registries;
    private final ConnectionType connection;
    private byte[] bytes;
    private List<RecipeHolder<?>> recipes;

    private DeferredRecipeList(StreamCodec<RegistryFriendlyByteBuf, List<RecipeHolder<?>>> codec,
                               RegistryFriendlyByteBuf buf) {
        this.codec = codec;
        registries = buf.registryAccess();
        connection = buf.getConnectionType();
        // The recipe list is the final field in the payload. Copy it out of Netty's packet buffer.
        bytes = new byte[buf.readableBytes()];
        buf.readBytes(bytes);
    }

    public static StreamCodec<RegistryFriendlyByteBuf, List<RecipeHolder<?>>> wrap(
            StreamCodec<RegistryFriendlyByteBuf, List<RecipeHolder<?>>> codec) {
        return StreamCodec.of(codec::encode, buf -> new DeferredRecipeList(codec, buf));
    }

    @Override
    public RecipeHolder<?> get(int index) {
        return decoded().get(index);
    }

    @Override
    public int size() {
        return decoded().size();
    }

    private List<RecipeHolder<?>> decoded() {
        if (recipes == null) {
            var buf = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(bytes), registries, connection);
            try {
                var decoded = codec.decode(buf);
                if (buf.isReadable()) throw new IllegalStateException("Trailing bytes in NeoForge recipe content");
                recipes = decoded;
                bytes = null;
            } finally {
                buf.release();
            }
        }
        return recipes;
    }
}
