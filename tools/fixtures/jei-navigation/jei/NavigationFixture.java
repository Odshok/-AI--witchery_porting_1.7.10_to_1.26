package com.witcheryport.client.jei;

import java.lang.reflect.Method;
import java.util.List;
import java.util.function.BiPredicate;

import com.mojang.blaze3d.platform.InputConstants;
import com.witcheryport.Witchery;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.gui.overlay.IngredientListOverlay;
import mezz.jei.gui.recipes.IRecipeGuiLogic;
import mezz.jei.gui.recipes.RecipesGui;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.ClientCommandHandler;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = Witchery.MODID, value = Dist.CLIENT)
public final class NavigationFixture {
    private static final String BREATH = "witchery:ingredient_breathofthegoddess";
    private static final String TEAR = "witchery:ingredient_tearofthegoddess";
    private static final String COTTON = "witchery:somniancotton";
    private static final String THREAD = "witchery:ingredient_fancifulthread";
    private static final String FLOWING = "witchery:ingredient_brewflowingspirit";
    private static final String OVEN = "witchery:witches_oven";
    private static final String DISTILLERY = "witchery:distillery";
    private static final String WHEEL = "witchery:spinning";
    private static final String KETTLE = "witchery:kettle";
    private static final String CAULDRON = "witchery:cauldron";
    private static final class Stations {
        private static final List<ItemStack> ITEMS = List.of(JeiOvenCategory.station(), JeiDistilleryCategory.station(),
                JeiSpinningCategory.station(), JeiKettleCategory.station(), JeiCauldronCategory.station());
    }
    private static final List<String> CATEGORIES = List.of(OVEN, DISTILLERY, WHEEL, KETTLE, CAULDRON);
    private static final Method MOVE = method(MouseHandler.class, "onMove", long.class, double.class, double.class);
    private static final java.lang.reflect.Field LOGIC = field(RecipesGui.class, "logic");
    private static InventoryScreen inventory;
    private static int stage;
    private static int ticks;
    private static int age;
    private static int station;
    private static KeyMapping recipesKey;
    private static KeyMapping usesKey;
    private static InputConstants.Key oldRecipes;
    private static InputConstants.Key oldUses;
    private static String oldFilter;
    private static String screenshot;
    private static boolean capturing;
    private static boolean finished;
    private static boolean inventoryRecipeChecked;

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) throws Exception {
        var client = Minecraft.getInstance();
        if (client.player == null || finished || screenshot != null) return;
        require(++age < 1600, "timeout at stage " + stage);
        var runtime = WitcheryJeiPlugin.activeRuntime();
        if (runtime == null || ++ticks < 7) return;
        ticks = 0;
        try {
            switch (stage) {
                case 0 -> {
                    if (client.gui.screen() != null || client.player.getInventory().countItem(Items.BIRCH_SAPLING) == 0
                            || client.player.getInventory().countItem(JeiKettleCategory.station().getItem()) == 0) return;
                    var dispatcher = ClientCommandHandler.getDispatcher();
                    if (dispatcher.getRoot().getChild("witcheryjei") == null) return;
                    for (String check : List.of("oven", "distillery", "spinning", "kettle", "cauldron", "navigation")) {
                        require(dispatcher.execute("witcheryjei check " + check, ClientCommandHandler.getSource()) == 1, check);
                    }
                    oldFilter = runtime.getIngredientFilter().getFilterText();
                    inventory = new InventoryScreen(client.player);
                    client.setScreenAndShow(inventory);
                    inventorySlot(JeiKettleCategory.station().getItem());
                }
                case 1 -> {
                    if (!inventoryRecipeChecked) {
                        require(inventory.getHoveredSlot() != null
                                && inventory.getHoveredSlot().getItem().is(JeiKettleCategory.station().getItem()), "inventory kettle hover");
                        key(GLFW.GLFW_KEY_R);
                        select(RecipeTypes.CRAFTING.getUid().toString());
                        closeToInventory();
                        inventorySlot(Items.BIRCH_SAPLING);
                        inventoryRecipeChecked = true;
                        return;
                    }
                    require(inventory.getHoveredSlot() != null && inventory.getHoveredSlot().getItem().is(Items.BIRCH_SAPLING),
                            "inventory sapling hover");
                    key(GLFW.GLFW_KEY_U);
                    select(OVEN);
                    findCard(stack(BREATH));
                    screenshot = "birch-oven.png";
                }
                case 2 -> {
                    card(BREATH, 1, GLFW.GLFW_KEY_U);
                    select(DISTILLERY);
                    screenshot = "breath-distillery.png";
                }
                case 3 -> {
                    card(TEAR, 1, GLFW.GLFW_KEY_U);
                    require(categories().containsAll(List.of(CAULDRON, KETTLE)), "tear visible in both cauldrons");
                    select(CAULDRON);
                    screenshot = "tear-cauldron.png";
                }
                case 4 -> {
                    key(GLFW.GLFW_KEY_BACKSPACE);
                    require(selected().equals(DISTILLERY), "back to distillery");
                    card(BREATH, 1, GLFW.GLFW_KEY_R);
                    select(OVEN);
                    key(GLFW.GLFW_KEY_BACKSPACE);
                    require(selected().equals(DISTILLERY), "back after reverse search");
                    key(GLFW.GLFW_KEY_BACKSPACE);
                    require(selected().equals(OVEN), "back to oven");
                    closeToInventory();
                    filter(stack(COTTON));
                }
                case 5 -> {
                    overlay(stack(COTTON), GLFW.GLFW_KEY_U);
                    select(WHEEL);
                    screenshot = "cotton-spinning.png";
                }
                case 6 -> {
                    card(THREAD, 1, GLFW.GLFW_KEY_U);
                    select(KETTLE);
                    screenshot = "thread-kettle.png";
                }
                case 7 -> {
                    card(FLOWING, 3, GLFW.GLFW_KEY_U);
                    require(categories().containsAll(List.of(DISTILLERY, KETTLE)), "flowing spirit used in two machines");
                    key(GLFW.GLFW_KEY_BACKSPACE);
                    require(selected().equals(KETTLE), "back to flowing spirit kettle");
                    card(THREAD, 1, GLFW.GLFW_KEY_R);
                    select(WHEEL);
                    closeToInventory();
                    recipesKey = KeyMapping.get("key.jei.showRecipe");
                    usesKey = KeyMapping.get("key.jei.showUses");
                    require(recipesKey != null && usesKey != null, "JEI primary keyboard mappings");
                    oldRecipes = recipesKey.getKey();
                    oldUses = usesKey.getKey();
                    recipesKey.setKey(InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_J));
                    usesKey.setKey(InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_K));
                    KeyMapping.resetMapping();
                    filter(Stations.ITEMS.getFirst());
                }
                case 8 -> {
                    // The search field and the R/U handlers share the ordinary NeoForge key events.
                    var search = overlay().getSearchInputLayer();
                    search.focus();
                    runtime.getIngredientFilter().setFilterText("");
                    for (int letter : "jk".codePoints().toArray()) {
                        key(Character.toUpperCase(letter));
                        NeoForge.EVENT_BUS.post(new ScreenEvent.CharacterTyped.Pre(inventory, new CharacterEvent(letter)));
                    }
                    require(client.gui.screen() == inventory && runtime.getIngredientFilter().getFilterText().equals("jk"),
                            "remapped keys remain text in the JEI search field");
                    search.clearFocus();
                    filter(Stations.ITEMS.getFirst());
                }
                case 9 -> {
                    var item = Stations.ITEMS.get(station);
                    overlay(item, GLFW.GLFW_KEY_U);
                    require(client.gui.screen() == inventory, "old uses key left inventory open");
                    overlay(item, GLFW.GLFW_KEY_K);
                    select(CATEGORIES.get(station));
                    closeToInventory();
                    if (station == 0 || station == 1 || station == 3) {
                        overlay(item, GLFW.GLFW_KEY_R);
                        require(client.gui.screen() == inventory, "old recipe key left inventory open");
                        overlay(item, GLFW.GLFW_KEY_J);
                        select(RecipeTypes.CRAFTING.getUid().toString());
                        closeToInventory();
                    }
                    if (++station < Stations.ITEMS.size()) {
                        filter(Stations.ITEMS.get(station));
                        return;
                    }
                    filter(stack(FLOWING));
                }
                case 10 -> {
                    overlay(stack(FLOWING), GLFW.GLFW_KEY_J);
                    select(KETTLE);
                    card(THREAD, 1, GLFW.GLFW_KEY_J);
                    select(WHEEL);
                    closeToInventory();
                    restore();
                    finished = true;
                    Witchery.LOGGER.info("JEI navigation fixture passed: inventory, list, cards, history, remapped keys and search focus");
                    client.stop();
                }
                default -> throw new IllegalStateException("unknown navigation stage");
            }
            stage++;
        } catch (Exception failure) {
            restore();
            throw new IllegalStateException("JEI navigation stage " + stage, failure);
        }
    }

    private static void restore() {
        if (oldRecipes != null) {
            recipesKey.setKey(oldRecipes);
            usesKey.setKey(oldUses);
            KeyMapping.resetMapping();
        }
        var runtime = WitcheryJeiPlugin.activeRuntime();
        if (oldFilter != null && runtime != null) runtime.getIngredientFilter().setFilterText(oldFilter);
    }

    private static void filter(ItemStack item) {
        WitcheryJeiPlugin.activeRuntime().getIngredientFilter().setFilterText(item.getHoverName().getString());
    }

    private static IngredientListOverlay overlay() {
        return (IngredientListOverlay) WitcheryJeiPlugin.activeRuntime().getIngredientListOverlay();
    }

    private static void overlay(ItemStack expected, int key) throws Exception {
        var point = locate((x, y) -> overlay().getIngredientUnderMouse(x, y).anyMatch(entry ->
                entry.getTypedIngredient().getIngredient() instanceof ItemStack stack
                        && ItemStack.isSameItemSameComponents(stack, expected)));
        require(point != null, "Missing list stack " + expected);
        move(point.x(), point.y());
        key(key);
    }

    private static void card(String id, int count, int key) throws Exception {
        var expected = stack(id);
        expected.setCount(count);
        var point = findCard(expected);
        move(point.x(), point.y());
        key(key);
    }

    private static Point findCard(ItemStack expected) throws IllegalAccessException {
        var logic = logic();
        for (int page = 0; page < 100; page++) {
            var point = locate((x, y) -> gui().getIngredientUnderMouse(x, y).anyMatch(entry ->
                    entry.getTypedIngredient().getIngredient() instanceof ItemStack stack && ItemStack.matches(stack, expected)));
            if (point != null) return point;
            if (!logic.nextPage()) break;
        }
        throw new IllegalStateException("Missing visible stack " + expected + " in " + selected());
    }

    private static Point locate(BiPredicate<Integer, Integer> hasItem) {
        var screen = Minecraft.getInstance().gui.screen();
        for (int y = 4; y < screen.height; y += 6) {
            for (int x = 4; x < screen.width; x += 6) {
                if (hasItem.test(x, y)) return new Point(x, y);
            }
        }
        return null;
    }

    private record Point(int x, int y) {}

    private static void move(int x, int y) throws Exception {
        var client = Minecraft.getInstance();
        var window = client.getWindow();
        MOVE.invoke(client.mouseHandler, window.handle(), x * (double) window.getScreenWidth() / window.getGuiScaledWidth(),
                y * (double) window.getScreenHeight() / window.getGuiScaledHeight());
    }

    private static void inventorySlot(net.minecraft.world.item.Item item) throws Exception {
        var slot = inventory.getMenu().slots.stream().filter(s -> s.getItem().is(item)).findFirst().orElseThrow();
        move(inventory.getLeftPos() + slot.x + 8, inventory.getTopPos() + slot.y + 8);
    }

    private static void key(int key) {
        var screen = Minecraft.getInstance().gui.screen();
        var event = new KeyEvent(key, 0, 0);
        if (!NeoForge.EVENT_BUS.post(new ScreenEvent.KeyPressed.Pre(screen, event)).isCanceled()) screen.keyPressed(event);
    }

    private static void closeToInventory() {
        require(gui().getParentScreen().orElseThrow() == inventory, "original inventory is parent");
        gui().onClose();
        require(Minecraft.getInstance().gui.screen() == inventory, "close returns to same inventory");
    }

    private static void select(String type) throws IllegalAccessException {
        var logic = logic();
        var category = logic.getRecipeCategories().stream()
                .filter(entry -> entry.getRecipeType().getUid().toString().equals(type)).findFirst()
                .orElseThrow(() -> new IllegalStateException("Missing category " + type + " in " + uncheckedCategories(logic)));
        logic.setRecipeCategory(category);
        require(selected().equals(type), "selected " + type);
    }

    private static String selected() throws IllegalAccessException { return logic().getSelectedRecipeCategory().getRecipeType().getUid().toString(); }
    private static List<String> categories() throws IllegalAccessException { return uncheckedCategories(logic()); }

    private static List<String> uncheckedCategories(IRecipeGuiLogic logic) {
        return logic.getRecipeCategories().stream().map(entry -> entry.getRecipeType().getUid().toString()).toList();
    }

    private static IRecipeGuiLogic logic() throws IllegalAccessException { return (IRecipeGuiLogic) LOGIC.get(gui()); }

    private static RecipesGui gui() {
        var screen = Minecraft.getInstance().gui.screen();
        if (screen instanceof RecipesGui recipeGui) return recipeGui;
        throw new IllegalStateException("JEI recipes did not open: " + screen);
    }

    private static ItemStack stack(String id) { return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(id))); }

    private static void require(boolean passed, String message) {
        if (!passed) throw new IllegalStateException(message);
    }

    private static Method method(Class<?> owner, String name, Class<?>... args) {
        try {
            var value = owner.getDeclaredMethod(name, args);
            value.setAccessible(true);
            return value;
        } catch (ReflectiveOperationException error) { throw new ExceptionInInitializerError(error); }
    }

    private static java.lang.reflect.Field field(Class<?> owner, String name) {
        try {
            var value = owner.getDeclaredField(name);
            value.setAccessible(true);
            return value;
        } catch (ReflectiveOperationException error) { throw new ExceptionInInitializerError(error); }
    }

    @SubscribeEvent
    static void frame(RenderFrameEvent.Post event) {
        if (screenshot == null || capturing) return;
        capturing = true;
        var client = Minecraft.getInstance();
        Screenshot.grab(client.gameDirectory, screenshot, client.gameRenderer.mainRenderTarget(), 1,
                message -> client.execute(() -> {
                    Witchery.LOGGER.info("{}", message.getString());
                    screenshot = null;
                    capturing = false;
                }));
    }
}
