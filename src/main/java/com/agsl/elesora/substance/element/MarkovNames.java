package com.agsl.elesora.substance.element;

import java.util.Locale;
import java.util.Map;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record MarkovNames(
        Map<String, Integer> initialWeights,
        Map<String, Integer> lengthWeights,
        Map<String, Map<String, Integer>> transitions,
        Map<String, String> phaseSuffixes
) {
    public static final Codec<MarkovNames> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.unboundedMap(Codec.STRING, Codec.INT).fieldOf("times").forGetter(MarkovNames::initialWeights),
            Codec.unboundedMap(Codec.STRING, Codec.INT).fieldOf("length").forGetter(MarkovNames::lengthWeights),
            Codec.unboundedMap(Codec.STRING, Codec.unboundedMap(Codec.STRING, Codec.INT))
                    .fieldOf("next").forGetter(MarkovNames::transitions),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("phase_suffix", Map.of())
                    .forGetter(MarkovNames::phaseSuffixes)
    ).apply(instance, MarkovNames::new));

    public String suffixFor(String phaseKey) {
        return phaseSuffixes.getOrDefault(phaseKey.toLowerCase(Locale.ROOT), "");
    }

    public static final MarkovNames DEFAULT = new MarkovNames(
            Map.of("a", 1, "e", 1, "i", 1, "o", 1, "t", 1),
            Map.of("3", 1, "4", 1, "5", 1, "6", 1),
            Map.of(
                    "a", Map.of("e", 1, "t", 1),
                    "e", Map.of("a", 1, "n", 1),
                    "i", Map.of("n", 1, "s", 1),
                    "o", Map.of("n", 1, "r", 1),
                    "t", Map.of("a", 1, "e", 1, "h", 1)
            ),
            Map.of()
    );
}
