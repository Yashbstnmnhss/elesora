package com.agsl.elesora.materialize.gas.engine;

import com.agsl.elesora.substance.serialization.RuleDefaults;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record GasRules(double ambientPressure, double diffusion,
                       double turbulence, double entrainment, double buoyancy,
                       double atmosphereDensity, double criticalAmount,
                       double boundaryVentRate, double throttleCooling,
                       double minFreeVolume, boolean boundaryVent) {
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
            Codec.BOOL.fieldOf("boundary_vent").forGetter(GasRules::boundaryVent)
    ).apply(instance, GasRules::new));

    public static final GasRules DEFAULT = RuleDefaults.load(RESOURCE, STRICT_CODEC);
    public static final Codec<GasRules> CODEC = RuleDefaults.withDefaults(RESOURCE, STRICT_CODEC);
}
