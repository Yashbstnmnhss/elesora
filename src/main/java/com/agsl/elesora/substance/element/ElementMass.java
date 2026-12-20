package com.agsl.elesora.substance.element;

import com.agsl.elesora.substance.compound.ElementVariantKey;

import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

public final class ElementMass {
    private record Snapshot(long seed, Map<ElementVariantKey, Double> masses) {
    }

    private static volatile ElementMassModel model = ElementMassModel.DEFAULT;
    private static volatile Snapshot snapshot;
    private static final AtomicLong REVISION = new AtomicLong();

    private ElementMass() {
    }

    public static void setModel(ElementMassModel value) {
        model = value == null ? ElementMassModel.DEFAULT : value;
        REVISION.incrementAndGet();
    }

    public static ElementMassModel model() {
        return model;
    }

    public static void install(long seed, Map<ElementVariantKey, Double> masses) {
        snapshot = new Snapshot(seed, Map.copyOf(masses));
        REVISION.incrementAndGet();
    }

    public static void clear() {
        snapshot = null;
        REVISION.incrementAndGet();
    }

    public static long revision() {
        return REVISION.get();
    }

    public static double mass(ElementTable table, int elementIndex, int variantId) {
        if (table == null || elementIndex < 0 || elementIndex >= table.elements().size() || variantId < 0) {
            throw new IllegalArgumentException("Unknown element variant");
        }
        Snapshot current = snapshot;
        if (current != null && current.seed() == table.seed()) {
            Double value = current.masses().get(new ElementVariantKey(elementIndex, variantId));
            if (value == null) {
                throw new IllegalArgumentException("Element variant absent from world mass snapshot");
            }
            return value;
        }
        var variant = table.variantView(elementIndex, variantId);
        if (variant == null) {
            throw new IllegalArgumentException("Unknown element variant");
        }
        return model.mass(table.at(elementIndex), variant.coreCount()).doubleValue();
    }
}
