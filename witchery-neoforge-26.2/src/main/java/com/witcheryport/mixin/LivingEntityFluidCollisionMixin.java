package com.witcheryport.mixin;

import com.witcheryport.curse.Curses;
import com.witcheryport.registry.WitcheryItems;

import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Lets Death's Feet use the same surface collision on both sides of the connection. */
@Mixin(LivingEntity.class)
abstract class LivingEntityFluidCollisionMixin {
    @Unique
    private static final VoxelShape WITCHERY_WATER_SURFACE = Shapes.box(0, 0, 0, 1, 8.0 / 9.0, 1);

    @Inject(method = "canStandOnFluid", at = @At("HEAD"), cancellable = true)
    private void witchery$allowDeathBootsToStandOnWater(FluidState fluid, CallbackInfoReturnable<Boolean> callback) {
        if (fluid.is(FluidTags.WATER) && witchery$canUseDeathBoots()) {
            callback.setReturnValue(true);
        }
    }

    @Inject(method = "getLiquidCollisionShape", at = @At("HEAD"), cancellable = true)
    private void witchery$provideWaterSurface(CallbackInfoReturnable<VoxelShape> callback) {
        if (witchery$canUseDeathBoots()) {
            callback.setReturnValue(WITCHERY_WATER_SURFACE);
        }
    }

    @Unique
    private boolean witchery$canUseDeathBoots() {
        return (Object) this instanceof Player player && !player.isShiftKeyDown() && !player.isEyeInFluid(FluidTags.WATER)
                && player.getItemBySlot(EquipmentSlot.FEET).is(WitcheryItems.ALL.get("deathsfeet").get())
                && !Curses.has(player, Curses.SINKING);
    }
}
