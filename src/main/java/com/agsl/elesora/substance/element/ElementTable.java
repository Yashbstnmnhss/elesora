package com.agsl.elesora.substance.element;

import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

public record ElementTable(long seed, List<Element> elements) {
    public static final Codec<ElementTable> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.LONG.optionalFieldOf("seed", 0L).forGetter(ElementTable::seed),
            Element.CODEC.listOf().fieldOf("elements").forGetter(ElementTable::elements)
    ).apply(instance, ElementTable::new));

    public com.agsl.elesora.binding.isotope.IsotopeVariants.Variant variantView(
            int elementIndex, int variantId) {
        if (elementIndex < 0 || elementIndex >= elements.size()) {
            return null;
        }
        java.util.List<com.agsl.elesora.binding.isotope.IsotopeVariants.Variant> variants =
                com.agsl.elesora.binding.isotope.IsotopeVariants.of(seed, elements.get(elementIndex));
        return variantId >= 0 && variantId < variants.size() ? variants.get(variantId) : null;
    }

    public int periods() {
        return elements.stream().mapToInt(Element::period).max().orElse(0);
    }

    public List<Element> period(int period) {
        return elements.stream().filter(e -> e.period() == period).toList();
    }

    public Element at(int index) {
        return elements.get(index);
    }
}
