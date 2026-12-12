package com.agsl.elesora;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import com.agsl.elesora.binding.CompositionData;

public final class ElesoraComponents {
    public static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Elesora.MODID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<CompositionData>> COMPOSITION =
            COMPONENTS.registerComponentType("composition", builder -> builder
                    .persistent(CompositionData.CODEC)
                    .networkSynchronized(CompositionData.STREAM_CODEC));

    private ElesoraComponents() {
    }
}
