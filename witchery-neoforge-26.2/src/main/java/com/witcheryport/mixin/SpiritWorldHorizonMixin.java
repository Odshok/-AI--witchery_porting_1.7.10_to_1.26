package com.witcheryport.mixin;

import com.witcheryport.registry.WitcheryDimensions;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.LevelHeightAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ClientLevel.ClientLevelData.class)
abstract class SpiritWorldHorizonMixin {
    @Inject(method = "getHorizonHeight", at = @At("HEAD"), cancellable = true)
    private void witchery$spiritHorizon(LevelHeightAccessor level, CallbackInfoReturnable<Double> result) {
        if (level instanceof ClientLevel client && client.dimension() == WitcheryDimensions.SPIRIT_WORLD) {
            result.setReturnValue(0.0);
        }
    }
}
