package com.witcheryport.client;

import com.witcheryport.Witchery;
import com.witcheryport.registry.WitcheryFluids;

import net.minecraft.client.renderer.block.FluidModel;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterFluidModelsEvent;
import net.neoforged.neoforge.client.fluid.FluidTintSource;

@EventBusSubscriber(modid = Witchery.MODID, value = Dist.CLIENT)
public final class WitcheryFluidModels {
    private WitcheryFluidModels() {
    }

    @SubscribeEvent
    static void onRegister(RegisterFluidModelsEvent event) {
        WitcheryFluids.DEFS.forEach((name, def) -> {
            Material still = new Material(Identifier.fromNamespaceAndPath(Witchery.MODID, "block/" + def.texture() + "_still"));
            Material flowing = new Material(Identifier.fromNamespaceAndPath(Witchery.MODID, "block/" + def.texture() + "_flow"));
            event.register(new FluidModel.Unbaked(still, flowing, null, (FluidTintSource) null),
                    WitcheryFluids.SOURCES.get(name).get(), WitcheryFluids.FLOWING.get(name).get());
        });
    }
}
