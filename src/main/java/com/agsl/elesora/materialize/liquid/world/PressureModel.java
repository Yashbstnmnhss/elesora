package com.agsl.elesora.materialize.liquid.world;

import com.agsl.elesora.container.ContainerSpec;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.substance.element.ElementTable;

import java.util.List;

public final class PressureModel {
    private PressureModel() {
    }

    public static double pressure(double gasMoles, double temperature, double freeVolume,
                                  double gasConstant) {
        if (!Double.isFinite(gasMoles) || gasMoles <= 0.0 || !Double.isFinite(temperature)
                || temperature <= 0.0) {
            return 0.0;
        }
        if (!Double.isFinite(freeVolume) || freeVolume <= 0.0) {
            return Double.POSITIVE_INFINITY;
        }
        if (!Double.isFinite(gasConstant) || gasConstant <= 0.0) {
            return 0.0;
        }
        double value = gasMoles * gasConstant * temperature / freeVolume;
        return Double.isFinite(value) ? value : Double.POSITIVE_INFINITY;
    }

    public static double weakestStrength(List<Double> wallStrengths) {
        if (wallStrengths == null || wallStrengths.isEmpty()) {
            return 0.0;
        }
        double weakest = Double.POSITIVE_INFINITY;
        for (Double strength : wallStrengths) {
            if (strength == null || !Double.isFinite(strength)) {
                continue;
            }
            weakest = Math.min(weakest, Math.max(0.0, strength));
        }
        return Double.isFinite(weakest) ? weakest : 0.0;
    }

    public static double effectiveStrength(ContainerSpec spec, List<Double> wallStrengths) {
        double specStrength = spec == null || !Double.isFinite(spec.strength())
                ? 0.0 : Math.max(0.0, spec.strength());
        if (wallStrengths == null || wallStrengths.isEmpty()) {
            return specStrength;
        }
        double wall = weakestStrength(wallStrengths);
        return spec == null ? wall : Math.min(specStrength, wall);
    }

    public record BurstPlan(boolean burst, double pressure, double strength,
                            FluidContent released, FluidContent pending,
                            double releasedGasMoles) {
        public BurstPlan {
            released = released == null ? FluidContent.EMPTY : released;
            pending = pending == null ? FluidContent.EMPTY : pending;
        }
    }

    public static BurstPlan assess(ElementTable table, FluidContent content, double strength,
                                   double gasMoles, double temperature, double freeVolume,
                                   double gasConstant, double ventCapacity) {
        double pressure = pressure(gasMoles, temperature, freeVolume, gasConstant);
        if (pressure <= Math.max(0.0, strength) + 1.0e-9 || pressure <= 0.0) {
            return new BurstPlan(false, pressure, Math.max(0.0, strength),
                    FluidContent.EMPTY, FluidContent.EMPTY, 0.0);
        }
        FluidContent base = content == null ? FluidContent.EMPTY : content;
        double volume = VolumeModel.volume(table, base);
        double movable = Math.max(0.0, Math.min(volume, Double.isFinite(ventCapacity) ? ventCapacity : 0.0));
        LiquidTransfer.Split split = LiquidTransfer.split(table, base, movable);
        return new BurstPlan(true, pressure, Math.max(0.0, strength),
                split.portion(), split.remaining(),
                Double.isFinite(gasMoles) && gasMoles > 0.0 ? gasMoles : 0.0);
    }
}
