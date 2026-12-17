package com.agsl.elesora.materialize.liquid;

import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.List;

public record LiquidProperties(int density, int viscosity, int temperature, int light,
                               float motionScale, double buoyancy, boolean hot, int tint) {
    public static final LiquidProperties DEFAULT = new LiquidProperties(1000, 600, 300, 0,
            0.014F, 0.6, false, LiquidTint.NEUTRAL);

    public static final Codec<LiquidProperties> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.optionalFieldOf("density", DEFAULT.density()).forGetter(LiquidProperties::density),
            Codec.INT.optionalFieldOf("viscosity", DEFAULT.viscosity()).forGetter(LiquidProperties::viscosity),
            Codec.INT.optionalFieldOf("temperature", DEFAULT.temperature())
                    .forGetter(LiquidProperties::temperature),
            Codec.INT.optionalFieldOf("light", DEFAULT.light()).forGetter(LiquidProperties::light),
            Codec.FLOAT.optionalFieldOf("motion_scale", DEFAULT.motionScale())
                    .forGetter(LiquidProperties::motionScale),
            Codec.DOUBLE.optionalFieldOf("buoyancy", DEFAULT.buoyancy())
                    .forGetter(LiquidProperties::buoyancy),
            Codec.BOOL.optionalFieldOf("hot", DEFAULT.hot()).forGetter(LiquidProperties::hot),
            Codec.INT.optionalFieldOf("tint", DEFAULT.tint()).forGetter(LiquidProperties::tint)
    ).apply(instance, LiquidProperties::new));

    public static LiquidProperties of(ElementTable table, List<ElementCount> counts) {
        return of(table, counts, FluidRules.get().temperature(), LiquidTint.DEFAULT);
    }

    public static LiquidProperties of(ElementTable table, List<ElementCount> counts,
                                      double temperature) {
        return of(table, counts, temperature, LiquidTint.DEFAULT);
    }

    public static LiquidProperties of(ElementTable table, List<ElementCount> counts,
                                      double temperature, LiquidTint.Resolver tintResolver) {
        FluidRules rules = FluidRules.get();
        double cohesion = mean(table, counts, "cohesion");
        double energy = mean(table, counts, "energy");
        if (cohesion < 0.0) {
            FluidRules.Anchor neutral = rules.anchor("neutral");
            return new LiquidProperties(neutral.density(), neutral.viscosity(),
                    neutral.temperature(), neutral.light(), (float) rules.motionBase(),
                    rules.buoyancyBase(), false, neutral.tint());
        }
        LiquidCalibration.Mapping fit = LiquidCalibration.get();
        int density = fit.density(cohesion);
        int viscosity = fit.viscosity(cohesion);
        boolean hot = temperature >= FluidRules.get().phase().hotTemperature();
        int light = fit.light(energy);
        float motion = (float) (rules.motionBase() + cohesion * rules.motionCohesion());
        double buoyancy = rules.buoyancyBase() + cohesion * rules.buoyancyCohesion();
        int tint = tintResolver.tint(table, counts);
        if (hot) {
            light = Math.max(light, rules.anchor("hot").light());
            if (tint == LiquidTint.NEUTRAL) {
                tint = rules.anchor("hot").tint();
            }
        }
        return new LiquidProperties(density, viscosity, (int) Math.round(temperature), light,
                motion, buoyancy, hot, tint);
    }

    private static double mean(ElementTable table, List<ElementCount> counts, String axis) {
        if (table == null || counts == null || counts.isEmpty()) {
            return -1.0;
        }
        double total = 0.0;
        double atoms = 0.0;
        for (ElementCount entry : counts) {
            if (entry.elementIndex() < 0 || entry.elementIndex() >= table.elements().size()) {
                continue;
            }
            Element element = table.at(entry.elementIndex());
            double value = switch (axis) {
                case "cohesion" -> element.cohesion();
                case "energy" -> element.energy();
                default -> 0.0;
            };
            total += value * entry.count();
            atoms += entry.count();
        }
        return atoms <= 0.0 ? -1.0 : total / atoms;
    }
}
