package com.agsl.elesora.binding;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class BundleMerge {
    private BundleMerge() {
    }

    public static Bundle merge(List<Bundle> inputs) {
        Map<String, Double> total = new LinkedHashMap<>();
        for (Bundle bundle : inputs) {
            if (bundle == null) {
                continue;
            }
            for (Map.Entry<String, Double> entry : bundle.fractions().entrySet()) {
                total.merge(entry.getKey(), entry.getValue(), Double::sum);
            }
        }
        return Bundle.normalize(total);
    }

    public static Bundle weighted(List<Bundle> inputs, List<Double> weights) {
        Map<String, Double> total = new LinkedHashMap<>();
        int size = Math.min(inputs.size(), weights.size());
        for (int i = 0; i < size; i++) {
            Bundle bundle = inputs.get(i);
            double weight = weights.get(i);
            if (bundle == null || weight <= 0.0) {
                continue;
            }
            for (Map.Entry<String, Double> entry : bundle.fractions().entrySet()) {
                total.merge(entry.getKey(), entry.getValue() * weight, Double::sum);
            }
        }
        return Bundle.normalize(total);
    }
}
