package com.agsl.elesora.materialize.gas.engine;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record GasRules(double pressureScale, double ambientPressure, double diffusion,
                       double turbulence, double entrainment, double buoyancy,
                       double atmosphereDensity, double criticalAmount,
                       double boundaryVentRate, double throttleCooling,
                       double minFreeVolume, boolean boundaryVent) {
    public static final GasRules DEFAULT = new GasRules(1.0 / 300.0, 1.0, 0.05, 0.004, 0.8,
            0.6, 0.5, 0.006, 0.003, 0.5, 0.02, true);

    public static final Codec<GasRules> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.optionalFieldOf("pressure_scale", DEFAULT.pressureScale())
                    .forGetter(GasRules::pressureScale),
            Codec.DOUBLE.optionalFieldOf("ambient_pressure", DEFAULT.ambientPressure())
                    .forGetter(GasRules::ambientPressure),
            Codec.DOUBLE.optionalFieldOf("diffusion", DEFAULT.diffusion())
                    .forGetter(GasRules::diffusion),
            Codec.DOUBLE.optionalFieldOf("turbulence", DEFAULT.turbulence())
                    .forGetter(GasRules::turbulence),
            Codec.DOUBLE.optionalFieldOf("entrainment", DEFAULT.entrainment())
                    .forGetter(GasRules::entrainment),
            Codec.DOUBLE.optionalFieldOf("buoyancy", DEFAULT.buoyancy())
                    .forGetter(GasRules::buoyancy),
            Codec.DOUBLE.optionalFieldOf("atmosphere_density", DEFAULT.atmosphereDensity())
                    .forGetter(GasRules::atmosphereDensity),
            Codec.DOUBLE.optionalFieldOf("critical_amount", DEFAULT.criticalAmount())
                    .forGetter(GasRules::criticalAmount),
            Codec.DOUBLE.optionalFieldOf("boundary_vent_rate", DEFAULT.boundaryVentRate())
                    .forGetter(GasRules::boundaryVentRate),
            Codec.DOUBLE.optionalFieldOf("throttle_cooling", DEFAULT.throttleCooling())
                    .forGetter(GasRules::throttleCooling),
            Codec.DOUBLE.optionalFieldOf("min_free_volume", DEFAULT.minFreeVolume())
                    .forGetter(GasRules::minFreeVolume),
            Codec.BOOL.optionalFieldOf("boundary_vent", DEFAULT.boundaryVent())
                    .forGetter(GasRules::boundaryVent)
    ).apply(instance, GasRules::new));
}
