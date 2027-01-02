package com.witcheryport.client.jei;

import com.witcheryport.Witchery;
import com.witcheryport.block.entity.SpinningWheelBlockEntity;
import com.witcheryport.brewing.SpinningRecipes.Recipe;
import com.witcheryport.registry.WitcheryBlocks;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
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

final class JeiSpinningCategory implements IRecipeCategory<Recipe> {
    static final IRecipeType<Recipe> TYPE = IRecipeType.create(Witchery.MODID, "spinning", Recipe.class);
    private static final int TEXT_COLOR = 0xff404040;
    private final IDrawable icon;
    private final IDrawable arrow;
    private final IDrawable altar;

    JeiSpinningCategory(IGuiHelper gui) {
        icon = gui.createDrawableItemStack(station());
        arrow = gui.getRecipeArrow();
        altar = gui.createDrawableItemLike(WitcheryBlocks.ALL.get("altar").get());
    }

    static ItemStack station() {
        return new ItemStack(WitcheryBlocks.ALL.get("spinningwheel").get());
    }

    @Override public IRecipeType<Recipe> getRecipeType() { return TYPE; }
    @Override public Component getTitle() { return Component.translatable("block.witchery.spinningwheel"); }
    @Override public int getWidth() { return 170; }
    @Override public int getHeight() { return 80; }
    @Override public IDrawable getIcon() { return icon; }

    @Override
    public Identifier getIdentifier(Recipe recipe) {
        var result = BuiltInRegistries.ITEM.getKey(recipe.result().getItem());
        return Identifier.fromNamespaceAndPath(Witchery.MODID, "spinning/" + result.getNamespace() + "/" + result.getPath());
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder layout, Recipe recipe, IFocusGroup focuses) {
        layout.addInputSlot(15, 9).setSlotName("fibre").setStandardSlotBackground()
                .add(new ItemStack(recipe.fibre(), recipe.fibreCount()));
        for (int i = 0; i < recipe.modifiers().size(); i++) {
            layout.addInputSlot(15 + i * 22, 32).setSlotName("modifier_" + i).setStandardSlotBackground()
                    .add(recipe.modifiers().get(i));
        }
        layout.addOutputSlot(116, 10).setSlotName("product").setOutputSlotBackground().add(recipe.result().copy());
    }

    @Override
    public void draw(Recipe recipe, IRecipeSlotsView slots, GuiGraphicsExtractor graphics, double mouseX, double mouseY) {
        arrow.draw(graphics, 72, 10);
        altar.draw(graphics, 8, 56);
        var font = Minecraft.getInstance().font;
        graphics.text(font, durationLabel(), 29, 56, TEXT_COLOR, false);
        graphics.text(font, powerLabel(), 29, 67, TEXT_COLOR, false);
    }

    static Component durationLabel() {
        return Component.translatable("witchery.jei.spinning.duration", SpinningWheelBlockEntity.TOTAL_COOK_TIME);
    }

    static Component powerLabel() {
        float rate = SpinningWheelBlockEntity.POWER_PER_TICK;
        return Component.translatable("witchery.jei.spinning.power", rate, Math.round(rate * SpinningWheelBlockEntity.TOTAL_COOK_TIME));
    }
}
