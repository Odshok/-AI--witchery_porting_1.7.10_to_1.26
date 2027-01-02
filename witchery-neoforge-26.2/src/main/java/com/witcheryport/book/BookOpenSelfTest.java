package com.witcheryport.book;

import java.util.HashSet;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.network.GuideBookPayload;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryItems;

import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelFutureListener;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.locale.Language;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.common.util.FakePlayer;

public final class BookOpenSelfTest {
    private static final InteractionHand MAIN = InteractionHand.MAIN_HAND;
    private static final InteractionHand OFF = InteractionHand.OFF_HAND;

    private BookOpenSelfTest() {}

    public static int run(CommandSourceStack source) {
        var level = source.getLevel();
        try {
            exercise(level);
            Witchery.LOGGER.info("Books open selftest passed");
            source.sendSuccess(() -> Component.literal("Books open selftest passed"), false);
            return 1;
        } catch (RuntimeException error) {
            Witchery.LOGGER.error("Books open selftest failed", error);
            source.sendFailure(Component.literal("Books open selftest failed: " + error.getMessage()));
            return 0;
        }
    }

    private static void exercise(ServerLevel level) {
        var reader = new Reader(level);
        var plain = new ItemStack(WitcheryItems.ALL.get("ingredient_ashwood").get());
        var first = new ItemStack(WitcheryItems.ALL.get("ingredient_bookoven").get(), 2);
        var second = first.copy();
        var component = WitcheryComponents.GUIDE_BOOKMARK.get();
        reader.setItemInHand(MAIN, plain);
        require(plain.use(level, reader, MAIN) == InteractionResult.PASS && reader.opened == null, "plain ingredient should pass");
        reader.setItemInHand(MAIN, first);
        reader.setItemInHand(OFF, second);

        var open = reader.open(MAIN);
        var contents = open.section();
        require(open.bookmark().equals(contents) && open.pages().size() >= 3, "new book must show the table of contents");
        var ids = new HashSet<Identifier>();
        for (var page : open.pages()) {
            require(ids.add(page.key()) && !page.items().isEmpty() && !page.items().getFirst().isEmpty(), "unique page with a valid icon");
            require(translated(page.title()) && translated(page.text()), "missing translation for " + page.key());
        }
        var heating = open.pages().getFirst().key();
        var funnels = Identifier.fromNamespaceAndPath(Witchery.MODID, "oven/funnels");
        require(reader.close(open, contents) && !first.has(component), "reading without turning must leave the stack untouched");
        require(first.getCount() == 2 && ItemStack.isSameItemSameComponents(first, second), "pristine books must remain stackable");

        var mainOpen = reader.open(MAIN);
        var offOpen = reader.open(OFF);
        require(!reader.close(mainOpen, heating), "a previous session must not overwrite the current book");
        require(!GuideBookItem.close(reader, new GuideBookPayload.Close(offOpen.session(), mainOpen.slot(), funnels)),
                "a packet naming the other hand must be rejected");
        require(reader.close(reader.open(MAIN), heating) && reader.close(reader.open(OFF), funnels), "save both bookmarks");
        require(first.getCount() == 2 && second.getCount() == 2 && !ItemStack.isSameItemSameComponents(first, second),
                "different bookmarks must keep their original counts and stack independently");

        var returned = new Reader(level);
        returned.setItemInHand(MAIN, savedCopy(level, first));
        returned.setItemInHand(OFF, savedCopy(level, second));
        require(returned.open(MAIN).bookmark().equals(heating), "main hand bookmark after loading saved inventory data");
        require(returned.open(OFF).bookmark().equals(funnels), "offhand bookmark after loading saved inventory data");

        var unknown = Identifier.fromNamespaceAndPath(Witchery.MODID, "oven/removed_page");
        first.set(component, unknown);
        open = reader.open(MAIN);
        require(open.bookmark().equals(contents) && unknown.equals(first.get(component)), "removed page must fall back without rewriting the book");
        require(!reader.close(open, unknown) && unknown.equals(first.get(component)), "a removed page must be rejected by the server");
        require(reader.close(reader.open(MAIN), heating) && reader.close(reader.open(MAIN), contents) && !first.has(component),
                "returning to contents must clear the modern bookmark");

        var legacy = new CompoundTag();
        legacy.putInt("CurrentPage", 2);
        first.set(DataComponents.CUSTOM_DATA, CustomData.of(legacy));
        require(reader.open(MAIN).bookmark().equals(funnels) && !first.has(component), "legacy CurrentPage must open without migration on read");
        require(reader.close(reader.open(MAIN), contents) && reader.open(MAIN).bookmark().equals(contents),
                "explicitly returning to contents must override a legacy bookmark");
        require(first.get(DataComponents.CUSTOM_DATA).copyTag().equals(legacy), "the legacy item data must survive");

        open = reader.open(MAIN);
        reader.getInventory().setItem(1, first.copy());
        reader.getInventory().setSelectedSlot(1);
        require(!reader.close(open, heating) && contents.equals(reader.getMainHandItem().get(component)),
                "changing slots to an identical book must not change its bookmark");
        reader.getInventory().setSelectedSlot(0);
        open = reader.open(OFF);
        reader.setItemInHand(OFF, second.copy());
        require(!reader.close(open, heating) && funnels.equals(reader.getOffhandItem().get(component)), "same-slot stack replacement must be rejected");
        open = reader.open(MAIN);
        reader.setItemInHand(MAIN, plain);
        require(!reader.close(open, heating) && !plain.has(component), "a different item must not receive the bookmark");
    }

