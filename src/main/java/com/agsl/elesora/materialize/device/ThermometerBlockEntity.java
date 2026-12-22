package com.agsl.elesora.materialize.device;

import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.content.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Locale;

public class ThermometerBlockEntity extends GaugeBlockEntity {
    public ThermometerBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.THERMOMETER.get(), pos, state);
    }

    @Override
    protected double read(Level level, BlockPos pos) {
        if (level instanceof ServerLevel serverLevel) {
            BlockPos sample = pos.relative(level.getBlockState(pos).getValue(GaugeBlock.FACING));
            return FieldManager.temperatureAt(serverLevel, sample);
        }
        return 0.0;
    }

    @Override
    protected double min() {
        return 250.0;
    }

    @Override
    protected double max() {
        return 900.0;
    }

    @Override
    public Component describe() {
        return Component.translatable("elesora.gauge.describe.temperature",
                String.format(Locale.ROOT, "%.1f", reading), tierText());
    }

    @Override
    public Component label() {
        return Component.translatable("elesora.gauge.temperature");
    }

    @Override
    public Component value() {
        return Component.translatable("elesora.gauge.value.temperature",
                String.format(Locale.ROOT, "%.1f", reading));
    }

    @Override
    public String icon() {
        return "temperature";
    }
}
