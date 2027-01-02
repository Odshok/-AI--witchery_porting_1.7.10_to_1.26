package com.witcheryport.client.screen;

import java.util.ArrayList;
import java.util.List;

import com.witcheryport.Witchery;
import com.witcheryport.item.BiomeBookItem;
import com.witcheryport.item.BiomeBookPages;
import com.witcheryport.network.BiomePagePayload;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.client.gui.screens.inventory.PageButton;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * The book of biomes (legacy GuiScreenBiomeBook): the vanilla book background, one biome per page with its rainfall,
 * temperature, snow and lightning, a bookmark per section on the right edge, and page buttons. The page is stored in the
 * held book when the screen closes.
 */
public class BiomeBookScreen extends Screen {
    private static final Identifier BOOKMARKS = Identifier.fromNamespaceAndPath(Witchery.MODID, "textures/gui/bookdouble.png");
    private static final int IMAGE_SIZE = 192;
    private static final int TOP = 2;
    private static final int TEXT_LEFT = 36;
    private static final int TEXT_TOP = 32;
    private static final int TEXT_WIDTH = 116;
    private static final int COLOR_TEXT = 0xFF000000;

    private final InteractionHand hand;
    private BiomeBookPages.Pages pages = new BiomeBookPages.Pages(List.of(), new int[0]);
    private BiomeBookPages.Cursor cursor;
    private ItemStack openedStack;
    private ResourceKey<Biome> opened;
    private PageButton forwardButton;
    private PageButton backButton;

    public BiomeBookScreen(InteractionHand hand) {
        super(Component.translatable("item.witchery.bookbiomes2"));
        this.hand = hand;
    }

    private int left() {
        return (this.width - IMAGE_SIZE) / 2;
    }

    private ItemStack book() {
        return this.minecraft != null && this.minecraft.player != null ? this.minecraft.player.getItemInHand(this.hand) : ItemStack.EMPTY;
    }

