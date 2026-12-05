package com.witcheryport.item;

import java.util.List;
import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;

import com.witcheryport.registry.WitcheryItems;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.entity.FuelValues;

/**
 * Brew of Combustion (legacy ItemBrewFuel): a furnace fuel made by a ritual brew of charcoal. Four strengths (legacy damage
 * 0..3, here the first custom model data number) burn for 2 400, 5 000, 10 000 and 50 000 ticks.
 */
public class BrewFuelItem extends Item {
    private static final int[] COLORS = {16754270, 16748088, 16740620, 14702848};
    private static final int[] BURN_TIMES = {2400, 5000, 10000, 50000};

    public BrewFuelItem(Properties properties) {
        super(properties);
    }

    public static ItemStack create(int tier) {
        int t = Math.max(0, Math.min(tier, 3));
        ItemStack stack = new ItemStack(WitcheryItems.ALL.get("brew.fuel").get());
        stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of((float) t), List.of(), List.of(), List.of(COLORS[t])));
        return stack;
    }

    public static int tier(ItemStack stack) {
        CustomModelData data = stack.get(DataComponents.CUSTOM_MODEL_DATA);
        Float value = data == null ? null : data.getFloat(0);
        return value == null ? 0 : Math.max(0, Math.min(value.intValue(), 3));
    }

    @Override
    public int getBurnTime(ItemStack stack, @Nullable RecipeType<?> recipeType, FuelValues fuelValues) {
        return BURN_TIMES[tier(stack)];
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display, Consumer<Component> builder, TooltipFlag flag) {
        builder.accept(Component.translatable("item.witchery.brew.fuel." + tier(stack)));
    }
}
