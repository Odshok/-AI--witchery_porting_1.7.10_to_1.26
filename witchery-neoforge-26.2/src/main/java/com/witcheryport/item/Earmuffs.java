package com.witcheryport.item;

import com.witcheryport.registry.WitcheryItems;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;

/** Legacy ItemEarmuffs.isHelmWorn: earmuffs in the head slot shut out mandrake and banshee shrieks. */
public final class Earmuffs {
    private Earmuffs() {
    }

    public static boolean isWorn(LivingEntity entity) {
        return entity.getItemBySlot(EquipmentSlot.HEAD).is(WitcheryItems.ALL.get("earmuffs").get());
    }
}
