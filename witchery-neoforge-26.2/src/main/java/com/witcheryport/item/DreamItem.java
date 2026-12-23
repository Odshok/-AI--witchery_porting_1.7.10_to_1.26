package com.witcheryport.item;

import com.witcheryport.dimension.Dreaming;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Consumables;
import net.minecraft.world.level.Level;

public final class DreamItem extends Item {
    private final boolean apple;

    public DreamItem(Properties properties, boolean apple) {
        super(apple ? properties.food(new FoodProperties.Builder().nutrition(3).saturationModifier(3).alwaysEdible().build())
                : properties.stacksTo(1).component(DataComponents.CONSUMABLE, Consumables.defaultDrink().build()));
        this.apple = apple;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
        ItemStack result = super.finishUsingItem(stack, level, user);
        if (user instanceof ServerPlayer player) Dreaming.sleep(player, apple);
        return result;
    }

    public static final class Needle extends Item {
        public Needle(Properties properties) { super(properties); }

        @Override
        public InteractionResult use(Level level, Player user, InteractionHand hand) {
            if (user instanceof ServerPlayer player) {
                player.getItemInHand(hand).consume(1, player);
                Dreaming.needle(player);
            }
            return InteractionResult.SUCCESS;
        }
    }
}
