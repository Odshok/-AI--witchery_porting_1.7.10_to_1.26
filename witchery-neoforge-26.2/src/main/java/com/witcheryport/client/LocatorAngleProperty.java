package com.witcheryport.client;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.MapCodec;
import com.witcheryport.Witchery;
import com.witcheryport.item.PlayerCompassItem;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperty;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterRangeSelectItemModelPropertyEvent;

/**
 * Item model property {@code witchery:locator_angle} (0 to 32) of the player compass: 0 unbound, else the needle frame
 * towards the bound creature as {@link PlayerCompassItem#frame} works it out. Off a holder (on the ground, in a frame)
 * it reads 0, as the legacy compass was reset when dropped.
 */
@EventBusSubscriber(modid = Witchery.MODID, value = Dist.CLIENT)
public record LocatorAngleProperty() implements RangeSelectItemModelProperty {
    public static final MapCodec<LocatorAngleProperty> MAP_CODEC = MapCodec.unit(new LocatorAngleProperty());

    @Override
    public float get(ItemStack stack, @Nullable ClientLevel level, @Nullable ItemOwner owner, int seed) {
        LivingEntity holder = owner == null ? null : owner.asLivingEntity();
        if (holder == null) {
            return 0.0F;
        }
        return PlayerCompassItem.frame(stack, holder.getX(), holder.getZ(), holder.getYRot(), holder.level().getGameTime(), seed);
    }

    @Override
    public MapCodec<LocatorAngleProperty> type() {
        return MAP_CODEC;
    }

    @SubscribeEvent
    static void onRegister(RegisterRangeSelectItemModelPropertyEvent event) {
        event.register(Identifier.fromNamespaceAndPath(Witchery.MODID, "locator_angle"), MAP_CODEC);
    }
}
