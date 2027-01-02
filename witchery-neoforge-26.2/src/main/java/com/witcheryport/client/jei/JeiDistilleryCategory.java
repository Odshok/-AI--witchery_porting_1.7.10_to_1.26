package com.witcheryport.client.jei;

import com.witcheryport.Witchery;
import com.witcheryport.block.entity.DistilleryBlockEntity;
import com.witcheryport.brewing.DistilleryRecipes;
import com.witcheryport.brewing.DistilleryRecipes.Recipe;
import com.witcheryport.registry.WitcheryBlocks;
import com.witcheryport.registry.WitcheryItems;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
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

final class JeiDistilleryCategory implements IRecipeCategory<Recipe> {
    static final IRecipeType<Recipe> TYPE = IRecipeType.create(Witchery.MODID, "distillery", Recipe.class);
    private static final int TEXT_COLOR = 0xff404040;
    private final IDrawable icon;
    private final IDrawable arrow;
    private final IDrawable altar;

    JeiDistilleryCategory(IGuiHelper gui) {
        icon = gui.createDrawableItemStack(station());
        arrow = gui.getRecipeArrow();
        altar = gui.createDrawableItemLike(WitcheryBlocks.ALL.get("altar").get());
    }

    static ItemStack station() {
        return new ItemStack(WitcheryBlocks.ALL.get("distilleryidle").get());
    }

    @Override public IRecipeType<Recipe> getRecipeType() { return TYPE; }
    @Override public Component getTitle() { return Component.translatable("block.witchery.distilleryidle"); }
    @Override public int getWidth() { return 170; }
    @Override public int getHeight() { return 79; }
    @Override public IDrawable getIcon() { return icon; }
    @Override public Identifier getIdentifier(Recipe recipe) { return recipe.key(); }

    @Override
    public void setRecipe(IRecipeLayoutBuilder layout, Recipe recipe, IFocusGroup focuses) {
        var first = layout.addInputSlot(11, 6).setSlotName("input_0").setStandardSlotBackground();
        var second = layout.addInputSlot(33, 6).setSlotName("input_1").setStandardSlotBackground();
        if (recipe.input1() != null) first.add(recipe.input1());
        if (recipe.input2() != null) second.add(recipe.input2());
        var jars = layout.addInputSlot(22, 30).setSlotName("jars").setStandardSlotBackground();
        if (recipe.jars() > 0) {
            jars.add(new ItemStack(WitcheryItems.ALL.get("ingredient_clayjar").get(), recipe.jars()));
        }
        for (int i = 0; i < DistilleryRecipes.OUTPUT_SLOTS; i++) {
            var output = layout.addOutputSlot(94 + i % 2 * 27, 6 + i / 2 * 27)
                    .setSlotName("output_" + i).setOutputSlotBackground();
            var stack = recipe.outputs().get(i);
            if (!stack.isEmpty()) output.add(stack.copy());
        }
    }

    @Override
    public void draw(Recipe recipe, IRecipeSlotsView slots, GuiGraphicsExtractor graphics, double mouseX, double mouseY) {
        arrow.draw(graphics, 60, 16);
        altar.draw(graphics, 8, 56);
        var font = Minecraft.getInstance().font;
        graphics.text(font, Component.translatable("witchery.jei.distillery.duration", DistilleryBlockEntity.COOK_TIME),
                29, 56, TEXT_COLOR, false);
        graphics.text(font, powerLabel(), 29, 67, TEXT_COLOR, false);
    }

    static Component powerLabel() {
        float rate = DistilleryBlockEntity.POWER_PER_TICK;
        return Component.translatable("witchery.jei.distillery.power", rate, Math.round(rate * DistilleryBlockEntity.COOK_TIME));
    }
}
