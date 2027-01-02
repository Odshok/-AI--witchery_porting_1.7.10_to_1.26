package com.witcheryport.client.jei;

import java.util.List;
import java.util.Locale;

import com.witcheryport.Witchery;
import com.witcheryport.block.BrambleBlock;
import com.witcheryport.brewing.DistilleryRecipes;
import com.witcheryport.brewing.KettleRecipes;
import com.witcheryport.brewing.SpinningRecipes;
import com.witcheryport.client.OvenCatalogue;
import com.witcheryport.client.screen.DistilleryScreen;
import com.witcheryport.client.screen.SpinningWheelScreen;
import com.witcheryport.client.screen.WitchesOvenScreen;
import com.witcheryport.item.BrewFuelItem;
import com.witcheryport.registry.WitcheryItems;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.recipe.types.IRecipeType;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.registration.ISubtypeRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RecipesReceivedEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.jspecify.annotations.Nullable;

@JeiPlugin
public final class WitcheryJeiPlugin implements IModPlugin {
    private static final Identifier ID = Identifier.fromNamespaceAndPath(Witchery.MODID, "jei");
    private static @Nullable IJeiRuntime runtime;
    private static @Nullable ClientPacketListener runtimeConnection;
    private static @Nullable SmeltingSnapshot smelting;

