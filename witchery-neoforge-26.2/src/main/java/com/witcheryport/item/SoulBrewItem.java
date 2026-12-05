package com.witcheryport.item;

import com.witcheryport.infusion.SpellKnowledge;

import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Consumables;
import net.minecraft.world.level.Level;

public final class SoulBrewItem extends Item {
    private final String spell;

    public SoulBrewItem(Properties properties, String spell) {
        super(properties.component(DataComponents.CONSUMABLE, Consumables.defaultDrink().build()));
        this.spell = spell;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity user) {
        if (user instanceof ServerPlayer player) {
            SpellKnowledge.learn(player, spell);
        }
        return super.finishUsingItem(stack, level, user);
    }
}
