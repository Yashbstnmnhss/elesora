package com.agsl.elesora.content;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.FinishAssembly;
import com.agsl.elesora.materialize.form.FormStructure;
import com.agsl.elesora.materialize.form.HeatData;
import com.agsl.elesora.materialize.liquid.ContentCell;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ElesoraComponents {
    public static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Elesora.MODID);

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<CompositionData>> COMPOSITION =
            COMPONENTS.registerComponentType("composition", builder -> builder
                    .persistent(CompositionData.CODEC)
                    .networkSynchronized(CompositionData.STREAM_CODEC));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<FinishAssembly>> FINISH_ASSEMBLY =
            COMPONENTS.registerComponentType("finish_assembly", builder -> builder
                    .persistent(FinishAssembly.CODEC)
                    .networkSynchronized(FinishAssembly.STREAM_CODEC));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ContentCell>> CONTENT_CELL =
            COMPONENTS.registerComponentType("content_cell", builder -> builder
                    .persistent(ContentCell.CODEC)
                    .networkSynchronized(ContentCell.STREAM_CODEC));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<HeatData>> HEAT =
            COMPONENTS.registerComponentType("heat", builder -> builder
                    .persistent(HeatData.CODEC)
                    .networkSynchronized(HeatData.STREAM_CODEC));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<FormStructure>> STRUCTURE =
            COMPONENTS.registerComponentType("structure", builder -> builder
                    .persistent(FormStructure.CODEC)
                    .networkSynchronized(FormStructure.STREAM_CODEC));

    private ElesoraComponents() {
    }

    public static void register(IEventBus bus) {
        COMPONENTS.register(bus);
    }
}
