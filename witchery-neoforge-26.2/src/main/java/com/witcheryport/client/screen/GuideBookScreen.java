package com.witcheryport.client.screen;

import java.util.List;

import com.witcheryport.Witchery;
import com.witcheryport.book.GuideBook;
import com.witcheryport.book.GuideBookItem;
import com.witcheryport.network.GuideBookPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import com.witcheryport.ritual.CircleConfig;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.client.gui.screens.inventory.PageButton;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;

@EventBusSubscriber(modid = Witchery.MODID, value = Dist.CLIENT)
public final class GuideBookScreen extends Screen {
    private static final int BOOK_SIZE = 192;
    private static final int PAPER_WIDTH = 116;
    private static final int INK = 0xff241a12;
    private static final int CONTENTS_ROWS = 4;
    private static final Component CONTENTS = Component.translatable("witchery.guide.contents");
    private static final Component INPUTS = Component.translatable("witchery.guide.inputs");
    private static final Component OUTPUTS = Component.translatable("witchery.guide.outputs");

    private final GuideBookPayload.Open book;
    private int page = -1;
    private int contentsPage;
    private int herbTextOffset;
    private String query = "";
    private GuideBook.Page reference;

    private boolean isRiteBook() { return book.section().equals(GuideBook.RITES.section()); }
    private boolean isBiomeBook() { return book.section().equals(GuideBook.BIOMES.section()); }
    private boolean isSymbolBook() { return book.section().equals(GuideBook.SYMBOLS.section()); }
    private boolean isVampireBook() { return book.section().equals(GuideBook.VAMPIRE.section()); }
    private boolean searchable() { return isRiteBook() || isSymbolBook(); }
    private GuideBook.Page currentEntry() { return reference == null ? book.pages().get(page) : reference; }
    private List<Integer> contentsEntries() {
        String term = query.strip().toLowerCase(java.util.Locale.ROOT);
        return java.util.stream.IntStream.range(0, book.pages().size()).filter(i -> term.isEmpty()
                || book.pages().get(i).title().getString().toLowerCase(java.util.Locale.ROOT).contains(term)
                || book.pages().get(i).key().getPath().equals(book.section().getPath() + "/" + term)).boxed().toList();
    }
    private List<ItemStack> icons = List.of();
    private List<ItemStack> results = List.of();

    private GuideBookScreen(GuideBookPayload.Open book) {
        super(book.title());
        this.book = book;
        for (int i = 0; i < book.pages().size(); i++) {
            if (book.pages().get(i).key().equals(book.bookmark())) {
                page = i;
                contentsPage = i / CONTENTS_ROWS;
                setStacks();
                break;
            }
        }
    }

    @SubscribeEvent
    static void register(RegisterClientPayloadHandlersEvent event) {
        event.register(GuideBookPayload.Open.TYPE, (book, context) -> {
            if (GuideBookItem.heldInSlot(context.player(), book.slot()).getItem() instanceof GuideBookItem) {
                Minecraft.getInstance().setScreenAndShow(new GuideBookScreen(book));
            }
        });
    }

    private int left() {
        return (width - BOOK_SIZE) / 2;
    }

    private int top() {
        return Math.max(2, (height - 216) / 2);
    }

