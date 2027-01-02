package com.witcheryport.network;

import java.util.List;
import java.util.UUID;

import com.witcheryport.Witchery;
import com.witcheryport.book.GuideBook;

import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

public final class GuideBookPayload {
    private GuideBookPayload() {}

    public record Open(UUID session, int slot, Component title, Identifier section, Identifier bookmark,
                       List<GuideBook.Page> pages, List<GuideBook.Page> references) implements CustomPacketPayload {
        public Open(UUID session, int slot, Component title, Identifier section, Identifier bookmark, List<GuideBook.Page> pages) {
            this(session, slot, title, section, bookmark, pages, List.of());
        }
        public static final Type<Open> TYPE = new Type<>(id("guide_open"));
        private static final StreamCodec<RegistryFriendlyByteBuf, GuideBook.Page> PAGE = StreamCodec.composite(
                Identifier.STREAM_CODEC, GuideBook.Page::key,
                ComponentSerialization.STREAM_CODEC, GuideBook.Page::title,
                ComponentSerialization.STREAM_CODEC, GuideBook.Page::text,
                ItemStack.STREAM_CODEC.apply(ByteBufCodecs.list(8)), GuideBook.Page::items,
                ItemStack.STREAM_CODEC.apply(ByteBufCodecs.list(8)), GuideBook.Page::results,
                ByteBufCodecs.VAR_INT, GuideBook.Page::ringLayout,
                GuideBook.Page::new);
        public static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, Open::session,
                ByteBufCodecs.VAR_INT, Open::slot,
                ComponentSerialization.STREAM_CODEC, Open::title,
                Identifier.STREAM_CODEC, Open::section,
                Identifier.STREAM_CODEC, Open::bookmark,
                PAGE.apply(ByteBufCodecs.list(128)), Open::pages,
                PAGE.apply(ByteBufCodecs.list(8)), Open::references,
                Open::new);

        @Override
        public Type<Open> type() {
            return TYPE;
        }
    }

    public record Close(UUID session, int slot, Identifier bookmark) implements CustomPacketPayload {
        public static final Type<Close> TYPE = new Type<>(id("guide_close"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Close> CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, Close::session,
                ByteBufCodecs.VAR_INT, Close::slot,
                Identifier.STREAM_CODEC, Close::bookmark,
                Close::new);

        @Override
        public Type<Close> type() {
            return TYPE;
        }
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Witchery.MODID, path);
    }
}
