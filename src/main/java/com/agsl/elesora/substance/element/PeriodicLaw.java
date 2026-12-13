package com.agsl.elesora.substance.element;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.List;

public record PeriodicLaw(
        List<Integer> rowLengths,
        int rowJitter,
        List<Integer> valenceSequence,
        Trend affinity,
        Trend cohesion,
        Trend reactivity,
        Trend energy,
        double valenceMatchChance,
        double tagMatchChance,
        double minorTagChance,
        double exceptionRate
) {
    public static final Codec<PeriodicLaw> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.listOf().fieldOf("row_lengths").forGetter(PeriodicLaw::rowLengths),
            Codec.INT.fieldOf("row_jitter").forGetter(PeriodicLaw::rowJitter),
            Codec.INT.listOf().fieldOf("valence_sequence").forGetter(PeriodicLaw::valenceSequence),
            Trend.CODEC.fieldOf("affinity").forGetter(PeriodicLaw::affinity),
            Trend.CODEC.fieldOf("cohesion").forGetter(PeriodicLaw::cohesion),
            Trend.CODEC.fieldOf("reactivity").forGetter(PeriodicLaw::reactivity),
            Trend.CODEC.fieldOf("energy").forGetter(PeriodicLaw::energy),
            Codec.DOUBLE.fieldOf("valence_match_chance").forGetter(PeriodicLaw::valenceMatchChance),
            Codec.DOUBLE.fieldOf("tag_match_chance").forGetter(PeriodicLaw::tagMatchChance),
            Codec.DOUBLE.fieldOf("minor_tag_chance").forGetter(PeriodicLaw::minorTagChance),
            Codec.DOUBLE.fieldOf("exception_rate").forGetter(PeriodicLaw::exceptionRate)
    ).apply(instance, PeriodicLaw::new));

    public static final PeriodicLaw DEFAULT = new PeriodicLaw(
            List.of(2, 8, 8, 18, 18),
            1,
            List.of(1, 2, 3, 4, 3, 2, 1, 0),
            new Trend(2.0, 0.35, 0.25, 0.30, 0.20),
            new Trend(2.0, 0.0, 0.45, 0.0, 0.30),
            new Trend(5.0, -0.40, 0.0, 0.20, 0.30),
            new Trend(1.5, 0.15, 0.30, 0.10, 0.20),
            0.7, 0.75, 0.2, 0.06
    );
}
