package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.ThermalModel;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.materialize.liquid.equilibrium.LiquidEquilibrium;
import com.agsl.elesora.materialize.liquid.equilibrium.PhaseAllocation;
import com.agsl.elesora.substance.element.ElementTable;

import java.util.LinkedHashMap;
import java.util.List;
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
        if (source.amounts().size() > 1) {
            LiquidEquilibrium.Result equilibrium = LiquidEquilibrium.solve(table, source,
                    FluidRules.get().v1().interaction());
            if (equilibrium.evaluated() && equilibrium.phases().size() > 1) {
                Split layered = splitLayers(source, equilibrium.phases(), requestedVolume);
                if (layered != null) {
                    return layered;
                }
            }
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

    private static Split splitLayers(FluidContent source, List<PhaseAllocation> phases,
                                     double requestedVolume) {
        double total = 0.0;
        for (PhaseAllocation phase : phases) {
            total += phase.volume();
        }
        if (!(total > 0.0)) {
            return null;
        }
        Map<CompositionData, Double> portion = new LinkedHashMap<>();
        Map<CompositionData, Double> remaining = new LinkedHashMap<>(source.amounts());
        double left = requestedVolume;
        for (int index = phases.size() - 1; index >= 0 && left > 1.0e-12; index--) {
            PhaseAllocation phase = phases.get(index);
            double phaseVolume = phase.volume();
            if (!(phaseVolume > 0.0)) {
                continue;
            }
            double take = Math.max(0.0, Math.min(left, phaseVolume));
            double ratio = Math.max(0.0, Math.min(1.0, take / phaseVolume));
            for (Map.Entry<CompositionData, Double> entry : phase.amounts().entrySet()) {
                double amount = entry.getValue();
                double taken = amount * ratio;
                if (taken > 0.0) {
                    portion.merge(entry.getKey(), taken, Double::sum);
                    double kept = remaining.getOrDefault(entry.getKey(), 0.0) - taken;
                    if (kept > 1.0e-12) {
                        remaining.put(entry.getKey(), kept);
                    } else {
                        remaining.remove(entry.getKey());
                    }
                }
            }
            left -= take;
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
