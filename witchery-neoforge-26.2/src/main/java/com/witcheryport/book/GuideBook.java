package com.witcheryport.book;

import java.util.HashSet;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;

import com.witcheryport.Witchery;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** A section and its entries as seen by the current reader in the loaded world. */
public record GuideBook(Identifier section, Supplier<List<Identifier>> legacyOrder,
                        BiFunction<ServerPlayer, ItemStack, List<Page>> entries) {
    public GuideBook(Identifier section, Supplier<List<Identifier>> legacyOrder, Function<ServerPlayer, List<Page>> entries) {
        this(section, legacyOrder, (reader, stack) -> entries.apply(reader));
    }

    public static final GuideBook OVEN = new GuideBook(key("oven"),
            () -> List.of(key("oven/heating"), key("oven/jars"), key("oven/funnels")), MachineGuidePages::oven);
    public static final GuideBook DISTILLING = new GuideBook(key("distilling"),
            MachineGuidePages::legacyDistillingOrder, MachineGuidePages::distilling);

    public static final GuideBook HERBS = new GuideBook(key("herbs"), HerbGuidePages::legacyOrder, HerbGuidePages::pages);

    public static final GuideBook KETTLE = new GuideBook(key("kettle"), KettleGuidePages::legacyOrder, reader -> KettleGuidePages.pages());

    public static final GuideBook BURNING = new GuideBook(key("burning"), BurningGuidePages::legacyOrder, reader -> BurningGuidePages.pages());

    public static final GuideBook RITES = new GuideBook(key("rites"), RiteGuidePages::legacyOrder, RiteGuidePages::pages);

    public static final GuideBook SYMBOLS = new GuideBook(key("symbols"), SymbolGuidePages::legacyOrder, SymbolGuidePages::pages);

    public static final GuideBook BIOMES = new GuideBook(key("biomes"), BiomeGuidePages::legacyOrder, BiomeGuidePages::pages);

    public static final GuideBook VAMPIRE = new GuideBook(key("vampire"), List::of,
            (reader, stack) -> VampireGuidePages.pages(stack));

    public List<Page> pages(ServerPlayer reader) {
        return pages(reader, ItemStack.EMPTY);
    }

    public List<Page> pages(ServerPlayer reader, ItemStack stack) {
        var seen = new HashSet<Identifier>();
        return entries.apply(reader, stack).stream().filter(page -> seen.add(page.key())).toList();
    }

    public List<Identifier> legacyPages() {
        return legacyOrder.get();
    }

    public record Page(Identifier key, Component title, Component text, List<ItemStack> items, List<ItemStack> results, int ringLayout) {
        public Page(Identifier key, Component title, Component text, List<ItemStack> items, List<ItemStack> results) {
            this(key, title, text, items, results, -1);
        }
        public Page {
            items = items.stream().map(ItemStack::copy).toList();
            results = results.stream().map(ItemStack::copy).toList();
        }

        @Override
        public List<ItemStack> items() {
            return items.stream().map(ItemStack::copy).toList();
        }

        @Override
        public List<ItemStack> results() {
            return results.stream().map(ItemStack::copy).toList();
        }
    }

    static Identifier key(String path) {
        return Identifier.fromNamespaceAndPath(Witchery.MODID, path);
    }
}