    @Override
    protected void init() {
        int left = left();
        int top = top();
        if (page < 0) {
            if (searchable()) {
                var search = new EditBox(font, left + 38, top + 32, 85, 18, Component.translatable(isSymbolBook() ? "witchery.guide.symbols.search" : "witchery.guide.rites.search"));
                search.setMaxLength(80);
                search.setHint(Component.translatable(isSymbolBook() ? "witchery.guide.symbols.search" : "witchery.guide.rites.search"));
                search.setValue(query);
                addRenderableWidget(search);
                addRenderableWidget(Button.builder(Component.literal("OK"), button -> {
                    query = search.getValue();
                    contents(0);
                }).bounds(left + 125, top + 32, 29, 18).build());
            }
            var entries = contentsEntries();
            int start = contentsPage * CONTENTS_ROWS;
            for (int i = start; i < Math.min(start + CONTENTS_ROWS, entries.size()); i++) {
                int entry = entries.get(i);
                Component title = book.pages().get(entry).title();
                String label = title.getString();
                boolean shorten = searchable() || isVampireBook();
                if (shorten && font.width(label) > PAPER_WIDTH - 10) {
                    label = font.plainSubstrByWidth(label, PAPER_WIDTH - 10 - font.width("…")) + "…";
                }
                addRenderableWidget(Button.builder(shorten ? Component.literal(label) : title, button -> select(entry)).tooltip(Tooltip.create(title))
                        .bounds(left + 38, top + 55 + 23 * (i - start), PAPER_WIDTH, 20).build());
            }
            if (contentsPage > 0) {
                addRenderableWidget(new PageButton(left + 43, top + 157, false, button -> contents(contentsPage - 1), true));
            }
            if (start + CONTENTS_ROWS < entries.size()) {
                addRenderableWidget(new PageButton(left + 116, top + 157, true, button -> contents(contentsPage + 1), true));
            }
        } else {
            if (reference == null && page > 0) {
                addRenderableWidget(new PageButton(left + 43, top + 157, false, button -> select(page - 1), true));
            }
            if (reference == null && page < book.pages().size() - 1) {
                addRenderableWidget(new PageButton(left + 116, top + 157, true, button -> select(page + 1), true));
            }
            if (usesScrollableText()) {
                int maximum = herbMaxOffset();
                if (maximum > 0) {
                    var previous = addRenderableWidget(Button.builder(Component.literal("▲"), button -> scrollHerbs(-Math.min(3, herbVisibleLines())))
                            .bounds(left + 157, top + 65, 20, 20).build());
                    previous.active = herbTextOffset > 0;
                    var next = addRenderableWidget(Button.builder(Component.literal("▼"), button -> scrollHerbs(Math.min(3, herbVisibleLines())))
                            .bounds(left + 157, top + 88, 20, 20).build());
                    next.active = herbTextOffset < maximum;
                }
            }
            if (reference != null) {
                addRenderableWidget(Button.builder(Component.translatable("witchery.guide.rites.back"), button -> {
                    reference = null; herbTextOffset = 0; rebuildWidgets();
                }).bounds(left + 38, top + 157, 116, 20).build());
            } else if (isBurningBook() && book.pages().get(page).key().getPath().startsWith("burning/fetish") && !book.references().isEmpty()) {
                for (int i = 0; i < book.references().size(); i++) {
                    var target = book.references().get(i);
                    addRenderableWidget(Button.builder(Component.literal(target.key().getPath().substring(6)), button -> {
                        reference = target; herbTextOffset = 0; rebuildWidgets();
                    }).tooltip(Tooltip.create(target.title())).bounds(left + 46 + 36 * i, top + 176, 34, 15).build());
                }
            } else if (isRiteBook() && currentEntry().key().getPath().equals("rites/wolf")) {
                for (int id : new int[]{92, 93}) {
                    int target = java.util.stream.IntStream.range(0, book.pages().size()).filter(i -> book.pages().get(i).key().getPath().equals("rites/" + id)).findFirst().orElse(-1);
                    if (target >= 0) addRenderableWidget(Button.builder(Component.literal(Integer.toString(id)), button -> select(target))
                            .tooltip(Tooltip.create(book.pages().get(target).title())).bounds(left + 52 + (id - 92) * 55, top + 176, 50, 15).build());
                }
            }
            addRenderableWidget(Button.builder(CONTENTS, button -> { query = ""; reference = null; contents(page / CONTENTS_ROWS); })
                    .bounds(left + 26, top + 192, 78, 20).build());
        }
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> onClose())
                .bounds(page < 0 ? left + 62 : left + 108, top + 192, 68, 20).build());
    }

    private void select(int entry) {
        reference = null;
        page = entry;
        herbTextOffset = 0;
        setStacks();
        rebuildWidgets();
    }

    private void setStacks() {
        var entry = currentEntry();
        icons = entry.items();
        results = entry.results();
    }

    private void contents(int index) {
        contentsPage = index;
        page = -1;
        rebuildWidgets();
    }

    @Override
    public void removed() {
        if (minecraft.getConnection() != null) {
            var bookmark = page < 0 ? book.section() : book.pages().get(page).key();
            ClientPacketDistributor.sendToServer(new GuideBookPayload.Close(book.session(), book.slot(), bookmark));
        }
        super.removed();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(graphics, mouseX, mouseY, partialTick);
        graphics.blit(RenderPipelines.GUI_TEXTURED, BookViewScreen.BOOK_LOCATION, left(), top(),
                0, 0, BOOK_SIZE, BOOK_SIZE, 256, 256);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        int x = left() + 38;
        int y = top();
        if (page < 0) {
            if (searchable()) {
                graphics.text(font, CONTENTS, x, y + 18, INK, false);
                if (contentsEntries().isEmpty()) graphics.textWithWordWrap(font, Component.translatable(isSymbolBook() ? "witchery.guide.symbols.no_results" : "witchery.guide.rites.no_results"), x, y + 62, PAPER_WIDTH, INK, false);
                return;
            }
            Component heading = isKettleBook() ? Component.translatable("witchery.guide.kettle.contents_title")
                    : isBurningBook() ? Component.translatable("witchery.guide.burning.contents_title") : title;
            graphics.textWithWordWrap(font, heading, x, y + 20, PAPER_WIDTH, INK, false);
            int lines = font.split(heading, PAPER_WIDTH).size();
            graphics.text(font, CONTENTS, x, y + 22 + lines * font.lineHeight, INK, false);
            return;
        }
        GuideBook.Page entry = currentEntry();
        graphics.text(font, Component.translatable("book.pageIndicator", page + 1, book.pages().size()), x, y + 17, INK, false);
        graphics.textWithWordWrap(font, entry.title(), x, y + 31, PAPER_WIDTH, INK, false);
        int textY = y + 35 + font.split(entry.title(), PAPER_WIDTH).size() * font.lineHeight;
        if (entry.ringLayout() >= 0) {
            if (entry.ringLayout() != 0) {
                drawRing(graphics, x + 32, textY, entry.ringLayout());
                textY += 55;
            }
            var lines = font.split(entry.text(), PAPER_WIDTH);
            int start = Math.min(herbTextOffset, herbMaxOffset());
            for (int i = start; i < Math.min(start + herbVisibleLines(), lines.size()); i++) {
                graphics.text(font, lines.get(i), x, textY + (i - start) * font.lineHeight, INK, false);
            }
            return;
        }
        if (usesScrollableText()) {
            var lines = font.split(entry.text(), PAPER_WIDTH);
            int start = Math.min(herbTextOffset, herbMaxOffset());
            for (int i = start; i < Math.min(start + herbVisibleLines(), lines.size()); i++) {
                graphics.text(font, lines.get(i), x, textY + (i - start) * font.lineHeight, INK, false);
            }
            if (isKettleBook() && !results.isEmpty()) {
                graphics.text(font, INPUTS, x, y + 97, INK, false);
                drawStacks(graphics, icons, x, y + 107, mouseX, mouseY);
                graphics.text(font, OUTPUTS, x, y + 125, INK, false);
                drawStacks(graphics, results, x, y + 135, mouseX, mouseY);
                return;
            }
            var shown = new java.util.ArrayList<>(icons);
            for (var result : results) {
                if (shown.stream().noneMatch(s -> ItemStack.isSameItemSameComponents(s, result))) shown.add(result);
            }
            drawStacks(graphics, shown, x, y + 136, mouseX, mouseY);
            return;
        }
        graphics.textWithWordWrap(font, entry.text(), x, textY, PAPER_WIDTH, INK, false);
        int bodyEnd = textY + font.split(entry.text(), PAPER_WIDTH).size() * font.lineHeight;
        if (results.isEmpty()) {
            drawStacks(graphics, icons, x, Math.max(y + 133, bodyEnd + 2), mouseX, mouseY);
        } else {
            int rows = Math.max(y + 82, bodyEnd + 4);
            graphics.text(font, INPUTS, x, rows, INK, false);
            drawStacks(graphics, icons, x, rows + 10, mouseX, mouseY);
            graphics.text(font, OUTPUTS, x, rows + 29, INK, false);
            drawStacks(graphics, results, x, rows + 39, mouseX, mouseY);
        }
    }

    private boolean usesScrollableText() {
        return isRiteBook() || isSymbolBook() || isBiomeBook() || isVampireBook() || reference != null
                || book.section().equals(GuideBook.HERBS.section()) || isKettleBook() || isBurningBook();
    }

    private boolean isBurningBook() {
        return book.section().equals(GuideBook.BURNING.section());
    }

    private boolean isKettleBook() {
        return book.section().equals(GuideBook.KETTLE.section());
    }

    private int herbVisibleLines() {
        int titleLines = font.split(currentEntry().title(), PAPER_WIDTH).size();
        if (currentEntry().ringLayout() >= 0) return Math.max(1, (152 - 35 - titleLines * font.lineHeight - (currentEntry().ringLayout() == 0 ? 0 : 55)) / font.lineHeight);
        int bottom = isSymbolBook() || isBiomeBook() || isVampireBook() ? 152 : isKettleBook() && !results.isEmpty() ? 94 : 131;
        return Math.max(1, (bottom - 35 - titleLines * font.lineHeight) / font.lineHeight);
    }

    private int herbMaxOffset() {
        return Math.max(0, font.split(currentEntry().text(), PAPER_WIDTH).size() - herbVisibleLines());
    }

    private void scrollHerbs(int delta) {
        herbTextOffset = Math.clamp(herbTextOffset + delta, 0, herbMaxOffset());
        rebuildWidgets();
    }

    private void drawRing(GuiGraphicsExtractor graphics, int x, int y, int layout) {
        int[] colours = {0, 0xfff1eee0, 0xff3858bd, 0xffb93434, 0xff853c91};
        graphics.fill(x, y, x + 51, y + 51, 0xff625648);
        for (int row = 0; row < 17; row++) for (int col = 0; col < 17; col++) {
            char ring = CircleConfig.PATTERN[row].charAt(col);
            if (ring == '.') continue;
            int kind = layout >> ((ring - '1') * 3) & 7;
            if (kind > 0 && kind < colours.length) graphics.fill(x + col * 3, y + row * 3, x + col * 3 + 2, y + row * 3 + 2, colours[kind]);
        }
        graphics.fill(x + 24, y + 24, x + 27, y + 27, 0xffffcf48);
    }

    private void drawStacks(GuiGraphicsExtractor graphics, List<ItemStack> stacks, int x, int y, int mouseX, int mouseY) {
        for (int i = 0; i < stacks.size(); i++) {
            ItemStack stack = stacks.get(i);
            int iconX = x + i % 6 * 19;
            int rowY = y + i / 6 * 18;
            graphics.item(stack, iconX, rowY);
            graphics.itemDecorations(font, stack, iconX, rowY);
            if (mouseX >= iconX && mouseX < iconX + 16 && mouseY >= rowY && mouseY < rowY + 16) {
                graphics.setTooltipForNextFrame(font, stack, mouseX, mouseY);
            }
        }
    }
}
