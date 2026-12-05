package com.witcheryport.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.witcheryport.infusion.InfernalMovement;

import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class ServerGamePacketListenerInfernalMovementMixin {
    @Shadow
    public ServerPlayer player;

    @Shadow
    private double lastGoodY;

    // Apply only to the floating timer in handleMovePlayer. Vanilla still checks speed, collision and flight abilities.
    @ModifyExpressionValue(method = "handleMovePlayer",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;mayFly()Z"))
    private boolean witchery$recognizeBatAscent(boolean mayFly, ServerboundMovePlayerPacket packet) {
        return mayFly || InfernalMovement.permitsBatAscent(player, packet.getY(lastGoodY) - lastGoodY);
    }
}
