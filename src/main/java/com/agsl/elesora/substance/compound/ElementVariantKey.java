package com.agsl.elesora.substance.compound;

public record ElementVariantKey(int elementIndex, int variantId) implements Comparable<ElementVariantKey> {
    public static ElementVariantKey of(ElementCount atom) {
        return new ElementVariantKey(atom.elementIndex(), atom.variantId());
    }

    public ElementCount withCount(int count) {
        return new ElementCount(elementIndex, variantId, count);
    }

    @Override
    public int compareTo(ElementVariantKey other) {
        int order = Integer.compare(elementIndex, other.elementIndex);
        return order != 0 ? order : Integer.compare(variantId, other.variantId);
    }
}
