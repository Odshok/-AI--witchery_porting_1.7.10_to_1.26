package com.witcheryport.book;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.neoforged.neoforge.common.util.FakePlayer;

/** Checks the loaded recipes and takes the results from a server-side crafting table menu. */
public final class BookCraftSelfTest {
    private BookCraftSelfTest() {}

    public static int run(CommandSourceStack source) {
        var level = source.getLevel();
        Item belladonna = item("ingredient_belladonna");
        Item biomes = item("ingredient_bookbiomes");
        var books = List.of(
                new Example("ingredient_bookoven", guide(belladonna, Items.CHARCOAL)),
                new Example("ingredient_bookdistilling", guide(belladonna, item("ingredient_breathofthegoddess"))),
                new Example("ingredient_bookcirclemagic", guide(belladonna, item("ingredient_whiffofmagic"))),
                new Example("ingredient_bookinfusions", guide(belladonna, item("ingredient_odourofpurity"))),
                new Example("ingredient_bookherbology", guide(Items.POPPY, Items.DANDELION)),
                new Example("ingredient_bookbiomes", guide(Items.OAK_SAPLING, Items.STONE)),
                new Example("ingredient_bookwands", guide(item("ingredient_entbranch"), Items.AIR)),
                new Example("ingredient_bookburning", guide(item("ingredient_ashwood"), Items.FLINT_AND_STEEL)),
                new Example("bookbiomes2", grid(Items.AIR, Items.STONE, Items.AIR, Items.STONE, biomes, Items.STONE, Items.AIR, Items.STONE, Items.AIR)),
                new Example("cauldronbook", guide(Items.DIRT, Items.AIR)),
                new Example("vampirebook", grid(Items.NETHER_WART, Items.NETHER_STAR, Items.NETHER_WART,
                        Items.NETHER_WART, Items.BOOK, Items.NETHER_WART, Items.NETHER_WART, item("garlic"), Items.NETHER_WART)));
        var failures = new ArrayList<String>();
        for (Example book : books) {
            try {
                craft(level, book);
            } catch (RuntimeException error) {
                failures.add(book.result() + ": " + error.getMessage());
            }
        }
        try {
            variants(level, books);
        } catch (RuntimeException error) {
            failures.add("ingredient variants: " + error.getMessage());
        }
        if (!failures.isEmpty()) {
            String message = "Books craft selftest failed: " + String.join("; ", failures);
            Witchery.LOGGER.error(message);
            source.sendFailure(Component.literal(message));
            return 0;
        }
        Witchery.LOGGER.info("Books craft selftest passed ({} books)", books.size());
        source.sendSuccess(() -> Component.literal("Books craft selftest passed (" + books.size() + " books)"), false);
        return 1;
    }

    private static void craft(ServerLevel level, Example book) {
        checkRecipe(level, book.grid(), item(book.result()));
        var player = new FakePlayer(level, new GameProfile(UUID.randomUUID(), "BookCrafter"));
        var menu = new CraftingMenu(1, player.getInventory(), ContainerLevelAccess.create(level, BlockPos.ZERO));
        player.containerMenu = menu;
        for (int i = 0; i < book.grid().size(); i++) {
            ItemStack ingredient = book.grid().get(i);
            int count = Math.min(2, ingredient.getMaxStackSize());
            menu.getInputGridSlots().get(i).set(ingredient.copyWithCount(count));
        }
        require(menu.getSlot(0).getItem().is(item(book.result())), "crafting table must show the book");
        menu.clicked(0, 0, ContainerInput.PICKUP, player);
        require(menu.getCarried().is(item(book.result())) && menu.getCarried().getCount() == 1, "taking output must give exactly one book");
        for (int i = 0; i < book.grid().size(); i++) {
            ItemStack ingredient = book.grid().get(i);
            int left = ingredient.isEmpty() ? 0 : Math.min(2, ingredient.getMaxStackSize()) - 1;
            ItemStack remaining = menu.getInputGridSlots().get(i).getItem();
            require(ItemStack.matches(remaining, ingredient.copyWithCount(left)), "wrong consumption or remainder at slot " + i);
        }
        require(player.getInventory().isEmpty(), "crafting must not put a remainder in the inventory");
    }

    private static void variants(ServerLevel level, List<Example> books) {
        swap(level, books.get(0), 7, Items.COAL, Items.AIR);
        swap(level, books.get(0), 7, item("ingredient_breathofthegoddess"), item("ingredient_bookdistilling"));
        swap(level, books.get(0), 7, item("ingredient_whiffofmagic"), item("ingredient_bookcirclemagic"));
        swap(level, books.get(0), 7, item("ingredient_odourofpurity"), item("ingredient_bookinfusions"));
        swap(level, books.get(0), 3, Items.DYE.pick(DyeColor.BLUE), Items.AIR);
        swap(level, books.get(4), 1, Items.BLUE_ORCHID, Items.AIR);
        swap(level, books.get(4), 7, Items.POPPY, Items.AIR);
        swap(level, books.get(5), 1, Items.SPRUCE_SAPLING, item("ingredient_bookbiomes"));
        swap(level, books.get(6), 1, Items.STICK, Items.AIR);
        swap(level, books.get(7), 7, Items.FIRE_CHARGE, Items.AIR);
        var wornTool = new ItemStack(Items.FLINT_AND_STEEL);
        wornTool.setDamageValue(1);
        var burning = new ArrayList<>(books.get(7).grid());
        burning.set(7, wornTool);
        checkRecipe(level, burning, Items.AIR);
        swap(level, books.get(8), 3, Items.COBBLESTONE, Items.AIR);
        swap(level, books.get(9), 1, Items.COARSE_DIRT, Items.AIR);
        swap(level, books.get(10), 7, Items.WHEAT_SEEDS, Items.AIR);
    }

    private static void swap(ServerLevel level, Example book, int slot, Item replacement, Item result) {
        var changed = new ArrayList<>(book.grid());
        changed.set(slot, new ItemStack(replacement));
        checkRecipe(level, changed, result);
    }

    private static void checkRecipe(ServerLevel level, List<ItemStack> grid, Item expected) {
        var input = CraftingInput.of(3, 3, grid);
        var matches = level.recipeAccess().getRecipes().stream()
                .filter(holder -> holder.value() instanceof CraftingRecipe recipe && recipe.matches(input, level))
                .toList();
        if (expected == Items.AIR) {
            require(matches.isEmpty(), "unexpected recipe " + matches);
        } else {
            require(matches.size() == 1, "expected one matching recipe, found " + matches);
            ItemStack result = ((CraftingRecipe) matches.getFirst().value()).assemble(input);
            require(result.is(expected) && result.getCount() == 1, "wrong recipe output " + result);
        }
    }

    private static List<ItemStack> guide(Item top, Item bottom) {
        return grid(Items.AIR, top, Items.AIR, Items.DYE.pick(DyeColor.BLACK), Items.BOOK, Items.FEATHER, Items.AIR, bottom, Items.AIR);
    }

    private static List<ItemStack> grid(Item... items) {
        return Arrays.stream(items).map(ItemStack::new).toList();
    }

    private static Item item(String id) {
        return WitcheryItems.ALL.get(id).get();
    }

    private static void require(boolean passed, String message) {
        if (!passed) {
            throw new IllegalStateException(message);
        }
    }

    private record Example(String result, List<ItemStack> grid) {}
}
