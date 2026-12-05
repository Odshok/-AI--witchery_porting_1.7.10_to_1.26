package com.witcheryport.client;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.MapCodec;
import com.witcheryport.Witchery;
import com.witcheryport.item.LeonardsUrnItem;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperty;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterRangeSelectItemModelPropertyEvent;

@EventBusSubscriber(modid = Witchery.MODID, value = Dist.CLIENT)
public record UrnCapacityProperty() implements RangeSelectItemModelProperty {
    private static final MapCodec<UrnCapacityProperty> CODEC = MapCodec.unit(new UrnCapacityProperty());

    @Override
    public float get(ItemStack stack, @Nullable ClientLevel level, @Nullable ItemOwner owner, int seed) {
        return LeonardsUrnItem.capacity(stack);
    }

    @Override
    public MapCodec<UrnCapacityProperty> type() {
        return CODEC;
    }

    @SubscribeEvent
    static void register(RegisterRangeSelectItemModelPropertyEvent event) {
        event.register(Identifier.fromNamespaceAndPath(Witchery.MODID, "urn_capacity"), CODEC);
    }
}
