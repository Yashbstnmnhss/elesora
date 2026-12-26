package com.agsl.elesora.content;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.binding.FinishAssembly;
import com.agsl.elesora.binding.IngredientInventory;
import com.agsl.elesora.binding.CraftingWitness;
import com.agsl.elesora.materialize.form.FormStructure;
import com.agsl.elesora.materialize.form.HeatData;
import com.agsl.elesora.materialize.liquid.ContentCell;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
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

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<IngredientInventory>> INGREDIENT_INVENTORY =
            COMPONENTS.registerComponentType("ingredient_inventory", builder -> builder
                    .persistent(IngredientInventory.CODEC)
                    .networkSynchronized(IngredientInventory.STREAM_CODEC));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.agsl.elesora.materialize.BiologicalAcquisition>> BIOLOGICAL_ACQUISITION =
            COMPONENTS.registerComponentType("biological_acquisition",builder->builder
                    .persistent(com.agsl.elesora.materialize.BiologicalAcquisition.CODEC)
                    .networkSynchronized(com.agsl.elesora.materialize.BiologicalAcquisition.STREAM_CODEC));
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<com.agsl.elesora.materialize.BiologicalAcquisition>> COATING_ACQUISITION =
            COMPONENTS.registerComponentType("coating_acquisition",builder->builder
                    .persistent(com.agsl.elesora.materialize.BiologicalAcquisition.CODEC)
                    .networkSynchronized(com.agsl.elesora.materialize.BiologicalAcquisition.STREAM_CODEC));

    /** One actually consumed but quantitatively uncalibrated surface input per item. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<net.minecraft.resources.ResourceLocation>> OWNED_COATING =
            COMPONENTS.registerComponentType("owned_coating", builder -> builder
                    .persistent(net.minecraft.resources.ResourceLocation.CODEC)
                    .networkSynchronized(net.minecraft.resources.ResourceLocation.STREAM_CODEC));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<CraftingWitness>> CRAFTING_WITNESS =
            COMPONENTS.registerComponentType("crafting_witness", builder -> builder
                    .persistent(CraftingWitness.CODEC)
                    .networkSynchronized(CraftingWitness.STREAM_CODEC));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<HeatData>> HEAT =
            COMPONENTS.registerComponentType("heat", builder -> builder
                    .persistent(HeatData.CODEC)
                    .networkSynchronized(HeatData.STREAM_CODEC));

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<FormStructure>> STRUCTURE =
            COMPONENTS.registerComponentType("structure", builder -> builder
                    .persistent(FormStructure.CODEC)
                    .networkSynchronized(FormStructure.STREAM_CODEC));

    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Elesora.MODID);
    public static final DeferredHolder<AttachmentType<?>, AttachmentType<CompoundTag>> PLACED_FINISH =
            ATTACHMENTS.register("placed_finish", () -> AttachmentType.builder(() -> new CompoundTag())
                    .serialize(CompoundTag.CODEC, tag -> !tag.isEmpty()).build());

    public static final DeferredHolder<AttachmentType<?>, AttachmentType<CompoundTag>> EXCHANGES =
            ATTACHMENTS.register("inventory_exchanges", () -> AttachmentType.builder(() -> new CompoundTag())
                    .serialize(CompoundTag.CODEC, tag -> !tag.isEmpty()).build());

    private ElesoraComponents() {
    }

    public static void register(IEventBus bus) {
        COMPONENTS.register(bus);
        ATTACHMENTS.register(bus);
    }
}
