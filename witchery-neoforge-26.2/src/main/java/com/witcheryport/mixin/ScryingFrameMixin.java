package com.witcheryport.mixin;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.witcheryport.client.RemoteCamera;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.HitResult;

/** Switch only while extracting the view. Movement and interaction still use the local player. */
@Mixin(GameRenderer.class)
abstract class ScryingFrameMixin {
    @Shadow @Final private Minecraft minecraft;
    @Unique private @Nullable Entity witchery$previousCamera;
    @Unique private @Nullable Entity witchery$previousPick;
    @Unique private @Nullable HitResult witchery$previousHit;

    @Inject(method = "update", at = @At("HEAD"))
    private void witchery$prepareView(DeltaTracker tracker, CallbackInfo info) {
        Minecraft client = minecraft;
        Entity current = client.getCameraEntity();
        if (current == null || current != client.player) return;
        Entity target = RemoteCamera.target(client);
        if (target == null) return;
        witchery$previousCamera = current;
        witchery$previousPick = client.crosshairPickEntity;
        witchery$previousHit = client.hitResult;
        client.gameRenderer.mainCamera().setEntity(target);
    }

    @Inject(method = "extract", at = @At("RETURN"))
    private void witchery$restoreBody(DeltaTracker tracker, boolean advanceGameTime, CallbackInfo info) {
        if (witchery$previousCamera == null) return;
        Minecraft client = minecraft;
        client.gameRenderer.mainCamera().setEntity(witchery$previousCamera);
        client.crosshairPickEntity = witchery$previousPick;
        client.hitResult = witchery$previousHit;
        witchery$previousCamera = null;
        witchery$previousPick = null;
        witchery$previousHit = null;
    }
}
