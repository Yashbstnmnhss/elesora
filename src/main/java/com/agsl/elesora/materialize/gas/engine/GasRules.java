package com.agsl.elesora.materialize.gas.engine;

import com.agsl.elesora.substance.serialization.RuleDefaults;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record GasRules(double ambientPressure, double diffusion,
                       double turbulence, double entrainment, double buoyancy,
                       double atmosphereDensity, double criticalAmount,
                       double boundaryVentRate, double throttleCooling,
                       double minFreeVolume, boolean boundaryVent, Plasma plasma) {
    private static final String RESOURCE = "data/elesora/rules/gas.json";
    private static final Codec<GasRules> STRICT_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.fieldOf("ambient_pressure").forGetter(GasRules::ambientPressure),
            Codec.DOUBLE.fieldOf("diffusion").forGetter(GasRules::diffusion),
            Codec.DOUBLE.fieldOf("turbulence").forGetter(GasRules::turbulence),
            Codec.DOUBLE.fieldOf("entrainment").forGetter(GasRules::entrainment),
            Codec.DOUBLE.fieldOf("buoyancy").forGetter(GasRules::buoyancy),
            Codec.DOUBLE.fieldOf("atmosphere_density").forGetter(GasRules::atmosphereDensity),
            Codec.DOUBLE.fieldOf("critical_amount").forGetter(GasRules::criticalAmount),
            Codec.DOUBLE.fieldOf("boundary_vent_rate").forGetter(GasRules::boundaryVentRate),
            Codec.DOUBLE.fieldOf("throttle_cooling").forGetter(GasRules::throttleCooling),
            Codec.DOUBLE.fieldOf("min_free_volume").forGetter(GasRules::minFreeVolume),
            Codec.BOOL.fieldOf("boundary_vent").forGetter(GasRules::boundaryVent),
            Plasma.CODEC.optionalFieldOf("plasma", Plasma.DEFAULT).forGetter(GasRules::plasma)
    ).apply(instance, GasRules::new));

    public GasRules(double ambientPressure, double diffusion, double turbulence, double entrainment,
                    double buoyancy, double atmosphereDensity, double criticalAmount,
                    double boundaryVentRate, double throttleCooling, double minFreeVolume, boolean boundaryVent) {
        this(ambientPressure, diffusion, turbulence, entrainment, buoyancy, atmosphereDensity, criticalAmount,
                boundaryVentRate, throttleCooling, minFreeVolume, boundaryVent, Plasma.DEFAULT);
    }

    public record Plasma(double transitionWidth, double ionizationRate, double recombinationRate,
                         double energyPerMole) {
        public static final Plasma DEFAULT = new Plasma(600.0, 0.05, 0.08, 10000.0);
        public static final Codec<Plasma> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.DOUBLE.optionalFieldOf("transition_width", DEFAULT.transitionWidth()).forGetter(Plasma::transitionWidth),
                Codec.DOUBLE.optionalFieldOf("ionization_rate", DEFAULT.ionizationRate()).forGetter(Plasma::ionizationRate),
                Codec.DOUBLE.optionalFieldOf("recombination_rate", DEFAULT.recombinationRate()).forGetter(Plasma::recombinationRate),
                Codec.DOUBLE.optionalFieldOf("energy_per_mole", DEFAULT.energyPerMole()).forGetter(Plasma::energyPerMole)
        ).apply(instance, Plasma::new));

        public Plasma {
            if (!Double.isFinite(transitionWidth) || transitionWidth <= 0.0
                    || !Double.isFinite(ionizationRate) || ionizationRate < 0.0 || ionizationRate > 1.0
                    || !Double.isFinite(recombinationRate) || recombinationRate < 0.0 || recombinationRate > 1.0
                    || !Double.isFinite(energyPerMole) || energyPerMole <= 0.0) {
                throw new IllegalArgumentException("Invalid plasma rules");
            }
        }
    }

    public static final GasRules DEFAULT = RuleDefaults.load(RESOURCE, STRICT_CODEC);
    public static final Codec<GasRules> CODEC = RuleDefaults.withDefaults(RESOURCE, STRICT_CODEC);
}
