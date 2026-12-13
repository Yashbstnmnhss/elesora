package com.agsl.elesora.binding;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonElement;
import com.mojang.serialization.DataResult;

import net.minecraft.resources.ResourceLocation;

public record FieldSpec(ResourceLocation id, ResourceLocation dimension,
                        Map<String, Double> bias, Map<String, Double> abundance, String phase) {
    public static DataResult<FieldSpec> decode(JsonElement element) {
        try {
            var object = element.getAsJsonObject();
            ResourceLocation id = ResourceLocation.parse(object.get("id").getAsString());
            ResourceLocation dimension = ResourceLocation.parse(object.get("dimension").getAsString());
            Map<String, Double> bias = read(object, "bias");
            Map<String, Double> abundance = read(object, "abundance");
            for (String key : abundance.keySet()) {
                if (!key.startsWith("role:") && !key.startsWith("tag:")) {
                    return DataResult.error(() -> "field abundance must use role: or tag: keys, "
                            + "never concrete elements: " + key);
                }
            }
            String phase = object.has("phase") ? object.get("phase").getAsString() : null;
            return DataResult.success(new FieldSpec(id, dimension, Map.copyOf(bias),
                    Map.copyOf(abundance), phase));
        } catch (RuntimeException error) {
            return DataResult.error(() -> "bad field: " + error.getMessage());
        }
    }

    private static Map<String, Double> read(com.google.gson.JsonObject object, String key) {
        Map<String, Double> values = new LinkedHashMap<>();
        if (object.has(key) && object.get(key).isJsonObject()) {
            for (Map.Entry<String, JsonElement> entry : object.getAsJsonObject(key).entrySet()) {
                values.put(entry.getKey(), entry.getValue().getAsDouble());
            }
        }
        return values;
    }

    public static final class Holder {
        private static volatile List<FieldSpec> specs = List.of();

        private Holder() {
        }

        public static void set(List<FieldSpec> value) {
            specs = value == null ? List.of() : List.copyOf(value);
        }

        public static Map<String, Double> biasFor(ResourceLocation dimension) {
            Map<String, Double> merged = new LinkedHashMap<>();
            for (FieldSpec spec : specs) {
                if (!spec.dimension().equals(dimension)) {
                    continue;
                }
                spec.bias().forEach((axis, value) -> merged.merge(axis, value, Double::sum));
            }
            return Map.copyOf(merged);
        }

        public static Map<String, Double> abundanceFor(ResourceLocation dimension) {
            Map<String, Double> merged = new LinkedHashMap<>();
            for (FieldSpec spec : specs) {
                if (!spec.dimension().equals(dimension)) {
                    continue;
                }
                spec.abundance().forEach((key, value) -> merged.merge(key, value, Double::sum));
            }
            return Map.copyOf(merged);
        }

        public static int size() {
            return specs.size();
        }
    }

    public static double abundanceMultiplier(ResourceLocation dimension,
                                             List<String> roles, List<String> tags) {
        Map<String, Double> weights = Holder.abundanceFor(dimension);
        double multiplier = 1.0;
        if (roles != null) {
            for (String role : roles) {
                multiplier *= weights.getOrDefault("role:" + role, 1.0);
            }
        }
        if (tags != null) {
            for (String tag : tags) {
                multiplier *= weights.getOrDefault("tag:" + tag, 1.0);
            }
        }
        return multiplier;
    }
}
