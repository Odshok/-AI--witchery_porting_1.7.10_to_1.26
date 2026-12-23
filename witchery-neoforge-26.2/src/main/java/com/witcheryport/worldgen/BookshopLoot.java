package com.witcheryport.worldgen;

import com.mojang.serialization.MapCodec;
import com.witcheryport.Config;
import com.witcheryport.registry.WitcheryItems;
import java.util.ArrayList;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The original chest uses weights 3+2+1 for pages; the frame draw uses the three entries uniformly. */
public final class BookshopLoot implements LootItemFunction {
    public static final MapCodec<BookshopLoot> CODEC = MapCodec.unit(new BookshopLoot());
    private static final DeferredRegister<MapCodec<? extends LootItemFunction>> FUNCTIONS =
            DeferredRegister.create(Registries.LOOT_FUNCTION_TYPE, "witchery");
    private static final Map<String, String> LEGACY_INGREDIENTS = Map.of(
            "46", "bookoven", "47", "bookdistilling", "48", "bookcirclemagic", "49", "bookinfusions",
            "81", "bookherbology", "106", "bookbiomes", "107", "bookwands", "127", "bookburning", "160", "vbookpage");

    static {
        FUNCTIONS.register("bookshop_book", () -> CODEC);
    }

    static void register(IEventBus bus) {
        FUNCTIONS.register(bus);
    }

    @Override
    public MapCodec<? extends LootItemFunction> codec() {
        return CODEC;
    }

    @Override
    public ItemStack apply(ItemStack stack, LootContext context) {
        return pick(context.getRandom(), 6);
    }

    public static ItemStack pick(RandomSource random, int pageWeight) {
        var choices = new ArrayList<Item>();
        choices.add(Items.BOOK);
        Item page = WitcheryItems.ALL.get("ingredient_vbookpage").get();
        for (int i = 0; i < pageWeight; i++) choices.add(page);
        for (String entry : Config.TOWN_BOOKSHOP_ALLOWED_BOOKS.get()) {
            Item item = resolve(entry);
            if (item != Items.AIR) choices.add(item);
        }
        return new ItemStack(choices.get(random.nextInt(choices.size())));
    }

    private static Item resolve(String entry) {
        String[] parts = entry.trim().split(",", -1);
        String name = parts[0].trim();
        if (parts.length > 2) return Items.AIR;
        if (parts.length == 2) {
            String metadata = parts[1].trim();
            if (name.equals("witchery:ingredient")) {
                String ingredient = LEGACY_INGREDIENTS.get(metadata);
                if (ingredient == null) return Items.AIR;
                name = "witchery:ingredient_" + ingredient;
            } else if (!metadata.equals("0")) return Items.AIR;
        }
        Identifier id = Identifier.tryParse(name);
        return id == null ? Items.AIR : BuiltInRegistries.ITEM.getValue(id);
    }
}
