package com.witcheryport.book;

import java.util.HashSet;

import com.witcheryport.Witchery;
import com.witcheryport.item.VampireBookItem;
import com.witcheryport.registry.WitcheryComponents;
import com.witcheryport.registry.WitcheryItems;
import com.witcheryport.vampire.Vampirism;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class BookVampireSelfTest {
    private static final InteractionHand MAIN = InteractionHand.MAIN_HAND;
    private static final InteractionHand OFF = InteractionHand.OFF_HAND;
    private static final Component NAME = Component.literal("My vampire journal");

    private BookVampireSelfTest() {}

    public static int run(CommandSourceStack source) {
        try {
            checkCrafting(source.getLevel());
            checkReading(source.getLevel());
            String result = "Books vampire selftest passed (0/1/8/9 pages, quick move, hand insertion, hints, limits and saved bookmarks)";
            Witchery.LOGGER.info(result);
            source.sendSuccess(() -> Component.literal(result), false);
            return 1;
        } catch (RuntimeException error) {
            Witchery.LOGGER.error("Books vampire selftest failed", error);
            source.sendFailure(Component.literal("Books vampire selftest failed: " + error.getMessage()));
            return 0;
        }
    }

    private static void checkCrafting(ServerLevel level) {
        for (int count : new int[]{0, 1, 8, 9}) {
            var player = new BookOpenSelfTest.Reader(level);
            Vampirism.setLevel(player, 4);
            var menu = new CraftingMenu(1, player.getInventory(), ContainerLevelAccess.create(level, BlockPos.ZERO));
            player.containerMenu = menu;
            var book = book(count);
            var bookItem = book.getItem();
            var bookmark = GuideBook.key("vampire/ritual2");
            book.set(WitcheryComponents.GUIDE_BOOKMARK.get(), bookmark);
            var torn = page(3);
            menu.getInputGridSlots().get(6).set(book);
            menu.getInputGridSlots().get(2).set(new ItemStack(Items.PAPER));
            require(menu.getSlot(0).getItem().isEmpty(), "ordinary paper must not restore a page");
            menu.getInputGridSlots().get(2).set(torn);
            var preview = menu.getSlot(0).getItem().copy();
            if (count == 9) {
                require(preview.isEmpty() && menu.quickMoveStack(player, 0).isEmpty()
                        && torn.getCount() == 3 && VampireBookItem.pages(book) == 9, "full book refuses a tenth page");
                continue;
            }
            require(preview.is(bookItem) && preview.getCount() == 1 && VampireBookItem.pages(preview) == count + 1
                    && NAME.equals(preview.get(DataComponents.CUSTOM_NAME))
                    && bookmark.equals(preview.get(WitcheryComponents.GUIDE_BOOKMARK.get())),
                    "crafting table previews the upgraded book at " + count + " with name and bookmark");
            require(Vampirism.cap(player) == 0 && VampireBookItem.pages(book) == count && torn.getCount() == 3,
                    "preview must leave the inputs and character untouched");
            ItemStack result;
            if (count == 8) {
                menu.clicked(0, 0, ContainerInput.QUICK_MOVE, player);
                var books = player.getInventory().getNonEquipmentItems().stream().filter(stack -> stack.is(bookItem)).toList();
                require(books.size() == 1, "quick move gives exactly one result without a duplicate");
                result = books.getFirst();
            } else {
                menu.clicked(0, 0, ContainerInput.PICKUP, player);
                result = menu.getCarried();
            }
            require(ItemStack.matches(result, preview) && VampireBookItem.pages(result) == count + 1
                    && menu.getInputGridSlots().get(6).getItem().isEmpty() && torn.getCount() == 2, "one craft consumes exactly one page and one book");
            require(Vampirism.cap(player) == 0, "taking the result must not alter vampire progression");
        }
    }

    private static void checkReading(ServerLevel level) {
        var human = new BookOpenSelfTest.Reader(level);
        var book = book(0);
        human.setItemInHand(MAIN, book);
        var open = human.open(MAIN);
        require(open.pages().size() == 5 && !book.has(WitcheryComponents.BOOK_PAGES.get()),
                "old book without the component shows the five original introductory topics");
        require(Vampirism.level(human) == 0 && Vampirism.cap(human) == 3 && hint(human, 0), "human retains the introductory hint and base cap");

        var first = open.pages().getFirst().key();
        require(human.close(open, first), "save the bookmark independently of added pages");
        human.setItemInHand(OFF, page(2));
        open = human.open(MAIN);
        require(open.pages().size() == 6 && VampireBookItem.pages(book) == 1 && human.getOffhandItem().getCount() == 1
                && first.equals(open.bookmark()), "one offhand page is consumed, one new topic is shown, bookmark is unchanged");
        require(Vampirism.cap(human) == 3 && !human.close(open, GuideBook.key("vampire/finalpowers")),
                "one-page book refuses a forged bookmark to a locked topic");

        var vampire = new BookOpenSelfTest.Reader(level);
        Vampirism.setLevel(vampire, 8);
        var nearFull = book(8);
        vampire.setItemInHand(OFF, nearFull);
        open = vampire.open(OFF);
        require(open.pages().size() == 14 && Vampirism.cap(vampire) == 9 && hint(vampire, 8),
                "eight pages allow level nine and show both parts of the maker topic");
        vampire.setItemInHand(MAIN, page(2));
        open = vampire.open(OFF);
        require(VampireBookItem.pages(nearFull) == 9 && vampire.getMainHandItem().getCount() == 1
                && open.pages().size() == 15 && Vampirism.cap(vampire) == 10 && hint(vampire, 8),
                "reverse hands restore the final page without changing current level");
        var keys = new HashSet<>();
        for (var entry : open.pages()) {
            require(keys.add(entry.key()) && BookOpenSelfTest.translated(entry.title()) && BookOpenSelfTest.translated(entry.text()),
                    "entry must be unique and translated: " + entry.key());
        }
        var last = open.pages().getLast().key();
        require(vampire.close(open, last), "save last-page bookmark");
        require(vampire.open(OFF).bookmark().equals(last) && vampire.getMainHandItem().getCount() == 1
                && Vampirism.cap(vampire) == 10, "repeat opening a full book does not consume a page");
        require(!vampire.close(vampire.open(OFF), GuideBook.key("oven/heating")), "a page from another book must be rejected");

        var recipient = new BookOpenSelfTest.Reader(level);
        Vampirism.setLevel(recipient, 4);
        var restored = BookOpenSelfTest.savedCopy(level, nearFull);
        recipient.setItemInHand(MAIN, restored);
        require(recipient.open(MAIN).bookmark().equals(last) && VampireBookItem.pages(restored) == 9
                && Vampirism.cap(recipient) == 10 && hint(recipient, 4), "transferred saved book retains pages but uses the recipient's own hint");
        recipient.setItemInHand(MAIN, book(0));
        recipient.open(MAIN);
        require(Vampirism.cap(recipient) == 10, "another less complete book cannot lower a learned cap");
    }

    private static boolean hint(BookOpenSelfTest.Reader reader, int level) {
        return reader.message != null && reader.message.getContents() instanceof TranslatableContents hint
                && hint.getKey().equals("witchery.vampire.hint." + level);
    }

    private static ItemStack book(int pages) {
        var book = new ItemStack(WitcheryItems.ALL.get("vampirebook").get());
        if (pages != 0) book.set(WitcheryComponents.BOOK_PAGES.get(), pages);
        book.set(DataComponents.CUSTOM_NAME, NAME);
        return book;
    }

    private static ItemStack page(int count) {
        return new ItemStack(WitcheryItems.ALL.get("ingredient_vbookpage").get(), count);
    }

    private static void require(boolean passed, String message) {
        if (!passed) throw new IllegalStateException(message);
    }
}
