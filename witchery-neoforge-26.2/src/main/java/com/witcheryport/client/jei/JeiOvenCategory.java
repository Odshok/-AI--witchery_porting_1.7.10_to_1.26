package com.witcheryport.client.jei;

import java.util.ArrayList;
import java.util.List;

import com.witcheryport.Witchery;
import com.witcheryport.brewing.OvenRecipes;
import com.witcheryport.brewing.OvenRecipes.Funnel;
import com.witcheryport.network.OvenCataloguePayload.Batch;
import com.witcheryport.network.OvenCataloguePayload.Fuel;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryItems;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.types.IRecipeType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

final class JeiOvenCategory implements IRecipeCategory<JeiOvenCategory.Recipe> {
    static final IRecipeType<Recipe> TYPE = IRecipeType.create(Witchery.MODID, "witches_oven", Recipe.class);
    static final String FUEL_SLOT = "fuel";
    private static final String TRANSLATION = "witchery.jei.oven.";
    private static final int WIDTH = 160;
    private static final int HEIGHT = 82;
    private static final int RULES_Y = 65;
    private static final int TEXT_COLOR = 0xff404040;
    private final IDrawable icon;
    private final IDrawable arrow;
    private final IDrawable flame;

    record Recipe(Batch batch, List<Fuel> fuels, boolean enhancedFilter) {}

    JeiOvenCategory(IGuiHelper gui) {
        icon = gui.createDrawableItemStack(station());
        arrow = gui.getRecipeArrow();
        flame = gui.getRecipeFlameFilled();
    }

    static ItemStack station() {
        return new ItemStack(WitcheryBlocks.ALL.get("witchesovenidle").get());
    }

    static ItemStack jar() {
        return new ItemStack(WitcheryItems.ALL.get("ingredient_clayjar").get());
    }

    @Override public IRecipeType<Recipe> getRecipeType() { return TYPE; }
    @Override public Component getTitle() { return Component.translatable("block.witchery.witchesovenidle"); }
    @Override public IDrawable getIcon() { return icon; }
    @Override public int getWidth() { return WIDTH; }
    @Override public int getHeight() { return HEIGHT; }
    @Override public Identifier getIdentifier(Recipe recipe) { return recipe.batch().key(); }
    @Override public List<Identifier> getSourceRecipeIds(Recipe recipe) { return List.of(recipe.batch().sourceRecipe()); }

    @Override
    public void setRecipe(IRecipeLayoutBuilder layout, Recipe recipe, IFocusGroup focuses) {
        layout.addInputSlot(13, 6).setSlotName("ingredient").setStandardSlotBackground()
                .add(recipe.batch().input().copy());
        layout.addInputSlot(13, 43).setSlotName(FUEL_SLOT).setStandardSlotBackground()
                .addItemStacks(recipe.fuels().stream().map(fuel -> fuel.stack().copy()).toList())
                .addRichTooltipCallback((slot, lines) -> slot.getDisplayedItemStack().ifPresent(stack -> {
                    for (Fuel fuel : recipe.fuels()) {
                        if (!ItemStack.isSameItemSameComponents(fuel.stack(), stack)) continue;
                        lines.add(label("burn", fuel.ticks()));
                        if (!fuel.remainder().isEmpty()) lines.add(label("remainder", fuel.remainder().getHoverName()));
                        break;
                    }
                }));
        layout.addOutputSlot(75, 6).setSlotName("product").setOutputSlotBackground()
                .add(recipe.batch().product().copy());
        layout.addInputSlot(55, 43).setSlotName("jar").setStandardSlotBackground()
                .add(jar()).addRichTooltipCallback((slot, lines) -> lines.add(label("jar")));
        layout.addOutputSlot(116, 43).setSlotName("fume").setOutputSlotBackground()
                .add(recipe.batch().fume().copy())
                .addRichTooltipCallback((slot, lines) -> lines.add(label("fume")));
    }

    @Override
    public void draw(Recipe recipe, IRecipeSlotsView slots, GuiGraphicsExtractor graphics, double mouseX, double mouseY) {
        arrow.draw(graphics, 42, 6);
        arrow.draw(graphics, 82, 43);
        flame.draw(graphics, 14, 25);
        var font = Minecraft.getInstance().font;
        graphics.text(font, label("ticks", OvenRecipes.BASE_COOK_TIME), 108, 10, TEXT_COLOR, false);
        graphics.text(font, label("percent", percent(OvenRecipes.BASE_FUME_CHANCE)), 139, 47, TEXT_COLOR, false);
        int color = mouseY >= RULES_Y && mouseY < HEIGHT ? 0xff274f79 : TEXT_COLOR;
        graphics.text(font, label("funnels"), 12, RULES_Y + 4, color, false);
    }

    @Override
    public void getTooltip(ITooltipBuilder tooltip, Recipe recipe, IRecipeSlotsView slots, double mouseX, double mouseY) {
        if (mouseY >= RULES_Y && mouseY < HEIGHT) tooltip.addAll(funnelRules(recipe.enhancedFilter()));
    }

    static List<Component> funnelRules(boolean enhanced) {
        Funnel none = Funnel.NONE;
        Funnel plain = Funnel.PLAIN;
        Funnel filtered = Funnel.FILTERED;
        List<Component> rules = new ArrayList<>();
        rules.add(label("orientation"));
        rules.add(label("bonus", OvenRecipes.FUNNEL_SPEEDUP, percent(plain.sideBonus(enhanced)),
                percent(filtered.sideBonus(enhanced))));
        rules.add(row("base", none, none, none, enhanced));
        rules.add(row("top", none, none, plain, enhanced));
        rules.add(row("side", plain, none, none, enhanced));
        rules.add(row("filter", filtered, none, none, enhanced));
        rules.add(row("mixed", plain, filtered, none, enhanced));
        rules.add(row("all", filtered, filtered, plain, enhanced));
        return List.copyOf(rules);
    }

    private static Component row(String key, Funnel left, Funnel right, Funnel top, boolean enhanced) {
        return label("row", label(key), OvenRecipes.cookTime(left, right, top),
                percent(OvenRecipes.fumeChance(left, right, enhanced)));
    }

    private static long percent(double value) {
        return Math.round(100 * value);
    }

    private static Component label(String key, Object... args) {
        return Component.translatable(TRANSLATION + key, args);
    }
}
