package com.agsl.elesora.materialize.liquid.core;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.LiquidCalibration;
import com.agsl.elesora.materialize.liquid.LiquidTint;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;

import java.util.Map;

public record FluidProperties(int density, int viscosity, int temperature, int light,
                              float motionScale, double buoyancy, boolean hot, int tint) {
    public static final FluidProperties DEFAULT = new FluidProperties(1000, 600, 300, 0,
            0.014F, 0.6, false, LiquidTint.NEUTRAL);

    public static FluidProperties of(ElementTable table, FluidContent content) {
        if (table == null || content == null || content.empty()) {
            FluidRules.Anchor neutral = FluidRules.get().anchor("neutral");
            return new FluidProperties(neutral.density(), neutral.viscosity(), neutral.temperature(),
                    neutral.light(), (float) FluidRules.get().motionBase(), FluidRules.get().buoyancyBase(),
                    false, neutral.tint());
        }
        double cohesion = 0.0;
        double energy = 0.0;
        double atoms = 0.0;
        for (Map.Entry<CompositionData, Double> entry : content.amounts().entrySet()) {
            for (ElementCount count : entry.getKey().counts()) {
                if (count.elementIndex() < 0 || count.elementIndex() >= table.elements().size()) {
                    continue;
                }
                Element element = table.at(count.elementIndex());
                double weight = count.count() * entry.getValue();
                cohesion += element.cohesion() * weight;
                energy += element.energy() * weight;
                atoms += weight;
            }
        }
        if (atoms <= 0.0) {
            return DEFAULT;
        }
        double meanCohesion = cohesion / atoms;
        double meanEnergy = energy / atoms;
        FluidRules rules = FluidRules.get();
        if (meanCohesion < 0.0) {
            FluidRules.Anchor neutral = rules.anchor("neutral");
            return new FluidProperties(neutral.density(), neutral.viscosity(), neutral.temperature(),
                    neutral.light(), (float) rules.motionBase(), rules.buoyancyBase(), false, neutral.tint());
        }
        LiquidCalibration.Mapping fit = LiquidCalibration.get();
        boolean hot = content.temperature() >= rules.phase().hotTemperature();
        int tint = tint(table, content);
        int light = fit.light(meanEnergy);
        if (hot) {
            light = Math.max(light, rules.anchor("hot").light());
            if (tint == LiquidTint.NEUTRAL) {
                tint = rules.anchor("hot").tint();
            }
        }
        float motion = (float) (rules.motionBase() + meanCohesion * rules.motionCohesion());
        double buoyancy = rules.buoyancyBase() + meanCohesion * rules.buoyancyCohesion();
        return new FluidProperties(fit.density(meanCohesion), fit.viscosity(meanCohesion),
                (int) Math.round(content.temperature()), light, motion, buoyancy, hot, tint);
    }

    private static int tint(ElementTable table, FluidContent content) {
        double total = 0.0;
        double red = 0.0;
        double green = 0.0;
        double blue = 0.0;
        for (Map.Entry<CompositionData, Double> entry : content.amounts().entrySet()) {
            double weight = VolumeModel.volume(table, Map.of(entry.getKey(), entry.getValue()));
            if (weight <= 0.0) {
                continue;
            }
            int color = LiquidTint.DEFAULT.tint(table, entry.getKey().counts());
            red += ((color >> 16) & 0xFF) * weight;
            green += ((color >> 8) & 0xFF) * weight;
            blue += (color & 0xFF) * weight;
            total += weight;
        }
        if (total <= 0.0) {
            return LiquidTint.NEUTRAL;
        }
        return (((int) Math.round(red / total)) << 16)
                | (((int) Math.round(green / total)) << 8)
                | ((int) Math.round(blue / total));
    }
}
