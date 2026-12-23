package com.witcheryport.mixin;

import com.witcheryport.dimension.Nightmares;
import com.witcheryport.registry.WitcheryDimensions;
import net.minecraft.world.attribute.EnvironmentAttributeSystem;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.timeline.Timelines;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EnvironmentAttributeSystem.class)
abstract class DreamSkyMixin {
    @Inject(method = "addDefaultLayers", at = @At("RETURN"))
    private static void witchery$dreamSky(EnvironmentAttributeSystem.Builder layers, Level level, CallbackInfo ci) {
        if (level.dimension() != WitcheryDimensions.SPIRIT_WORLD) return;
        layers.addTimeBasedLayer(EnvironmentAttributes.SUN_ANGLE, (v, t) -> Nightmares.sky(level) == 0 ? v : 180f);
        layers.addTimeBasedLayer(EnvironmentAttributes.MOON_ANGLE, (v, t) -> Nightmares.sky(level) == 0 ? v : 0f);
        layers.addTimeBasedLayer(EnvironmentAttributes.SKY_LIGHT_LEVEL,
                (v, t) -> Nightmares.sky(level) == 0 ? v : Timelines.NIGHT_SKY_LIGHT_LEVEL);
        layers.addTimeBasedLayer(EnvironmentAttributes.SKY_LIGHT_FACTOR,
                (v, t) -> Nightmares.sky(level) == 0 ? v : Timelines.NIGHT_SKY_LIGHT_FACTOR);
        layers.addTimeBasedLayer(EnvironmentAttributes.SKY_LIGHT_COLOR,
                (v, t) -> Nightmares.sky(level) == 0 ? v : Timelines.NIGHT_SKY_LIGHT_COLOR);
        layers.addTimeBasedLayer(EnvironmentAttributes.SKY_COLOR, (v, t) -> Nightmares.sky(level) == 0 ? v : 0xff000000);
        // WorldProviderDreamWorld scales red and green by 0.06 at midnight.
        layers.addTimeBasedLayer(EnvironmentAttributes.FOG_COLOR, (v, t) -> switch (Nightmares.sky(level)) {
            case Nightmares.NIGHTMARE -> 0xff000f00;
            case Nightmares.DEMONIC -> 0xff0f0000;
            default -> v;
        });
    }
}
