package com.agsl.elesora.container;

import java.util.Map;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.resources.ResourceLocation;

public record AmbientProfile(
        double altitudeFactor,
        double minPressure,
        DimensionAmbient fallback,
        Map<ResourceLocation, DimensionAmbient> dimensions
) {
    public record DimensionAmbient(double pressure, String atmosphere) {
        public static final Codec<DimensionAmbient> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.DOUBLE.fieldOf("pressure").forGetter(DimensionAmbient::pressure),
                Codec.STRING.fieldOf("atmosphere").forGetter(DimensionAmbient::atmosphere)
        ).apply(instance, DimensionAmbient::new));
    }

    public static final Codec<AmbientProfile> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.optionalFieldOf("altitude_factor", 0.35).forGetter(AmbientProfile::altitudeFactor),
            Codec.DOUBLE.optionalFieldOf("min_pressure", 0.15).forGetter(AmbientProfile::minPressure),
            DimensionAmbient.CODEC.optionalFieldOf("fallback",
                    new DimensionAmbient(1.0, "oxidizing")).forGetter(AmbientProfile::fallback),
            Codec.unboundedMap(ResourceLocation.CODEC, DimensionAmbient.CODEC)
                    .optionalFieldOf("dimensions", Map.of()).forGetter(AmbientProfile::dimensions)
    ).apply(instance, AmbientProfile::new));

    public static final AmbientProfile EMPTY = new AmbientProfile(
            0.35, 0.15, new DimensionAmbient(1.0, "oxidizing"), Map.of());

    public DimensionAmbient of(ResourceLocation dimension) {
        return dimensions.getOrDefault(dimension, fallback);
    }
}
