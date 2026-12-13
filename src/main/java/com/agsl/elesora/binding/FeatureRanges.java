package com.agsl.elesora.binding;

import java.util.HashMap;
import java.util.Map;

public record FeatureRanges(Map<String, double[]> sorted) {
    public static final FeatureRanges EMPTY = new FeatureRanges(Map.of());

    private static double rank(double[] values, double value) {
        int low = 0;
        int high = values.length;
        while (low < high) {
            int mid = (low + high) >>> 1;
            if (values[mid] < value) {
                low = mid + 1;
            } else {
                high = mid;
            }
        }
        int first = low;
        high = values.length;
        while (low < high) {
            int mid = (low + high) >>> 1;
            if (values[mid] <= value) {
                low = mid + 1;
            } else {
                high = mid;
            }
        }
        double position = (first + low - 1) / 2.0;
        return position / (values.length - 1);
    }

    public Map<String, Double> normalize(Map<String, Double> features) {
        Map<String, Double> normalized = new HashMap<>();
        for (Map.Entry<String, Double> entry : features.entrySet()) {
            double[] values = sorted.get(entry.getKey());
            if (values == null || values.length < 2) {
                normalized.put(entry.getKey(), 0.0);
                continue;
            }
            normalized.put(entry.getKey(), rank(values, entry.getValue()));
        }
        return Map.copyOf(normalized);
    }
}
