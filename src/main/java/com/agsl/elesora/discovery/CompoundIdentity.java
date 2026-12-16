package com.agsl.elesora.discovery;

import com.agsl.elesora.substance.compound.Compound;
import com.agsl.elesora.substance.compound.ElementCount;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public record CompoundIdentity(List<ElementCount> composition, long structureHash)
        implements Comparable<CompoundIdentity> {
    private static final Comparator<ElementCount> COUNT_ORDER = Comparator
            .comparingInt(ElementCount::elementIndex)
            .thenComparingInt(ElementCount::variantId);

    public CompoundIdentity {
        List<ElementCount> ordered = new ArrayList<>(composition);
        ordered.sort(COUNT_ORDER);
        composition = List.copyOf(ordered);
    }

    public static CompoundIdentity of(Compound compound) {
        return new CompoundIdentity(compound.composition(), compound.structureHash());
    }

    @Override
    public int compareTo(CompoundIdentity other) {
        int result = Long.compare(structureHash, other.structureHash);
        if (result != 0) {
            return result;
        }
        int shared = Math.min(composition.size(), other.composition.size());
        for (int i = 0; i < shared; i++) {
            ElementCount left = composition.get(i);
            ElementCount right = other.composition.get(i);
            result = COUNT_ORDER.compare(left, right);
            if (result != 0) {
                return result;
            }
            result = Integer.compare(left.count(), right.count());
            if (result != 0) {
                return result;
            }
        }
        return Integer.compare(composition.size(), other.composition.size());
    }
}
