package com.agsl.elesora.content;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.container.ContainerStateBlockEntity;
import com.agsl.elesora.materialize.device.PressureGaugeBlockEntity;
import com.agsl.elesora.materialize.device.ThermometerBlockEntity;
import com.agsl.elesora.materialize.form.FormBlockEntity;
import com.agsl.elesora.materialize.liquid.SubstanceLiquidBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> TYPES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Elesora.MODID);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ThermometerBlockEntity>>
            THERMOMETER = TYPES.register("thermometer", () -> BlockEntityType.Builder
            .of(ThermometerBlockEntity::new, ModBlocks.THERMOMETER.get())
            .build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<PressureGaugeBlockEntity>>
            PRESSURE_GAUGE = TYPES.register("pressure_gauge", () -> BlockEntityType.Builder
            .of(PressureGaugeBlockEntity::new, ModBlocks.PRESSURE_GAUGE.get())
            .build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SubstanceLiquidBlockEntity>>
            SUBSTANCE = TYPES.register("substance", () -> BlockEntityType.Builder
            .of(SubstanceLiquidBlockEntity::new, ModBlocks.SUBSTANCE.get())
            .build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<FormBlockEntity>>
            FORM = TYPES.register("form", () -> BlockEntityType.Builder
            .of(FormBlockEntity::new, ModBlocks.formBlocks())
            .build(null));

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<ContainerStateBlockEntity>>
            CONTAINER_STATE = TYPES.register("container_state", () -> BlockEntityType.Builder
            .of(ContainerStateBlockEntity::new, ModBlocks.CONTAINER.get())
            .build(null));

    private ModBlockEntities() {
    }

    public static void register(IEventBus bus) {
        TYPES.register(bus);
    }
}
