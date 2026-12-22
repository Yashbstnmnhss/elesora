package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.ThermalModel;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.substance.element.ElementTable;

import java.util.LinkedHashMap;
import java.util.Map;

public final class LiquidTransfer {
    private LiquidTransfer() {
    }

    public record Split(FluidContent portion, FluidContent remaining) {
    }

    public static Split split(ElementTable table, FluidContent source, double requestedVolume) {
        if (source == null || source.empty() || !Double.isFinite(requestedVolume) || requestedVolume <= 0.0) {
            return new Split(FluidContent.EMPTY, source == null ? FluidContent.EMPTY : source);
        }
        double totalVolume = VolumeModel.volume(table, source);
        if (totalVolume <= 0.0) {
            return new Split(FluidContent.EMPTY, source);
        }
        if (requestedVolume >= totalVolume - 1.0e-12) {
            return new Split(source, FluidContent.EMPTY);
        }
        double ratio = Math.max(0.0, Math.min(1.0, requestedVolume / totalVolume));
        Map<CompositionData, Double> portion = new LinkedHashMap<>();
        Map<CompositionData, Double> remaining = new LinkedHashMap<>();
        for (Map.Entry<CompositionData, Double> entry : source.amounts().entrySet()) {
            double amount = entry.getValue();
            double taken = amount * ratio;
            if (taken > 0.0) {
                portion.put(entry.getKey(), taken);
            }
            double left = amount - taken;
            if (left > 0.0) {
                remaining.put(entry.getKey(), left);
            }
        }
        return new Split(new FluidContent(portion, source.temperature()),
                new FluidContent(remaining, source.temperature()));
    }

    public static FluidContent credit(ElementTable table, FluidContent target, FluidContent moved, double capacity) {
        FluidContent base = target == null ? FluidContent.EMPTY : target;
        if (moved == null || moved.empty()) {
            return base;
        }
        double resultVolume = VolumeModel.volume(table, base) + VolumeModel.volume(table, moved);
        if (!Double.isFinite(capacity) || resultVolume > Math.max(0.0, capacity) + 1.0e-9) {
            return null;
        }
        return ThermalModel.mix(table, base, moved);
    }
}
