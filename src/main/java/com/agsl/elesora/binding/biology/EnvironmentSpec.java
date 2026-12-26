package com.agsl.elesora.binding.biology;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public record EnvironmentSpec(ResourceLocation id, String role, int count,
                              List<String> categories, List<String> dimensions) {
    public static DataResult<EnvironmentSpec> decode(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            return DataResult.error(() -> "environment must be a json object");
        }
        JsonObject object = element.getAsJsonObject();
        if (!object.has("id")) {
            return DataResult.error(() -> "environment requires id");
        }
        ResourceLocation id = ResourceLocation.tryParse(object.get("id").getAsString());
        if (id == null) {
            return DataResult.error(() -> "environment has invalid id");
        }
        String role = object.has("role") ? object.get("role").getAsString() : null;
        int count = object.has("count") ? object.get("count").getAsInt() : 1;
        if (count < 0) {
            return DataResult.error(() -> "environment count must not be negative");
        }
        return DataResult.success(new EnvironmentSpec(id, role, count, strings(object, "categories"),
                strings(object, "dimensions")));
    }

    private static List<String> strings(JsonObject object, String key) {
        Set<String> result = new LinkedHashSet<>();
        if (object.has(key) && object.get(key).isJsonArray()) {
            for (JsonElement entry : object.getAsJsonArray(key)) {
                String value = entry.getAsString();
                if (!value.isBlank()) {
                    result.add(value);
                }
            }
        }
        return List.copyOf(result);
    }

    public boolean matchesDimension(ResourceLocation dimension) {
        return dimension != null && dimensions.contains(dimension.toString());
    }

    public boolean matchesCategory(String category) {
        return category != null && categories.stream().anyMatch(value -> value.equalsIgnoreCase(category));
    }
}
