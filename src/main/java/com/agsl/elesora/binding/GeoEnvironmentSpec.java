package com.agsl.elesora.binding;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.Map;

public record GeoEnvironmentSpec(ResourceLocation id, String category, String dimension, double depth,
                                 Map<String, Integer> roles) {
    public static DataResult<GeoEnvironmentSpec> decode(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            return DataResult.error(() -> "geo environment must be a json object");
        }
        JsonObject object = element.getAsJsonObject();
        if (!object.has("id")) {
            return DataResult.error(() -> "geo environment requires id");
        }
        ResourceLocation id = ResourceLocation.tryParse(object.get("id").getAsString());
        if (id == null) {
            return DataResult.error(() -> "geo environment id is not a resource location");
        }
        String category = object.has("category") ? object.get("category").getAsString() : "";
        String dimension = object.has("dimension") ? object.get("dimension").getAsString() : "";
        double depth = object.has("depth") ? object.get("depth").getAsDouble() : 0.0;
        Map<String, Integer> roles = new LinkedHashMap<>();
        if (object.has("roles") && object.get("roles").isJsonObject()) {
            for (Map.Entry<String, JsonElement> entry : object.getAsJsonObject("roles").entrySet()) {
                int count = entry.getValue().getAsInt();
                if (count > 0) {
                    roles.put(entry.getKey(), count);
                }
            }
        }
        if (roles.isEmpty()) {
            return DataResult.error(() -> "geo environment roles must not be empty");
        }
        return DataResult.success(new GeoEnvironmentSpec(id, category, dimension, depth, Map.copyOf(roles)));
    }

    public double factor(String role) {
        Integer count = roles.get(role);
        return count == null ? 0.0 : count;
    }
}
