package com.agsl.elesora.registration;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.materialize.liquid.SubstanceFlowing;
import com.agsl.elesora.materialize.liquid.SubstanceFluidType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

public final class ModFluids {
    public static final DeferredRegister<FluidType> TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.FLUID_TYPES, Elesora.MODID);
    public static final DeferredRegister<Fluid> FLUIDS =
            DeferredRegister.create(Registries.FLUID, Elesora.MODID);

    public static final DeferredHolder<FluidType, FluidType> SUBSTANCE_TYPE =
            TYPES.register("substance", SubstanceFluidType::new);

    private ModFluids() {
    }    public static final DeferredHolder<Fluid, SubstanceFlowing.Source> SUBSTANCE =
            FLUIDS.register("substance", () -> new SubstanceFlowing.Source(properties()));

    private static BaseFlowingFluid.Properties properties() {
        return new BaseFlowingFluid.Properties(SUBSTANCE_TYPE, SUBSTANCE, FLOWING_SUBSTANCE)
                .block(() -> ModBlocks.SUBSTANCE.get())
                .slopeFindDistance(4)
                .levelDecreasePerBlock(1)
                .tickRate(10)
                .explosionResistance(100.0F);
    }    public static final DeferredHolder<Fluid, SubstanceFlowing.Flowing> FLOWING_SUBSTANCE =
            FLUIDS.register("flowing_substance", () -> new SubstanceFlowing.Flowing(properties()));

    public static void register(IEventBus bus) {
        TYPES.register(bus);
        FLUIDS.register(bus);
    }




}
