package com.agsl.elesora.binding.conversion;

import java.util.List;
import net.minecraft.resources.ResourceLocation;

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

    public static boolean preservesUnit(ResourceLocation source, ResourceLocation target) {
        return conversions.stream().filter(ConversionSpec::unitPreserving)
                .flatMap(spec -> spec.pairs().stream())
                .anyMatch(pair -> !pair.from().tag() && !pair.to().tag()
                        && pair.from().location().equals(source) && pair.to().location().equals(target));
    }

    public static int size() {
        return conversions.size();
    }

    public static void clear() {
        conversions = List.of();
    }
}
