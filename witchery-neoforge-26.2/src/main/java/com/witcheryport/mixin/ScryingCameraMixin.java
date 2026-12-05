package com.witcheryport.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.witcheryport.client.RemoteCamera;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

@Mixin(Camera.class)
abstract class ScryingCameraMixin {
    @Shadow private Entity entity;

    @ModifyExpressionValue(method = "alignWithEntity", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Mth;lerp(FFF)F"), require = 2)
    private float witchery$viewpointHeight(float smoothedHeight) {
        return entity != null && entity == RemoteCamera.target(Minecraft.getInstance()) ? entity.getEyeHeight() : smoothedHeight;
    }
}
