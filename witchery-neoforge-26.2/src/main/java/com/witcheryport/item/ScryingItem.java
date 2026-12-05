package com.witcheryport.item;

import com.witcheryport.prediction.RemoteViewing;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** An address used by the crystal ball while the player holds use. */
public class ScryingItem extends Item {
    public ScryingItem(Properties properties) {
        super(properties);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity user) {
        return 1200;
    }

    @Override
    public boolean releaseUsing(ItemStack stack, Level level, LivingEntity user, int remaining) {
        if (user instanceof ServerPlayer player) RemoteViewing.stop(player);
        return false;
    }
}
