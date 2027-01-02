package com.witcheryport.client.jei;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import com.witcheryport.Witchery;
import com.witcheryport.brew.BrewRitual;
import com.witcheryport.brew.Brewing;
import com.witcheryport.item.BrewFuelItem;
import com.witcheryport.registry.WitcheryBlocks;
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

final class JeiCauldronCategory implements IRecipeCategory<JeiCauldronCategory.Entry> {
    static final IRecipeType<Entry> TYPE = IRecipeType.create(Witchery.MODID, "cauldron", Entry.class);
    private static final String LABEL = "witchery.jei.cauldron.";
    private static final int TEXT_COLOR = 0xff404040;
    private final IDrawable icon;
    private final IDrawable arrow;
    private final IDrawable water;

    record Entry(List<String> sequence, BrewRitual.Recipe recipe, int power) {
        ItemStack product() {
            return recipe.result() == null ? ItemStack.EMPTY : recipe.result().get();
        }

        int cost(int small, int medium) {
            return BrewRitual.powerCost(power, small, medium);
        }
    }

    JeiCauldronCategory(IGuiHelper gui) {
        icon = gui.createDrawableItemStack(station());
        arrow = gui.getRecipeArrow();
        water = gui.createDrawableItemStack(new ItemStack(Items.WATER_BUCKET, 3));
    }

    static List<Entry> recipes() {
        var entries = new ArrayList<Entry>();
        for (var registered : Brewing.allActions()) {
            if (!(registered instanceof BrewRitual.Action action)) continue;
            for (var recipe : action.recipes()) {
                boolean item = action.kind == BrewRitual.Kind.RECIPE && recipe.result() != null;
                boolean summon = action.kind == BrewRitual.Kind.SUMMON && recipe.creature() != null;
                if (!item && !summon) continue;
                var sequence = new ArrayList<>(recipe.needed());
                sequence.add(action.key);
                entries.add(new Entry(List.copyOf(sequence), recipe, Brewing.power(sequence)));
            }
        }
        return List.copyOf(entries);
    }

    static ItemStack station() { return new ItemStack(WitcheryBlocks.ALL.get("cauldron").get()); }

    @Override public IRecipeType<Entry> getRecipeType() { return TYPE; }
    @Override public Component getTitle() { return Component.translatable("block.witchery.cauldron"); }
    @Override public int getWidth() { return 180; }
    @Override public int getHeight() { return 91; }
    @Override public IDrawable getIcon() { return icon; }

    @Override
    public Identifier getIdentifier(Entry entry) {
        String steps = entry.sequence().stream().map(Identifier::parse)
                .map(id -> id.getNamespace() + "/" + id.getPath()).collect(Collectors.joining("//"));
        return Identifier.fromNamespaceAndPath(Witchery.MODID, "cauldron/" + steps);
    }

    @Override
    public void setRecipe(IRecipeLayoutBuilder layout, Entry entry, IFocusGroup focuses) {
        for (int i = 0; i < entry.sequence().size(); i++) {
            var stack = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(entry.sequence().get(i))));
            var slot = layout.addInputSlot(6 + i * 19, 6).setSlotName("ingredient_" + i)
                    .setStandardSlotBackground().add(stack);
            if (i == entry.sequence().size() - 1) {
                slot.addRichTooltipCallback((view, tooltip) -> tooltip.add(label("last")));
            }
        }
        var product = entry.product();
        if (!product.isEmpty()) {
            layout.addOutputSlot(155, 6).setSlotName("product").setOutputSlotBackground().add(product);
        }
    }

    @Override
    public void draw(Entry entry, IRecipeSlotsView slots, GuiGraphicsExtractor graphics, double mouseX, double mouseY) {
        int catalystX = 6 + (entry.sequence().size() - 1) * 19;
        if (entry.recipe().creature() == null) arrow.draw(graphics, 124, 6);
        graphics.fill(catalystX, 23, catalystX + 16, 25, 0xff966117);
        text(graphics, label("last"), catalystX, 27);
        if (entry.recipe().creature() != null) {
            text(graphics, label("summon", entry.recipe().creature().get().getDescription()), 6, 40);
        } else {
            var product = entry.product();
            if (product.getItem() instanceof BrewFuelItem) {
                text(graphics, label("fuel", BrewFuelItem.tier(product) + 1), 6, 40);
            } else if (product.isDamageableItem()) {
                text(graphics, label("water", product.getMaxDamage() - product.getDamageValue()), 6, 40);
            }
        }
        water.draw(graphics, 6, 50);
        text(graphics, label("heat"), 27, 55);
        text(graphics, label("power", entry.power(), entry.cost(0, 0)), 6, 70);
        text(graphics, label("circles"), 6, 81);
    }

    @Override
    public void getTooltip(ITooltipBuilder tooltip, Entry entry, IRecipeSlotsView slots, double mouseX, double mouseY) {
        if (mouseY < 80 || mouseY >= 91) return;
        tooltip.add(label("circle_axes"));
        tooltip.add(label("circle_columns"));
        tooltip.add(label("circle_none", entry.cost(0, 0), entry.cost(0, 1), entry.cost(0, 3)));
        tooltip.add(label("circle_ritual", entry.cost(1, 0), entry.cost(1, 1), entry.cost(1, 3)));
        tooltip.add(label("circle_infernal", entry.cost(3, 0), entry.cost(3, 1), entry.cost(3, 3)));
        tooltip.add(label("circle_otherwhere"));
    }

    private static void text(GuiGraphicsExtractor graphics, Component text, int x, int y) {
        graphics.text(Minecraft.getInstance().font, text, x, y, TEXT_COLOR, false);
    }

    private static Component label(String key, Object... args) {
        return Component.translatable(LABEL + key, args);
    }
}