    public WitcheryJeiPlugin() {
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, WitcheryJeiPlugin::receiveRecipes);
        NeoForge.EVENT_BUS.addListener(this::onLogout);
        if (!FMLEnvironment.isProduction()) {
            NeoForge.EVENT_BUS.addListener(WitcheryJeiPlugin::registerCommands);
        }
        Witchery.LOGGER.debug("Registered JEI plugin {}", ID);
    }

    @Override
    public Identifier getPluginUid() {
        return ID;
    }

    @Override
    public void registerItemSubtypes(ISubtypeRegistration registration) {
        registration.registerSubtypeInterpreter(WitcheryItems.ALL.get("brew.fuel").get(),
                (stack, context) -> BrewFuelItem.tier(stack));
        registration.registerSubtypeInterpreter(WitcheryItems.ALL.get("brew.water").get(),
                (stack, context) -> switch (stack.getDamageValue()) {
                    case 0, 50, 80, 95 -> stack.getDamageValue();
                    default -> -1;
                });
        // The kettle accepts old bramble stacks without a state as wild bramble.
        registration.registerSubtypeInterpreter(WitcheryItems.ALL.get("bramble").get(),
                (stack, context) -> !Boolean.FALSE.equals(
                        stack.getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY).get(BrambleBlock.WILD)));
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        var gui = registration.getJeiHelpers().getGuiHelper();
        registration.addRecipeCategories(new JeiOvenCategory(gui), new JeiDistilleryCategory(gui),
                new JeiSpinningCategory(gui), new JeiKettleCategory(gui), new JeiCauldronCategory(gui));
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addCraftingStation(JeiOvenCategory.TYPE, JeiOvenCategory.station());
        registration.addCraftingStation(JeiDistilleryCategory.TYPE, JeiDistilleryCategory.station());
        registration.addCraftingStation(JeiSpinningCategory.TYPE, JeiSpinningCategory.station());
        registration.addCraftingStation(JeiKettleCategory.TYPE, JeiKettleCategory.station());
        registration.addCraftingStation(JeiCauldronCategory.TYPE, JeiCauldronCategory.station());
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        addProgressClickArea(registration, WitchesOvenScreen.class, WitchesOvenScreen.PROGRESS_AREA, JeiOvenCategory.TYPE);
        addProgressClickArea(registration, DistilleryScreen.class, DistilleryScreen.PROGRESS_AREA, JeiDistilleryCategory.TYPE);
        addProgressClickArea(registration, SpinningWheelScreen.class, SpinningWheelScreen.PROGRESS_AREA, JeiSpinningCategory.TYPE);
    }

    private static <S extends AbstractContainerScreen<?>> void addProgressClickArea(IGuiHandlerRegistration registration,
            Class<S> screen, ScreenRectangle area, IRecipeType<?> recipeType) {
        registration.addRecipeClickArea(screen, area.left(), area.top(), area.width(), area.height(), recipeType);
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        registration.addRecipes(JeiDistilleryCategory.TYPE, DistilleryRecipes.all());
        registration.addRecipes(JeiSpinningCategory.TYPE, SpinningRecipes.all());
        registration.addRecipes(JeiKettleCategory.TYPE, KettleRecipes.all());
        registration.addRecipes(JeiCauldronCategory.TYPE, JeiCauldronCategory.recipes());
        var catalogue = OvenCatalogue.active();
        if (catalogue != null) {
            registration.addRecipes(JeiOvenCategory.TYPE, catalogue.batches().stream()
                    .map(batch -> new JeiOvenCategory.Recipe(batch, catalogue.fuels(), catalogue.enhancedFilter()))
                    .toList());
        }
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime available) {
        runtime = available;
        runtimeConnection = Minecraft.getInstance().getConnection();
        Witchery.LOGGER.debug("JEI runtime available for {}", ID);
    }

    @Override
    public void onRuntimeUnavailable() {
        runtime = null;
        runtimeConnection = null;
    }

    static @Nullable IJeiRuntime activeRuntime() {
        return runtimeConnection == Minecraft.getInstance().getConnection() ? runtime : null;
    }

    static @Nullable List<RecipeHolder<SmeltingRecipe>> activeSmeltingRecipes() {
        var current = smelting;
        return current != null && current.connection() == Minecraft.getInstance().getConnection()
                ? current.recipes() : null;
    }

    private static void receiveRecipes(RecipesReceivedEvent event) {
        var connection = Minecraft.getInstance().getConnection();
        if (connection == null) return;
        List<RecipeHolder<SmeltingRecipe>> recipes = event.getRecipeTypes().contains(RecipeType.SMELTING)
                ? List.copyOf(event.getRecipeMap().byType(RecipeType.SMELTING)) : List.of();
        smelting = new SmeltingSnapshot(connection, recipes);
        Witchery.LOGGER.debug("Received {} server smelting recipes, JEI was ready={}",
                recipes.size(), activeRuntime() != null);
    }

    private void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        if (smelting != null && smelting.connection().getConnection() == event.getConnection()) {
            smelting = null;
        }
        if (runtimeConnection != null && runtimeConnection.getConnection() == event.getConnection()) {
            onRuntimeUnavailable();
        }
    }

    private static void registerCommands(RegisterClientCommandsEvent event) {
        var sync = Commands.literal("sync").executes(context -> checkSync(context.getSource(), null));
        for (var expected : JeiSyncCheck.Expected.values()) {
            sync.then(Commands.literal(expected.name().toLowerCase(Locale.ROOT))
                    .executes(context -> checkSync(context.getSource(), expected)));
        }
        event.getDispatcher().register(Commands.literal("witcheryjei").then(Commands.literal("check")
                .then(Commands.literal("base").executes(context -> checkBase(context.getSource())))
                .then(Commands.literal("oven").executes(context -> checkOven(context.getSource())))
                .then(Commands.literal("distillery").executes(context -> checkDistillery(context.getSource())))
                .then(Commands.literal("spinning").executes(context -> checkSpinning(context.getSource())))
                .then(Commands.literal("kettle").executes(context -> checkKettle(context.getSource())))
                .then(Commands.literal("cauldron").executes(context -> checkCauldron(context.getSource())))
                .then(Commands.literal("navigation").executes(context -> checkNavigation(context.getSource())))
                .then(sync)));
    }

    private static int checkNavigation(CommandSourceStack source) {
        var current = activeRuntime();
        if (current == null) return reportFailure(source, "JEI check navigation skipped: waiting for JEI runtime");
        try {
            String result = JeiNavigationCheck.run(current);
            Witchery.LOGGER.info("{}", result);
            source.sendSuccess(() -> Component.literal(result), false);
            return 1;
        } catch (IllegalStateException failure) {
            return reportFailure(source, "JEI check navigation failed: " + failure.getMessage());
        }
    }

    private static int checkCauldron(CommandSourceStack source) {
        var current = activeRuntime();
        if (current == null) return reportFailure(source, "JEI check cauldron skipped: waiting for JEI runtime");
        try {
            String result = JeiCauldronCheck.run(current);
            Witchery.LOGGER.info("{}", result);
            source.sendSuccess(() -> Component.literal(result), false);
            return 1;
        } catch (IllegalStateException failure) {
            return reportFailure(source, "JEI check cauldron failed: " + failure.getMessage());
        }
    }

    private static int checkKettle(CommandSourceStack source) {
        var current = activeRuntime();
        if (current == null) return reportFailure(source, "JEI check kettle skipped: waiting for JEI runtime");
        try {
            String result = JeiKettleCheck.run(current);
            Witchery.LOGGER.info("{}", result);
            source.sendSuccess(() -> Component.literal(result), false);
            return 1;
        } catch (IllegalStateException failure) {
            return reportFailure(source, "JEI check kettle failed: " + failure.getMessage());
        }
    }

    private static int checkSpinning(CommandSourceStack source) {
        var current = activeRuntime();
        if (current == null) return reportFailure(source, "JEI check spinning skipped: waiting for JEI runtime");
        try {
            String result = JeiSpinningCheck.run(current);
            Witchery.LOGGER.info("{}", result);
            source.sendSuccess(() -> Component.literal(result), false);
            return 1;
        } catch (IllegalStateException failure) {
            return reportFailure(source, "JEI check spinning failed: " + failure.getMessage());
        }
    }

    private static int checkDistillery(CommandSourceStack source) {
        var current = activeRuntime();
        if (current == null) return reportFailure(source, "JEI check distillery skipped: waiting for JEI runtime");
        try {
            String result = JeiDistilleryCheck.run(current);
            Witchery.LOGGER.info("{}", result);
            source.sendSuccess(() -> Component.literal(result), false);
            return 1;
        } catch (IllegalStateException failure) {
            return reportFailure(source, "JEI check distillery failed: " + failure.getMessage());
        }
    }

    private static int checkOven(CommandSourceStack source) {
        var current = activeRuntime();
        var catalogue = OvenCatalogue.active();
        if (current == null || catalogue == null) {
            return reportFailure(source, "JEI check oven skipped: waiting for the server catalogue and JEI runtime");
        }
        try {
            String result = JeiOvenCheck.run(current, catalogue);
            Witchery.LOGGER.info("{}", result);
            source.sendSuccess(() -> Component.literal(result), false);
            return 1;
        } catch (IllegalStateException failure) {
            return reportFailure(source, "JEI check oven failed: " + failure.getMessage());
        }
    }

    private static int checkSync(CommandSourceStack source, JeiSyncCheck.@Nullable Expected expected) {
        var current = activeSmeltingRecipes();
        var level = Minecraft.getInstance().level;
        if (current == null || level == null) {
            return reportFailure(source, "JEI check sync skipped: no recipe snapshot for the current connection");
        }
        try {
            String result = JeiSyncCheck.run(level, current, expected);
            Witchery.LOGGER.info("JEI check sync {}", result);
            source.sendSuccess(() -> Component.literal(result), false);
            return 1;
        } catch (IllegalStateException failure) {
            return reportFailure(source, "JEI check sync failed: " + failure.getMessage());
        }
    }

    private static int checkBase(CommandSourceStack source) {
        var current = activeRuntime();
        if (current == null || Minecraft.getInstance().getConnection() == null) {
            return reportFailure(source, "JEI check base skipped: runtime is not ready for the current connection");
        }
        try {
            JeiBaseCheck.run(current);
        } catch (IllegalStateException failure) {
            return reportFailure(source, "JEI check base failed: " + failure.getMessage());
        }
        source.sendSuccess(() -> Component.literal("JEI check base passed"), false);
        return 1;
    }

    private static int reportFailure(CommandSourceStack source, String message) {
        Witchery.LOGGER.warn("{}", message);
        source.sendFailure(Component.literal(message));
        return 0;
    }

    private record SmeltingSnapshot(ClientPacketListener connection, List<RecipeHolder<SmeltingRecipe>> recipes) {}
}
