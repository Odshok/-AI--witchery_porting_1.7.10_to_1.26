package com.witcheryport.client;

import org.jspecify.annotations.Nullable;

import com.mojang.serialization.MapCodec;
import com.witcheryport.Witchery;
import com.witcheryport.poppet.ShelfCompass;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.item.properties.numeric.RangeSelectItemModelProperty;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterRangeSelectItemModelPropertyEvent;

/**
 * Item model property {@code witchery:shelf_distance} (0 to 5) of the poppet shelf compass: how near the closest
 * loaded poppet shelf is to the creature holding it. Off a holder (on the ground, in a frame) it reads 0, as the
 * legacy compass was reset when dropped.
 */
@EventBusSubscriber(modid = Witchery.MODID, value = Dist.CLIENT)
public record ShelfDistanceProperty() implements RangeSelectItemModelProperty {
    public static final MapCodec<ShelfDistanceProperty> MAP_CODEC = MapCodec.unit(new ShelfDistanceProperty());

    @Override
    public float get(ItemStack stack, @Nullable ClientLevel level, @Nullable ItemOwner owner, int seed) {
        if (owner == null || owner.asLivingEntity() == null) {
            return 0.0F;
        }
        return ShelfCompass.stage(owner.level(), owner.position());
    }

    @Override
    public MapCodec<ShelfDistanceProperty> type() {
        return MAP_CODEC;
    }

    @SubscribeEvent
    static void onRegister(RegisterRangeSelectItemModelPropertyEvent event) {
        event.register(Identifier.fromNamespaceAndPath(Witchery.MODID, "shelf_distance"), MAP_CODEC);
    }
}
