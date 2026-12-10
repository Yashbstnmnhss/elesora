package com.agsl.elesora.binding;

public final class FeatureRangesHolder {
    private static volatile FeatureRanges ranges = FeatureRanges.EMPTY;

    private FeatureRangesHolder() {
    }

    public static FeatureRanges get() {
        return ranges;
    }

    public static void set(FeatureRanges value) {
        ranges = value == null ? FeatureRanges.EMPTY : value;
    }
}
