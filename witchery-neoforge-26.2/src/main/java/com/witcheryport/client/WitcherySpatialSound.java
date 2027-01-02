package com.witcheryport.client;

import com.witcheryport.Witchery;
import com.witcheryport.mixin.SoundChannelAccessor;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent;
import net.neoforged.neoforge.client.event.sound.PlayStreamingSourceEvent;
import net.neoforged.neoforge.client.event.sound.SoundEvent.SoundSourceEvent;
import org.lwjgl.openal.AL;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.SOFTSourceSpatialize;

/** OpenAL's automatic mode does not spatialize stereo buffers. Keep positional effects subject to distance and panning. */
@EventBusSubscriber(modid = Witchery.MODID, value = Dist.CLIENT)
public final class WitcherySpatialSound {
    private WitcherySpatialSound() {}

    @SubscribeEvent
    static void onBufferedSound(PlaySoundSourceEvent event) {
        spatialize(event);
    }

    @SubscribeEvent
    static void onStreamingSound(PlayStreamingSourceEvent event) {
        spatialize(event);
    }

    private static void spatialize(SoundSourceEvent event) {
        var sound = event.getSound();
        if (sound.getIdentifier().getNamespace().equals(Witchery.MODID)
                && !sound.isRelative() && sound.getAttenuation() == SoundInstance.Attenuation.LINEAR
                && AL.getCapabilities().AL_SOFT_source_spatialize) {
            int source = ((SoundChannelAccessor) event.getChannel()).witchery$getSource();
            AL10.alSourcei(source, SOFTSourceSpatialize.AL_SOURCE_SPATIALIZE_SOFT, AL10.AL_TRUE);
        }
    }
}
