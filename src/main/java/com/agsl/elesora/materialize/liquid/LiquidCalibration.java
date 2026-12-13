package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

public final class LiquidCalibration {
    private static volatile Mapping mapping;

    private LiquidCalibration() {
    }

    public static Mapping get() {
        Mapping current = mapping;
        return current == null ? fromRules(FluidRules.get()) : current;
    }

    public static void reset() {
        mapping = null;
    }

    public static void calibrate(ElementTable table) {
        mapping = solve(table, FluidRules.get());
    }

    static Mapping fromRules(FluidRules rules) {
        return new Mapping(0.0, 10.0, rules.densityBase(),
                rules.densityBase() + (int) Math.round(rules.densityCohesion() * 10.0),
                rules.viscosityBase(),
                rules.viscosityBase() + (int) Math.round(rules.viscosityCohesion() * 10.0),
                0.0, 10.0, rules.lightBase(),
                Math.min(15, rules.lightBase() + (int) Math.round(rules.lightEnergy() * 10.0)));
    }

    static Mapping solve(ElementTable table, FluidRules rules) {
        FluidRules.Anchor neutral = rules.anchor("neutral");
        FluidRules.Anchor hot = rules.anchor("hot");
        double[] water = axes(table, neutral.item());
        double[] lava = axes(table, hot.item());
        if (water == null || lava == null) {
            return fromRules(rules);
        }
        return new Mapping(water[0], lava[0], neutral.density(), hot.density(),
                neutral.viscosity(), hot.viscosity(), water[1], lava[1], neutral.light(),
                hot.light());
    }

    private static double[] axes(ElementTable table, String item) {
        if (table == null || item == null || item.isEmpty()) {
            return null;
        }
        ResourceLocation id = ResourceLocation.tryParse(item);
        if (id == null) {
            return null;
        }
        List<ElementCount> counts = CompositionStore.get(id);
        if (counts.isEmpty()) {
            return null;
        }
        double cohesion = 0.0;
        double energy = 0.0;
        double atoms = 0.0;
        for (ElementCount entry : counts) {
            if (entry.elementIndex() < 0 || entry.elementIndex() >= table.elements().size()) {
                continue;
            }
            Element element = table.at(entry.elementIndex());
            cohesion += element.cohesion() * entry.count();
            energy += element.energy() * entry.count();
            atoms += entry.count();
        }
        return atoms <= 0.0 ? null : new double[]{cohesion / atoms, energy / atoms};
    }

    public record Mapping(double cohesionLow, double cohesionHigh, int densityLow, int densityHigh,
                          int viscosityLow, int viscosityHigh, double energyLow, double energyHigh,
                          int lightLow, int lightHigh) {
        private static int lerp(int low, int high, double t) {
            return (int) Math.round(low + (high - low) * t);
        }

        private static double position(double value, double low, double high) {
            double span = high - low;
            if (Math.abs(span) < 1.0e-6) {
                return 0.0;
            }
            return Math.max(0.0, Math.min(1.0, (value - low) / span));
        }

        public int density(double cohesion) {
            return lerp(densityLow, densityHigh, position(cohesion, cohesionLow, cohesionHigh));
        }

        public int viscosity(double cohesion) {
            return lerp(viscosityLow, viscosityHigh, position(cohesion, cohesionLow, cohesionHigh));
        }

        public int light(double energy) {
            return lerp(lightLow, lightHigh, position(energy, energyLow, energyHigh));
        }

        public int hotViscosity() {
            return (viscosityLow + viscosityHigh) / 2;
        }
    }
}
