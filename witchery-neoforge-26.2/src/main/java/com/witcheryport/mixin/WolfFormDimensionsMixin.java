package com.witcheryport.mixin;

import com.witcheryport.werewolf.WerewolfPlayer;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Avatar.class)
abstract class WolfFormDimensionsMixin {
    private static final EntityDimensions WITCHERY_WOLF_SIZE =
            EntityDimensions.scalable(0.6F, 0.8F).withEyeHeight(0.8F * 0.92F);

    @Inject(method = "getDefaultDimensions", at = @At("HEAD"), cancellable = true)
    private void witchery$wolfDimensions(Pose pose, CallbackInfoReturnable<EntityDimensions> callback) {
        if ((Object) this instanceof Player player && WerewolfPlayer.form(player) == WerewolfPlayer.FORM_WOLF) {
            callback.setReturnValue(WITCHERY_WOLF_SIZE);
        }
    }
}
