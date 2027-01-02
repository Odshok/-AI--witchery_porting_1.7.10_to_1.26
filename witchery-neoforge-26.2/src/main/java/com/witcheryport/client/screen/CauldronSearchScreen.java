package com.witcheryport.client.screen;

import java.util.List;

import com.witcheryport.Witchery;
import com.witcheryport.item.CauldronCatalogue;
import com.witcheryport.item.CauldronCatalogueLink;
import com.witcheryport.item.CauldronGuideItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = Witchery.MODID, value = Dist.CLIENT)
public final class CauldronSearchScreen extends Screen {
    private static final String LANG = "witchery.cauldron_guide.catalog.";
    private static final int ROWS = 5;
    private final BookViewScreen.BookAccess book;
    private EditBox search;
    private String query = "";
    private List<Integer> matches = List.of();
    private int first;

    private CauldronSearchScreen(BookViewScreen.BookAccess book) {
        super(Component.translatable(LANG + "search"));
        this.book = book;
    }

    @SubscribeEvent
    static void register(RegisterClientPayloadHandlersEvent event) {
        event.register(CauldronCatalogueLink.TYPE, (payload, context) -> {
            var held = context.player().getItemInHand(payload.hand());
            if (held.getItem() instanceof CauldronGuideItem && Minecraft.getInstance().gui.screen() instanceof BookViewScreen) {
                var book = BookViewScreen.BookAccess.fromItem(held);
                if (book != null) Minecraft.getInstance().setScreenAndShow(new CauldronSearchScreen(book));
            }
        });
    }

    @Override
    protected void init() {
        int left = width / 2 - 128;
        int top = (height - 210) / 2;
        search = new EditBox(font, left, top + 23, 194, 20, Component.translatable(LANG + "search_hint"));
        search.setHint(Component.translatable(LANG + "search_hint"));
        search.setMaxLength(100);
        search.setValue(query);
        addRenderableWidget(search);
        setInitialFocus(search);
        addRenderableWidget(Button.builder(Component.translatable(LANG + "find"), button -> applyQuery())
                .bounds(left + 198, top + 23, 58, 20).build());

        for (int i = first; i < Math.min(first + ROWS, matches.size()); i++) {
            int target = matches.get(i);
            Component heading = book.getPage(target).getSiblings().getFirst();
            String label = heading.getString();
            boolean truncated = font.width(label) > 242;
            if (truncated) label = font.plainSubstrByWidth(label, 234) + "…";
            var result = Button.builder(Component.literal(label), button -> openPage(target))
                    .bounds(left, top + 67 + (i - first) * 22, 256, 20);
            if (truncated) result.tooltip(Tooltip.create(heading));
            addRenderableWidget(result.build());
        }
        var previous = addRenderableWidget(Button.builder(Component.literal("←"), button -> browse(-ROWS))
                .bounds(left, top + 182, 38, 20).build());
        previous.active = first > 0;
        var next = addRenderableWidget(Button.builder(Component.literal("→"), button -> browse(ROWS))
                .bounds(left + 218, top + 182, 38, 20).build());
        next.active = first + ROWS < matches.size();
        addRenderableWidget(Button.builder(CommonComponents.GUI_BACK, button -> onClose())
                .bounds(left + 64, top + 182, 128, 20).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        int top = (height - 210) / 2;
        graphics.centeredText(font, title, width / 2, top + 6, 0xffffffff);
        if (!query.isBlank()) {
            graphics.centeredText(font, Component.translatable(LANG + "matches", matches.size()), width / 2, top + 51, 0xffffffff);
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (search.isFocused() && (event.key() == GLFW.GLFW_KEY_ENTER || event.key() == GLFW.GLFW_KEY_KP_ENTER)) {
            applyQuery();
            return true;
        }
        return super.keyPressed(event);
    }

    private void applyQuery() {
        query = search.getValue();
        matches = CauldronCatalogue.findPages(book.pages(), query);
        first = 0;
        rebuildWidgets();
    }

    private void browse(int delta) {
        first += delta;
        rebuildWidgets();
    }

    private void openPage(int page) {
        var screen = page == 0 ? new BookViewScreen(book) : new BookViewScreen(book) {
            @Override
            public void onClose() {
                minecraft.setScreenAndShow(CauldronSearchScreen.this);
            }
        };
        minecraft.setScreenAndShow(screen);
        screen.setPage(page);
    }

    @Override
    public void onClose() {
        openPage(0);
    }
}
