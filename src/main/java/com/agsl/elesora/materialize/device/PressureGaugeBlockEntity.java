package com.agsl.elesora.materialize.device;

import java.util.Locale;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import com.agsl.elesora.container.FieldManager;
import com.agsl.elesora.registration.ModBlockEntities;

public class PressureGaugeBlockEntity extends GaugeBlockEntity {
    public PressureGaugeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.PRESSURE_GAUGE.get(), pos, state);
    }

    @Override
    protected double read(Level level, BlockPos pos) {
        if (level instanceof ServerLevel serverLevel) {
            // Sample the open cell in front of the dial; the gauge block itself has no gas.
            BlockPos sample = pos.relative(level.getBlockState(pos).getValue(GaugeBlock.FACING));
            return FieldManager.state(serverLevel).gasPressureAt(sample.getX() + 0.5,
                    sample.getY() + 0.5, sample.getZ() + 0.5);
        }
        return 0.0;
    }

    @Override
    protected double min() {
        return 0.0;
    }

    @Override
    protected double max() {
        // Open-air gas sits around 0.01-0.08; seal a tank and it pegs at the top tier.
        return 0.1;
    }

    @Override
    public Component describe() {
        return Component.literal(String.format(Locale.ROOT,
                "pressure %.2f  (tier %s)", reading, tierText()));
    }

    @Override
    public Component label() {
        return Component.translatable("elesora.gauge.pressure");
    }

    @Override
    public Component value() {
        return Component.translatable("elesora.gauge.value",
                String.format(Locale.ROOT, "%.2f", reading));
    }

    @Override
    public String icon() {
        return "pressure";
    }
}
