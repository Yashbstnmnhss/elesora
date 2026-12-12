package com.agsl.elesora.registration;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.materialize.device.PressureGaugeBlockEntity;
import com.agsl.elesora.materialize.device.ThermometerBlockEntity;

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

    private ModBlockEntities() {
    }

    public static void register(IEventBus bus) {
        TYPES.register(bus);
    }
}
