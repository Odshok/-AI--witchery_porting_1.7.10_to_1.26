package com.witcheryport.registry;

import java.util.LinkedHashMap;
import java.util.Map;

import com.witcheryport.Witchery;
import com.witcheryport.dimension.SpiritFluid;

import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.common.SoundActions;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/** The six legacy fluids, each with a source, a flowing variant, a liquid block and (where it existed) a bucket. */
public final class WitcheryFluids {
    public record Def(String fluid, String block, String bucket, String texture) {
        boolean spiritLiquid() {
            return fluid.equals("fluidspirit") || fluid.equals("hollowtears");
        }
    }

    public static final DeferredRegister<FluidType> FLUID_TYPES = DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, Witchery.MODID);
    public static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(Registries.FLUID, Witchery.MODID);

    public static final Map<String, Def> DEFS = new LinkedHashMap<>();
    public static final Map<String, DeferredHolder<FluidType, FluidType>> TYPES = new LinkedHashMap<>();
    public static final Map<String, DeferredHolder<Fluid, BaseFlowingFluid.Source>> SOURCES = new LinkedHashMap<>();
    public static final Map<String, DeferredHolder<Fluid, BaseFlowingFluid.Flowing>> FLOWING = new LinkedHashMap<>();

    static {
        define(new Def("fluidspirit", "spiritflowing", "bucketspirit", "flowspirit"));
        define(new Def("hollowtears", "hollowtears", "buckethollowtears", "tears"));
        define(new Def("brew", "brew", "bucketbrew", "brew"));
        define(new Def("fluiddisease", "disease", null, "disease"));
    }

    private static void define(Def def) {
        String name = def.fluid();
        DEFS.put(name, def);
        TYPES.put(name, FLUID_TYPES.register(name, () -> new FluidType(typeProperties(def))));
        SOURCES.put(name, FLUIDS.register(name, () -> def.spiritLiquid()
                ? new SpiritFluid.Source(properties(def)) : new BaseFlowingFluid.Source(properties(def))));
        FLOWING.put(name, FLUIDS.register(name + "_flowing", () -> def.spiritLiquid()
                ? new SpiritFluid.Flowing(properties(def)) : new BaseFlowingFluid.Flowing(properties(def))));
    }

    private static FluidType.Properties typeProperties(Def def) {
        FluidType.Properties props = FluidType.Properties.create();
        if (def.bucket() != null) {
            // The legacy bucket fluids use water movement. Keep their separate identities so they can still be poured in the Nether.
            props.isWaterLike(true);
        }
        if (def.spiritLiquid()) {
            boolean spirit = def.fluid().equals("fluidspirit");
            props.density(spirit ? 500 : 100).viscosity(spirit ? 2000 : 1500).sound(SoundActions.BUCKET_FILL, SoundEvents.BUCKET_FILL)
                    .sound(SoundActions.BUCKET_EMPTY, SoundEvents.BUCKET_EMPTY);
        }
        return props;
    }

    private static BaseFlowingFluid.Properties properties(Def def) {
        BaseFlowingFluid.Properties props = new BaseFlowingFluid.Properties(TYPES.get(def.fluid()), SOURCES.get(def.fluid()), FLOWING.get(def.fluid()))
                .block(() -> (LiquidBlock) WitcheryBlocks.ALL.get(def.block()).get());
        if (def.spiritLiquid()) props.tickRate(def.fluid().equals("fluidspirit") ? 10 : 7);
        if (def.fluid().equals("fluiddisease")) {
            // legacy quantaPerBlock 1: a puddle of disease never runs sideways
            props.levelDecreasePerBlock(8);
        }
        if (def.bucket() != null) {
            props.bucket(() -> WitcheryItems.ALL.get(def.bucket()).get());
        }
        return props;
    }

    private WitcheryFluids() {
    }
}