    @Override
    protected void init() {
        if (this.minecraft != null && this.minecraft.level != null && this.cursor == null) {
            this.pages = BiomeBookPages.build(this.minecraft.level.registryAccess().lookupOrThrow(Registries.BIOME));
            this.openedStack = book();
            this.opened = BiomeBookItem.selected(openedStack);
            this.cursor = new BiomeBookPages.Cursor(this.pages, this.opened);
        }
        int left = left();
        this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> this.onClose())
                .pos((this.width - 200) / 2, TOP + IMAGE_SIZE + 2).width(200).build());
        this.forwardButton = this.addRenderableWidget(new PageButton(left + 116, TOP + 157, true, button -> turn(this.cursor.page() + 1), true));
        this.backButton = this.addRenderableWidget(new PageButton(left + 43, TOP + 157, false, button -> turn(this.cursor.page() - 1), true));
        // legacy: added from the last section up, 12 pixels apart from y 10
        for (int i = BiomeBookPages.SECTIONS.size() - 1; i >= 0; i--) {
            int start = this.pages.sectionStarts().length > i ? this.pages.sectionStarts()[i] : 0;
            Component name = Component.translatable("witchery.book.biomes." + BiomeBookPages.SECTIONS.get(i).name() + ".name");
            var tab = this.addRenderableWidget(new Bookmark(left + 160, 12 * i + 10, name, button -> turn(start)));
            tab.active = this.pages.sectionStarts().length > i && !this.pages.emptySection(i);
            tab.setTooltip(Tooltip.create(tab.active ? name : Component.translatable("witchery.biomebook.empty_section", name)));
        }
        updateButtons();
    }

    private void turn(int newPage) {
        if (cursor != null) cursor.turn(newPage);
        updateButtons();
    }

    private void updateButtons() {
        this.forwardButton.visible = cursor != null && cursor.page() < this.pages.size() - 1;
        this.backButton.visible = cursor != null && cursor.page() > 0;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (super.keyPressed(event)) {
            return true;
        }
        return switch (event.key()) {
            case 266 -> {
                turn(this.cursor.page() - 1);
                yield true;
            }
            case 267 -> {
                turn(this.cursor.page() + 1);
                yield true;
            }
            default -> false;
        };
    }

    @Override
    public void removed() {
        ResourceKey<Biome> selected = cursor == null ? null : cursor.changedTo();
        ItemStack held = book();
        if (selected != null && held == openedStack && held.getItem() instanceof BiomeBookItem) {
            BiomeBookItem.select(held, selected);
            ClientPacketDistributor.sendToServer(new BiomePagePayload(this.hand, selected));
        }
        super.removed();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(graphics, mouseX, mouseY, partialTick);
        graphics.blit(RenderPipelines.GUI_TEXTURED, BookViewScreen.BOOK_LOCATION, left(), TOP, 0.0F, 0.0F, IMAGE_SIZE, IMAGE_SIZE, 256, 256);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        if (cursor == null || this.minecraft == null || this.minecraft.level == null) {
            return;
        }
        int left = left();
        if (pages.size() == 0) {
            lines(graphics, Component.translatable("witchery.biomebook.no_pages"), left, TOP + TEXT_TOP);
            return;
        }
        Component indicator = Component.translatable("book.pageIndicator", this.cursor.page() + 1, this.pages.size());
        graphics.text(this.font, indicator, left - this.font.width(indicator) + IMAGE_SIZE - 44, TOP + 16, COLOR_TEXT, false);

        ResourceKey<Biome> key = this.pages.get(cursor.page());
        int y = TOP + TEXT_TOP;
        y += lines(graphics, BiomeBookItem.biomeName(key), left, y);
        if (cursor.missing()) y += lines(graphics, Component.translatable("witchery.biomebook.missing"), left, y);
        else y += this.font.lineHeight;
        var biome = this.minecraft.level.registryAccess().lookupOrThrow(Registries.BIOME).getValue(key);
        if (biome == null) {
            return;
        }
        BiomeBookPages.Info info = BiomeBookPages.Info.of(biome);
        List<Component> rows = new ArrayList<>();
        rows.add(Component.translatable("witchery.biomebook.rainfall", String.valueOf(info.downfall())));
        rows.add(Component.translatable(info.humid() ? "witchery.biomebook.temperaturehot" : "witchery.biomebook.temperature",
                String.valueOf(info.temperature())));
        rows.add(Component.translatable("witchery.biomebook.snows", yesNo(info.snows())));
        rows.add(Component.translatable("witchery.biomebook.lightning", yesNo(info.lightning())));
        for (Component row : rows) {
            y += lines(graphics, Component.literal("> ").append(row), left, y);
        }
    }

    /** Draws wrapped text on the page and returns its height (legacy drawSpiltString). */
    private int lines(GuiGraphicsExtractor graphics, Component text, int left, int y) {
        graphics.textWithWordWrap(this.font, text, left + TEXT_LEFT, y, TEXT_WIDTH, COLOR_TEXT, false);
        return this.font.split(text, TEXT_WIDTH).size() * this.font.lineHeight;
    }

    private static Component yesNo(boolean value) {
        return Component.translatable(value ? "witchery.yes" : "witchery.no");
    }

    /** A section bookmark: the tab from the legacy double book texture with the section name on it. */
    private static class Bookmark extends Button {
        private static final int WIDTH = 60;
        private static final int HEIGHT = 11;

        Bookmark(int x, int y, Component name, OnPress onPress) {
            super(x, y, WIDTH, HEIGHT, name, onPress, DEFAULT_NARRATION);
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
            graphics.blit(RenderPipelines.GUI_TEXTURED, BOOKMARKS, getX(), getY(), 26.0F, 220.0F + (isHoveredOrFocused() ? HEIGHT : 0),
                    WIDTH, HEIGHT, 256, 256);
            var font = net.minecraft.client.Minecraft.getInstance().font;
            String label = getMessage().getString();
            if (font.width(label) > WIDTH - 4) label = font.plainSubstrByWidth(label, WIDTH - 10) + "…";
            graphics.text(font, label, getX() + 2, getY() + 2, active ? COLOR_TEXT : 0xFF777777, false);
        }

        @Override
        public boolean shouldTakeFocusAfterInteraction() {
            return false;
        }
    }
}
