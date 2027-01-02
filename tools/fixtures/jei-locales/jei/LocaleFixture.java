package com.witcheryport.client.jei;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;

import com.witcheryport.Witchery;
import com.witcheryport.client.screen.DistilleryScreen;
import com.witcheryport.client.screen.SpinningWheelScreen;
import com.witcheryport.client.screen.WitchesOvenScreen;
import com.witcheryport.menu.DistilleryMenu;
import com.witcheryport.menu.SpinningWheelMenu;
import com.witcheryport.menu.WitchesOvenMenu;
import mezz.jei.api.gui.ingredient.IRecipeSlotDrawable;
import mezz.jei.api.recipe.types.IRecipeType;
import mezz.jei.api.runtime.IJeiRuntime;
import mezz.jei.common.gui.JeiTooltip;
import mezz.jei.gui.recipes.RecipesGui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.ClientCommandHandler;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

@EventBusSubscriber(modid = Witchery.MODID, value = Dist.CLIENT)
public final class LocaleFixture {
    private record Display(String locale, int scale, int width, int height) {}
    private record Sample<R>(String name, IRecipeType<R> type, Predicate<R> matches, int hoverX, int hoverY) {}

    private static final List<Display> MATRIX = List.of(
            new Display("en_us", 2, 854, 480), new Display("en_us", 4, 1280, 960),
            new Display("ru_ru", 4, 1280, 960), new Display("ru_ru", 2, 854, 480));
    private static final List<Sample<?>> SAMPLES = List.of(
            new Sample<>("oven", JeiOvenCategory.TYPE, recipe -> recipe.batch().input().is(Items.BIRCH_SAPLING), 44, 71),
            new Sample<>("distillery", JeiDistilleryCategory.TYPE, recipe -> recipe.input2() == Items.LAPIS_LAZULI, 102, 14),
            new Sample<>("spinning", JeiSpinningCategory.TYPE, recipe -> itemId(recipe.result()).endsWith(":ingredient_fancifulthread"), 124, 18),
            new Sample<>("kettle", JeiKettleCategory.TYPE, recipe -> itemId(recipe.createOutput()).endsWith(":ingredient_brewraising"), 132, 25),
            new Sample<>("cauldron", JeiCauldronCategory.TYPE, recipe -> recipe.recipe().creature() != null, 36, 85));
    private static final Method MOVE = cursorMethod();
    private static Map<String, List<List<ItemStack>>> baseline;
    private static Object connection;
    private static String initialLanguage;
    private static int initialScale;
    private static CompletableFuture<Void> reload;
    private static int displayIndex;
    private static int sampleIndex;
    private static int step;
    private static int delay;
    private static int age;
    private static boolean capturing;
    private static String pendingScreenshot;
    private static boolean finished;

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) throws Exception {
        var client = Minecraft.getInstance();
        if (client.player == null || finished || pendingScreenshot != null) return;
        require(++age < 4800, "locale check timeout, display " + displayIndex + " step " + step);
        var runtime = WitcheryJeiPlugin.activeRuntime();
        if (runtime == null || client.gui.overlay() != null || ++delay < 8) return;
        delay = 0;
        if (connection == null) {
            connection = client.getConnection();
            initialLanguage = client.getLanguageManager().getSelected();
            initialScale = client.options.guiScale().get();
        }
        require(connection == client.getConnection(), "locale checks must stay in the same world");
        if (displayIndex == MATRIX.size()) {
            if (reload == null) {
                reload = client.reloadResourcePacks();
                return;
            }
            if (!reload.isDone()) return;
            reload.join();
            verify(runtime);
            client.getLanguageManager().setSelected(initialLanguage);
            client.options.languageCode = initialLanguage;
            client.options.guiScale().set(initialScale);
            finished = true;
            Witchery.LOGGER.info("JEI locale matrix passed: five categories at four language/scale pairs and an in-world resource reload");
            client.stop();
            return;
        }

        var display = MATRIX.get(displayIndex);
        switch (step) {
            case 0 -> {
                if (client.gui.screen() != null) client.gui.screen().onClose();
                client.getWindow().setWindowed(display.width(), display.height());
                if (!client.getLanguageManager().getSelected().equals(display.locale())) {
                    client.getLanguageManager().setSelected(display.locale());
                    client.options.languageCode = display.locale();
                    reload = client.reloadResourcePacks();
                }
                step++;
            }
            case 1 -> {
                if (reload != null) {
                    if (!reload.isDone()) return;
                    reload.join();
                    reload = null;
                }
                client.options.guiScale().set(display.scale());
                step++;
            }
            case 2 -> {
                var window = client.getWindow();
                require(window.getGuiScale() == display.scale() && window.getWidth() == display.width()
                        && window.getHeight() == display.height(), "unexpected viewport " + window.getWidth() + "×"
                        + window.getHeight() + " at scale " + window.getGuiScale());
                boolean russian = Language.getInstance().getOrDefault("block.witchery.cauldron").codePoints()
                        .anyMatch(c -> Character.UnicodeScript.of(c) == Character.UnicodeScript.CYRILLIC);
                require(russian == display.locale().equals("ru_ru"), "active translations for " + display.locale());
                verify(runtime);
                Witchery.LOGGER.info("JEI locale verified {} scale {} at {}x{}", display.locale(), display.scale(),
                        display.width(), display.height());
                step++;
            }
            case 3 -> {
                show(runtime, SAMPLES.get(sampleIndex));
                client.gui.toastManager().clear();
                move(client, 2, client.getWindow().getGuiScaledHeight() - 3);
                pendingScreenshot = screenshotName(display, "card");
                step++;
            }
            case 4 -> {
                var sample = SAMPLES.get(sampleIndex);
                var gui = (RecipesGui) client.gui.screen();
                var rectangle = displayedRecipe(gui).getRecipeLayout().getRect();
                move(client, rectangle.getX() + sample.hoverX(), rectangle.getY() + sample.hoverY());
                pendingScreenshot = screenshotName(display, "tooltip");
                step++;
            }
            case 5 -> {
                if (++sampleIndex < SAMPLES.size()) {
                    step = 3;
                    return;
                }
                sampleIndex = 0;
                displayIndex++;
                step = 0;
                client.gui.screen().onClose();
            }
            default -> throw new IllegalStateException("unknown locale step");
        }
    }

    private static String screenshotName(Display display, String kind) {
        return display.locale() + "-x" + display.scale() + "-" + SAMPLES.get(sampleIndex).name() + "-" + kind + ".png";
    }

    private static <R> void show(IJeiRuntime runtime, Sample<R> sample) {
        var manager = runtime.getRecipeManager();
        var recipe = manager.createRecipeLookup(sample.type()).get().filter(sample.matches()).findFirst().orElseThrow();
        runtime.getRecipesGui().showRecipes(manager.getRecipeCategory(sample.type()), List.of(recipe), List.of());
    }

    private static mezz.jei.gui.recipes.IRecipeLayoutWithButtons<?> displayedRecipe(RecipesGui gui) {
        for (int y = 8; y < gui.height; y += 8) {
            for (int x = 8; x < gui.width; x += 8) {
                var layout = gui.getRecipeLayoutUnderMouse(x, y);
                if (layout.isPresent()) return layout.get();
            }
        }
        throw new IllegalStateException("No visible recipe");
    }

    private static void verify(IJeiRuntime runtime) throws Exception {
        var cards = new LinkedHashMap<String, List<List<ItemStack>>>();
        var failures = new LinkedHashSet<String>();
        for (var sample : SAMPLES) inspect(runtime, sample.type(), cards, failures);
        require(failures.isEmpty(), "card layout: " + failures);
        if (baseline == null) baseline = cards;
        require(baseline.keySet().equals(cards.keySet()), "recipe identifiers changed");
        for (var entry : cards.entrySet()) {
            var oldSlots = baseline.get(entry.getKey());
            require(oldSlots.size() == entry.getValue().size(), "slot count changed: " + entry.getKey());
            for (int i = 0; i < oldSlots.size(); i++) {
                require(ItemStack.listMatches(oldSlots.get(i), entry.getValue().get(i)), "slot contents changed: " + entry.getKey());
            }
        }
        var commands = ClientCommandHandler.getDispatcher();
        for (String check : List.of("oven", "distillery", "spinning", "kettle", "cauldron", "navigation")) {
            require(commands.execute("witcheryjei check " + check, ClientCommandHandler.getSource()) == 1, check);
        }
        var client = Minecraft.getInstance();
        var inventory = client.player.getInventory();
        checkArea(runtime, new WitchesOvenScreen(new WitchesOvenMenu(1, inventory), inventory, Component.empty()), WitchesOvenScreen.PROGRESS_AREA);
        checkArea(runtime, new DistilleryScreen(new DistilleryMenu(1, inventory), inventory, Component.empty()), DistilleryScreen.PROGRESS_AREA);
        checkArea(runtime, new SpinningWheelScreen(new SpinningWheelMenu(1, inventory), inventory, Component.empty()), SpinningWheelScreen.PROGRESS_AREA);
    }

    private static <R> void inspect(IJeiRuntime runtime, IRecipeType<R> type, Map<String, List<List<ItemStack>>> cards, Set<String> failures) {
        var client = Minecraft.getInstance();
        var manager = runtime.getRecipeManager();
        var category = manager.getRecipeCategory(type);
        var noFocus = runtime.getJeiHelpers().getFocusFactory().createFocusGroup(List.of());
        var title = category.getTitle();
        translation(title);
        require(client.font.width(title) <= category.getWidth(), "category title runs past card width: " + title.getString());
        for (var recipe : manager.createRecipeLookup(type).get().toList()) {
            var layout = manager.createRecipeLayoutDrawable(category, recipe, noFocus).orElseThrow();
            var slots = layout.getRecipeSlotsView();
            var key = type.getUid() + " " + category.getIdentifier(recipe);
            var items = new ArrayList<List<ItemStack>>();
            var slotAreas = new ArrayList<ScreenRectangle>();
            var slotRenderState = new GuiRenderState();
            var slotGraphics = new GuiGraphicsExtractor(client, slotRenderState, 0, 0);
            for (var slot : slots.getSlotViews()) {
                items.add(slot.getItemStacks().map(ItemStack::copy).toList());
                if (slot instanceof IRecipeSlotDrawable drawable) {
                    drawable.draw(slotGraphics, false);
                    if (!slot.isEmpty()) {
                        var tooltip = new JeiTooltip();
                        drawable.getTooltip(tooltip);
                        tooltip.getLegacyComponents().forEach(LocaleFixture::translation);
                    }
                }
            }
            slotRenderState.forEachElement(element -> {
                if (element.bounds() != null) slotAreas.add(element.bounds());
            }, GuiRenderState.TraverseRange.ALL);
            require(cards.put(key, items) == null, "duplicate card: " + key);
            var bounds = new ScreenRectangle(0, 0, category.getWidth(), category.getHeight());
            var graphics = new GuiGraphicsExtractor(client, new GuiRenderState(), 0, 0) {
                @Override
                public void text(Font font, Component text, int x, int y, int color, boolean shadow) {
                    translation(text);
                    var rect = new ScreenRectangle(x, y, font.width(text), font.lineHeight);
                    if (!bounds.encompasses(rect)) failures.add(type.getUid() + " outside card: " + text.getString());
                    slotAreas.stream().filter(rect::overlaps).findFirst().ifPresent(slot ->
                            failures.add(type.getUid() + " covers a slot: " + text.getString() + " " + rect + " / " + slot));
                }
            };
            category.draw(recipe, slots, graphics, -1, -1);
        }
    }

    private static void translation(Component text) {
        if (text.getContents() instanceof TranslatableContents contents) {
            require(Language.getInstance().has(contents.getKey()), "missing label " + contents.getKey());
            for (var argument : contents.getArgs()) {
                if (argument instanceof Component nested) translation(nested);
            }
        }
        text.getSiblings().forEach(LocaleFixture::translation);
    }

    private static void checkArea(IJeiRuntime runtime, AbstractContainerScreen<?> screen, ScreenRectangle area) {
        var window = Minecraft.getInstance().getWindow();
        screen.init(window.getGuiScaledWidth(), window.getGuiScaledHeight());
        var helper = runtime.getScreenHelper();
        require(helper.getGuiClickableArea(screen, area.left(), area.top()).count() == 1
                && helper.getGuiClickableArea(screen, area.right() - 1, area.bottom() - 1).count() == 1
                && helper.getGuiClickableArea(screen, area.right(), area.top()).count() == 0,
                "recipe area changed for " + screen.getClass().getSimpleName());
    }

    private static void move(Minecraft client, int x, int y) throws Exception {
        var window = client.getWindow();
        MOVE.invoke(client.mouseHandler, window.handle(), x * (double) window.getScreenWidth() / window.getGuiScaledWidth(),
                y * (double) window.getScreenHeight() / window.getGuiScaledHeight());
    }

    private static Method cursorMethod() {
        try {
            var method = MouseHandler.class.getDeclaredMethod("onMove", long.class, double.class, double.class);
            method.setAccessible(true);
            return method;
        } catch (ReflectiveOperationException error) { throw new ExceptionInInitializerError(error); }
    }

    private static String itemId(ItemStack stack) {
        return net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    private static void require(boolean passed, String message) {
        if (!passed) throw new IllegalStateException(message);
    }

    @SubscribeEvent
    static void frame(RenderFrameEvent.Post event) {
        if (pendingScreenshot == null || capturing) return;
        capturing = true;
        var client = Minecraft.getInstance();
        Screenshot.grab(client.gameDirectory, pendingScreenshot, client.gameRenderer.mainRenderTarget(), 1,
                message -> client.execute(() -> {
                    Witchery.LOGGER.info("{}", message.getString());
                    pendingScreenshot = null;
                    capturing = false;
                }));
    }
}
