package com.witcheryport.item;

import java.util.function.Consumer;

import com.witcheryport.registry.WitcheryItems;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;

/** A waystone whose destination is a named living creature. */
public final class CreatureWaystoneItem extends Item {
    public CreatureWaystoneItem(Properties properties) {
        super(properties);
    }

    public static boolean isBoundWaystone(ItemStack stack) {
        return stack.getItem() instanceof CreatureWaystoneItem || stack.is(WitcheryItems.ALL.get("ingredient_waystonebound").get());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
        lines.accept(PoppetItem.bindingLine(stack, false));
    }
}
