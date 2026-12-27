package com.witcheryport.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.witcheryport.block.GoddessStatueBlock;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ServerGamePacketListenerImpl.class)
abstract class ServerGamePacketListenerGoddessMixin {
    @Shadow
    public ServerPlayer player;

    // The upper half is targeted with the base position. Retain the vanilla range and
    // horizontal checks and accept the additional height only within the statue's outline.
    @ModifyExpressionValue(method = "handleUseItemOn",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/phys/Vec3;y()D"))
    private double witchery$allowGoddessHead(double distance, ServerboundUseItemOnPacket packet) {
        if (distance <= 1.0000001 || distance > 1.5000001) return distance;
        var hit = packet.getHitResult();
        var pos = hit.getBlockPos();
        var level = player.level();
        var state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof GoddessStatueBlock)) return distance;
        Vec3 local = hit.getLocation().subtract(Vec3.atLowerCornerOf(pos));
        if (state.getShape(level, pos).bounds().inflate(0.000001).contains(local)) {
            return 1.0;
        }
        return distance;
    }
}