    static ItemStack savedCopy(ServerLevel level, ItemStack stack) {
        var ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        return ItemStack.CODEC.parse(ops, ItemStack.CODEC.encodeStart(ops, stack).getOrThrow()).getOrThrow();
    }

    static boolean translated(Component component) {
        return component.getContents() instanceof TranslatableContents text && Language.getInstance().has(text.getKey());
    }

    static final class Reader extends FakePlayer {
        private GuideBookPayload.Open opened;
        Component message;

        Reader(ServerLevel level) {
            super(level, new GameProfile(UUID.randomUUID(), "BookReader"));
            connection = new ServerGamePacketListenerImpl(level.getServer(), new net.minecraft.network.Connection(PacketFlow.SERVERBOUND), this,
                    CommonListenerCookie.createInitial(getGameProfile(), false)) {
                @Override
                public void send(Packet<?> packet) {
                    if (packet instanceof ClientboundCustomPayloadPacket custom
                            && custom.payload() instanceof GuideBookPayload.Open open) {
                        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
                        try {
                            GuideBookPayload.Open.CODEC.encode(buffer, open);
                            opened = GuideBookPayload.Open.CODEC.decode(buffer);
                        } finally {
                            buffer.release();
                        }
                    }
                }

                @Override
                public void send(Packet<?> packet, ChannelFutureListener listener) {
                    send(packet);
                }

                @Override
                public boolean hasChannel(Identifier channel) {
                    return channel.equals(GuideBookPayload.Open.TYPE.id());
                }
            };
        }

        GuideBookPayload.Open open(InteractionHand hand) {
            opened = null;
            require(getItemInHand(hand).use(level(), this, hand).consumesAction() && opened != null,
                    "guide book must open from " + hand);
            return opened;
        }

        boolean close(GuideBookPayload.Open open, Identifier page) {
            var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), level().registryAccess());
            try {
                GuideBookPayload.Close.CODEC.encode(buffer, new GuideBookPayload.Close(open.session(), open.slot(), page));
                return GuideBookItem.close(this, GuideBookPayload.Close.CODEC.decode(buffer));
            } finally {
                buffer.release();
            }
        }

        @Override
        public void sendSystemMessage(Component message) {
            this.message = message;
        }
    }

    private static void require(boolean passed, String message) {
        if (!passed) {
            throw new IllegalStateException(message);
        }
    }
}
