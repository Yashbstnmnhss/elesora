package com.agsl.elesora.substance.element;

import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record Element(
        int index,
        int period,
        int group,
        String symbol,
        String key,
        int valence,
        double affinity,
        double cohesion,
        double reactivity,
        double energy,
        List<String> tags,
        boolean anomalous,
        int coreCount,
        double abundance,
        boolean stable
) {
    public Element(int index, int period, int group, String symbol, String key, int valence,
                   double affinity, double cohesion, double reactivity, double energy,
                   List<String> tags, boolean anomalous) {
        this(index, period, group, symbol, key, valence, affinity, cohesion, reactivity,
                energy, tags, anomalous, 0, 1.0, true);
    }

    public static final Codec<Element> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("index").forGetter(Element::index),
            Codec.INT.fieldOf("period").forGetter(Element::period),
            Codec.INT.fieldOf("group").forGetter(Element::group),
            Codec.STRING.fieldOf("symbol").forGetter(Element::symbol),
            Codec.STRING.fieldOf("key").forGetter(Element::key),
            Codec.INT.fieldOf("valence").forGetter(Element::valence),
            Codec.DOUBLE.fieldOf("affinity").forGetter(Element::affinity),
            Codec.DOUBLE.fieldOf("cohesion").forGetter(Element::cohesion),
            Codec.DOUBLE.fieldOf("reactivity").forGetter(Element::reactivity),
            Codec.DOUBLE.fieldOf("energy").forGetter(Element::energy),
            Codec.STRING.listOf().fieldOf("tags").forGetter(Element::tags),
            Codec.BOOL.fieldOf("anomalous").forGetter(Element::anomalous),
            Codec.INT.optionalFieldOf("core", 0).forGetter(Element::coreCount),
            Codec.DOUBLE.optionalFieldOf("abundance", 1.0).forGetter(Element::abundance),
            Codec.BOOL.optionalFieldOf("stable", true).forGetter(Element::stable)
    ).apply(instance, Element::new));

    public static String isotopeKey(String key, int coreCount) {
        return key + "-" + coreCount;
    }

    public Element withVariant(int core, double share, boolean isStable) {
        return new Element(index, period, group, symbol, key, valence, affinity, cohesion,
                reactivity, energy, tags, anomalous, core, share, isStable);
    }
}
