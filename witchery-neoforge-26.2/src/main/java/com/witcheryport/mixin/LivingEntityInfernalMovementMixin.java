package com.witcheryport.mixin;

import com.witcheryport.infusion.InfernalMovement;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LivingEntity.class)
abstract class LivingEntityInfernalMovementMixin {
    @Shadow
    protected boolean jumping;

    @Inject(method = "handleRelativeFrictionAndCalculateMovement", at = @At("HEAD"))
    private void witchery$applyInfernalMovement(Vec3 input, float friction, CallbackInfoReturnable<Vec3> callback) {
        if ((Object) this instanceof Player player) {
            InfernalMovement.apply(player, jumping);
        }
    }
}
