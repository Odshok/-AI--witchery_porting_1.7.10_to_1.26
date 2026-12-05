package com.witcheryport.item;

import java.util.function.Consumer;

import com.witcheryport.menu.LeonardsUrnMenu;
import com.witcheryport.registry.WitcheryComponents;

import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/** A handheld container for one splash brew per Leonard symbol. */
public final class LeonardsUrnItem extends Item {
    public static final int MAX_SLOTS = 4;

    public LeonardsUrnItem(Properties properties) {
        super(properties.stacksTo(1).rarity(Rarity.EPIC).component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true));
    }

    public static int capacity(ItemStack urn) {
        return urn.getOrDefault(WitcheryComponents.URN_CAPACITY.get(), 1);
    }

    public static boolean isBrew(ItemStack stack) {
        return stack.getItem() instanceof BrewBottleItem && BrewBottleItem.isSplash(stack);
    }

    public static NonNullList<ItemStack> contents(ItemStack urn) {
        NonNullList<ItemStack> items = NonNullList.withSize(capacity(urn), ItemStack.EMPTY);
        urn.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(items);
        return items;
    }

    public static void store(ItemStack urn, NonNullList<ItemStack> items) {
        urn.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(items));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display, Consumer<Component> lines, TooltipFlag flag) {
        int slots = capacity(stack);
        lines.accept(Component.translatable("item.witchery.leonardsurn.capacity", slots));
        lines.accept(Component.translatable("item.witchery.leonardsurn.spells"));
        if (slots < MAX_SLOTS) {
            lines.accept(Component.translatable("item.witchery.leonardsurn.upgrade"));
        }
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer server) {
            ItemStack urn = server.getItemInHand(hand);
            // Older versions registered the urn as a stackable item.
            if (urn.getCount() > 1) {
                ItemStack remainder = urn.copyWithCount(urn.getCount() - 1);
                remainder.remove(DataComponents.CONTAINER);
                urn.setCount(1);
                server.getInventory().placeItemBackInInventory(remainder);
            }
            server.openMenu(new SimpleMenuProvider((id, inventory, owner) -> new LeonardsUrnMenu(id, inventory, hand, urn),
                    urn.getHoverName()), buffer -> {
                buffer.writeEnum(hand);
                buffer.writeByte(capacity(urn));
            });
        }
        return InteractionResult.SUCCESS;
    }
}
