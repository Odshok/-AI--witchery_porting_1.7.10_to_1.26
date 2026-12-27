package com.witcheryport.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.witcheryport.block.AreaMarkers;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerPlayer.class)
abstract class PlayerDeathAreaMarkerMixin {
    // Run after all LivingDeathEvent listeners, including the last LOWEST listener that may cancel the death.
    @ModifyExpressionValue(method = "die",
            at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/common/CommonHooks;onLivingDeath(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/damagesource/DamageSource;)Z"))
    private boolean witchery$rememberMarkerKiller(boolean canceled, DamageSource source) {
        if (!canceled) AreaMarkers.recordKill((ServerPlayer) (Object) this, source);
        return canceled;
    }
}
