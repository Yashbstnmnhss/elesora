package com.agsl.elesora.binding;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonElement;
import com.mojang.serialization.DataResult;

import net.minecraft.resources.ResourceLocation;

public record ClassSpec(ResourceLocation id, JsonElement when, Map<String, Double> profile,
                        int elementsMax, double heteroBias, double chainBias, double ringBias) {
    public static DataResult<ClassSpec> decode(JsonElement element) {
        try {
            var object = element.getAsJsonObject();
            ResourceLocation id = ResourceLocation.parse(object.get("id").getAsString());
            Map<String, Double> profile = new LinkedHashMap<>();
            if (object.has("profile") && object.get("profile").isJsonObject()) {
                for (Map.Entry<String, JsonElement> entry
                        : object.getAsJsonObject("profile").entrySet()) {
                    profile.put(entry.getKey(), entry.getValue().getAsDouble());
                }
            }
            var formula = object.has("formula_bias") && object.get("formula_bias").isJsonObject()
                    ? object.getAsJsonObject("formula_bias") : null;
            int elementsMax = formula != null && formula.has("elements_max")
                    ? formula.get("elements_max").getAsInt() : 0;
            double hetero = formula != null && formula.has("hetero_bias")
                    ? formula.get("hetero_bias").getAsDouble() : 0.0;
            double chain = formula != null && formula.has("chain_bias")
                    ? formula.get("chain_bias").getAsDouble() : 0.0;
            double ring = formula != null && formula.has("ring_bias")
                    ? formula.get("ring_bias").getAsDouble() : 0.0;
            return DataResult.success(new ClassSpec(id, object.get("when"),
                    Map.copyOf(profile), elementsMax, hetero, chain, ring));
        } catch (RuntimeException error) {
            return DataResult.error(() -> "bad class: " + error.getMessage());
        }
    }

    public static final class Holder {
        private static volatile List<ClassSpec> specs = List.of();

        private Holder() {
        }

        public static void set(List<ClassSpec> value) {
            specs = value == null ? List.of() : List.copyOf(value);
        }

        public static ClassSpec match(ResourceLocation target) {
            for (ClassSpec spec : specs) {
                if (Predicates.test(spec.when(), target)) {
                    return spec;
                }
            }
            return null;
        }

        public static int size() {
            return specs.size();
        }
    }
}
