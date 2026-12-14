package com.agsl.elesora.binding;

import java.util.Map;

public record VolumeRules(double fallback, Map<String, Double> tags) {
    public static final double DEFAULT_FALLBACK = 0.1;
    public static final VolumeRules DEFAULT = new VolumeRules(DEFAULT_FALLBACK, Map.of());
}
