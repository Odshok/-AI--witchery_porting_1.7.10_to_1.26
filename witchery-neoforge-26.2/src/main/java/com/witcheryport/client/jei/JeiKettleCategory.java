package com.witcheryport.client.jei;

import java.util.stream.Collectors;

import com.witcheryport.Witchery;
import com.witcheryport.brewing.KettleRecipes;
import com.witcheryport.brewing.KettleRecipes.Recipe;
import com.witcheryport.familiar.Familiar;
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
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class JeiKettleCategory implements IRecipeCategory<Recipe> {
    static final IRecipeType<Recipe> TYPE = IRecipeType.create(Witchery.MODID, "kettle", Recipe.class);
    private static final String LABEL = "witchery.jei.kettle.";
    private static final String GUIDE = "witchery.guide.kettle.";
    private static final int TEXT_COLOR = 0xff404040;
    private final IDrawable icon;
    private final IDrawable arrow;
    private final IDrawable water;
    private final IDrawable bottle;

    JeiKettleCategory(IGuiHelper gui) {
        icon = gui.createDrawableItemStack(station());
        arrow = gui.getRecipeArrow();
        water = gui.createDrawableItemLike(Items.WATER_BUCKET);
        bottle = gui.createDrawableItemLike(Items.GLASS_BOTTLE);
    }

    static ItemStack station() { return new ItemStack(WitcheryBlocks.ALL.get("kettle").get()); }

    @Override public IRecipeType<Recipe> getRecipeType() { return TYPE; }
    @Override public Component getTitle() { return Component.translatable("block.witchery.kettle"); }
    @Override public int getWidth() { return 184; }
    @Override public int getHeight() { return 114; }
    @Override public IDrawable getIcon() { return icon; }

    @Override
    public Identifier getIdentifier(Recipe recipe) {
        var product = BuiltInRegistries.ITEM.getKey(recipe.output());
        String ingredients = recipe.inputs().stream().map(input -> {
            var item = BuiltInRegistries.ITEM.getKey(input.item());
            String variant = "";
            if (input.potion() != null) {
                var potion = input.potion().unwrapKey().orElseThrow().identifier();
                variant = "/potion/" + potion.getNamespace() + "/" + potion.getPath();
            } else if (input.wildBramble()) {
                variant = "/wild";
            }
            return item.getNamespace() + "/" + item.getPath() + variant;
        }).sorted().collect(Collectors.joining("."));
        return Identifier.fromNamespaceAndPath(Witchery.MODID,
                "kettle/" + product.getNamespace() + "/" + product.getPath() + "/" + ingredients);
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder layout, Recipe recipe, IFocusGroup focuses) {
        for (int i = 0; i < recipe.inputs().size(); i++) {
            var input = recipe.inputs().get(i);
            var slot = layout.addInputSlot(8 + i % 3 * 20, 7 + i / 3 * 20)
                    .setSlotName("ingredient_" + i).setStandardSlotBackground().add(input.displayStack());
            if (input.wildBramble()) {
                slot.addRichTooltipCallback((view, tooltip) -> tooltip.add(Component.translatable(GUIDE + "wild_bramble")));
            }
        }
        var result = recipe.createOutput();
        var effective = KettleRecipes.findRecipeFor(result);
        layout.addOutputSlot(124, 17).setSlotName("product").setOutputSlotBackground().add(result)
                .addRichTooltipCallback((view, tooltip) -> {
                    if (effective.hatBonus() <= 0) {
                        tooltip.add(Component.translatable(GUIDE + "no_bonus"));
                        return;
                    }
                    var robe = WitcheryItems.ALL.get(result.is(WitcheryItems.ALL.get("ingredient_brewraising").get())
                            ? "necromancerrobe" : "witchrobe").get();
                    tooltip.add(Component.translatable(LABEL + "bonus_hats"));
                    tooltip.add(Component.translatable(LABEL + "bonus_robe", new ItemStack(robe).getHoverName()));
                    tooltip.add(Component.translatable(LABEL + "bonus_toad"));
                });
    }

    @Override
    public void draw(Recipe recipe, IRecipeSlotsView slots, GuiGraphicsExtractor graphics, double mouseX, double mouseY) {
        var effective = KettleRecipes.findRecipeFor(recipe.createOutput());
        arrow.draw(graphics, 80, 17);
        water.draw(graphics, 7, 45);
        bottle.draw(graphics, 7, 68);
        text(graphics, Component.translatable(LABEL + "base"), 148, 21);
        text(graphics, Component.translatable(LABEL + "water_fire"), 28, 46);
        Component dimension = Component.translatable(GUIDE + (recipe.dimension().isEmpty() ? "anywhere" : "spiritworld"));
        text(graphics, Component.translatable(LABEL + "power_dimension", (int) recipe.power(), dimension), 28, 57);
        text(graphics, Component.translatable(LABEL + "bottle"), 28, 71);
        text(graphics, Component.translatable(LABEL + "bottler", familiar(effective.familiarType())), 28, 82);
        text(graphics, Component.translatable(LABEL + (effective.familiarType() == Familiar.NONE ? "automatic" : "manual")), 28, 93);
        if (effective.hatBonus() > 0) {
            text(graphics, Component.translatable(LABEL + "bonus", effective.hatBonus()), 28, 104);
        }
    }

    @Override
    public void getTooltip(ITooltipBuilder tooltip, Recipe recipe, IRecipeSlotsView slots, double mouseX, double mouseY) {
        if (mouseX >= 7 && mouseX < 23 && mouseY >= 68 && mouseY < 84
                && KettleRecipes.findRecipeFor(recipe.createOutput()).familiarType() == Familiar.NONE) {
            tooltip.add(Component.translatable(LABEL + "automatic_bottles"));
            tooltip.add(Component.translatable(LABEL + "automatic_receiver"));
        }
    }

    private static void text(GuiGraphicsExtractor graphics, Component text, int x, int y) {
        graphics.text(Minecraft.getInstance().font, text, x, y, TEXT_COLOR, false);
    }

    private static Component familiar(int type) {
        return Component.translatable(LABEL + switch (type) {
            case Familiar.CAT -> "cat";
            case Familiar.TOAD -> "toad";
            case Familiar.OWL -> "owl";
            default -> "any_player";
        });
    }
}
