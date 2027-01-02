package com.witcheryport.book;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

import com.witcheryport.network.GuideBookPayload;
import com.witcheryport.registry.WitcheryComponents;

import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;

public class GuideBookItem extends Item {
    // Server thread only. A session binds the request to the actual held stack without tagging it.
    private static final Map<ServerPlayer, Reading> READERS = new WeakHashMap<>();
    private final GuideBook book;

    public GuideBookItem(Properties properties, GuideBook book) {
        super(properties);
        this.book = book;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer reader) {
            int slot = hand == InteractionHand.OFF_HAND ? Inventory.SLOT_OFFHAND : player.getInventory().getSelectedSlot();
            ItemStack stack = player.getItemInHand(hand);
            List<GuideBook.Page> pages = book.pages(reader, stack);
            Identifier bookmark = bookmark(stack, pages);
            var reading = new Reading(UUID.randomUUID(), slot, stack, level.dimension(), bookmark);
            READERS.put(reader, reading);
            PacketDistributor.sendToPlayer(reader, new GuideBookPayload.Open(reading.id(), slot, stack.getHoverName(),
                    book.section(), bookmark, pages, book == GuideBook.BURNING
                            ? com.witcheryport.ritual.RiteRegistry.all().stream().filter(r -> r.id() >= 84 && r.id() <= 86)
                                    .map(r -> RiteGuidePages.page(r, reader)).toList() : List.of()));
        }
        return InteractionResult.SUCCESS;
    }

    public static boolean close(ServerPlayer reader, GuideBookPayload.Close packet) {
        Reading reading = READERS.get(reader);
        if (reading == null || !reading.id().equals(packet.session())) {
            return false;
        }
        READERS.remove(reader);
        if (reading.slot() != packet.slot() || !reading.dimension().equals(reader.level().dimension())
                || !reader.isAlive() || heldInSlot(reader, reading.slot()) != reading.stack()
                || !(reading.stack().getItem() instanceof GuideBookItem item)) {
            return false;
        }
        Identifier bookmark = packet.bookmark();
        if (!item.hasPage(bookmark, item.book.pages(reader, reading.stack()))) {
            return false;
        }
        if (!bookmark.equals(reading.opened())) {
            if (bookmark.equals(item.book.section()) && legacyPage(reading.stack()) < 0) {
                reading.stack().remove(WitcheryComponents.GUIDE_BOOKMARK.get());
            } else {
                reading.stack().set(WitcheryComponents.GUIDE_BOOKMARK.get(), bookmark);
            }
        }
        return true;
    }

    public static ItemStack heldInSlot(Player player, int slot) {
        if (slot == Inventory.SLOT_OFFHAND) {
            return player.getOffhandItem();
        }
        return slot == player.getInventory().getSelectedSlot() ? player.getMainHandItem() : ItemStack.EMPTY;
    }

    private Identifier bookmark(ItemStack stack, List<GuideBook.Page> pages) {
        Identifier stored = stack.get(WitcheryComponents.GUIDE_BOOKMARK.get());
        if (stored == null) {
            int legacy = legacyPage(stack);
            List<Identifier> order = legacy >= 0 ? book.legacyPages() : List.of();
            stored = legacy >= 0 && legacy < order.size() ? order.get(legacy) : book.section();
        }
        return hasPage(stored, pages) ? stored : book.section();
    }

    private boolean hasPage(Identifier key, List<GuideBook.Page> pages) {
        return key.equals(book.section()) || pages.stream().anyMatch(page -> page.key().equals(key));
    }

    private static int legacyPage(ItemStack stack) {
        return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag().getIntOr("CurrentPage", -1);
    }

    private record Reading(UUID id, int slot, ItemStack stack, ResourceKey<Level> dimension, Identifier opened) {}
}
