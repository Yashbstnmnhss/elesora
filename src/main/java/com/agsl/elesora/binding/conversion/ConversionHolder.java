package com.agsl.elesora.binding.conversion;

import java.util.List;

public final class ConversionHolder {
    private static volatile List<ConversionSpec> conversions = List.of();

    private ConversionHolder() {
    }

    public static void set(List<ConversionSpec> value) {
        conversions = value == null ? List.of() : List.copyOf(value);
    }

    public static List<ConversionSpec> all() {
        return conversions;
    }

    public static int size() {
        return conversions.size();
    }

    public static void clear() {
        conversions = List.of();
    }
}
