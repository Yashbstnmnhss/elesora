package com.agsl.elesora.binding;

import java.util.Map;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record ObjectRules(double cohesion, double reactivity, double energy) {
    public static final Codec<ObjectRules> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.DOUBLE.optionalFieldOf("cohesion", 3.0).forGetter(ObjectRules::cohesion),
            Codec.DOUBLE.optionalFieldOf("reactivity", 4.0).forGetter(ObjectRules::reactivity),
            Codec.DOUBLE.optionalFieldOf("energy", 2.0).forGetter(ObjectRules::energy)
    ).apply(instance, ObjectRules::new));

    public static final ObjectRules DEFAULT = new ObjectRules(3.0, 4.0, 2.0);

    public Map<String, Double> profile() {
        return Map.of(
                "cohesion", cohesion,
                "reactivity", reactivity,
                "energy", energy
        );
    }
}
