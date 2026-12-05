package com.witcheryport.client;

import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryEffects;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * The double jump effect (legacy KeyboardHandler.JUMP): once off the ground, each fresh press of the jump key jumps again,
 * one extra jump per level of the effect. Player movement is client side, so this is all done here.
 */
@EventBusSubscriber(modid = Witchery.MODID, value = Dist.CLIENT)
public final class DoubleJumpHandler {
    private static boolean airborne;
    private static boolean wasDown;
    private static int remainingJumps;

    private DoubleJumpHandler() {
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.isPaused()) {
            return;
        }
        boolean down = minecraft.options.keyJump.isDown();
        if (player.onGround() || player.getAbilities().flying || player.isInWater() || player.onClimbable() || player.isPassenger()) {
            airborne = false;
            remainingJumps = 0;
        } else if (!airborne) {
            airborne = true;
            MobEffectInstance effect = player.getEffect(WitcheryEffects.ALL.get("doublejump"));
            remainingJumps = effect == null || player.getAbilities().instabuild ? 0 : 1 + effect.getAmplifier();
        } else if (down && !wasDown && remainingJumps > 0) {
            remainingJumps--;
            double lift = 0.42;
            MobEffectInstance jump = player.getEffect(MobEffects.JUMP_BOOST);
            if (jump != null) {
                lift += 0.1 * (1 + jump.getAmplifier());
            }
            Vec3 motion = player.getDeltaMovement();
            player.setDeltaMovement(motion.x, lift, motion.z);
        }
        wasDown = down;
    }
}
