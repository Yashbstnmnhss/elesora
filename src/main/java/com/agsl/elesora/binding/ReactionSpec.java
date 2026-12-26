package com.agsl.elesora.binding;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.Map;

public record ReactionSpec(ResourceLocation id, ResourceLocation base, ResourceLocation product,
                           Map<String, Double> add, ResourceLocation atmosphere, String kind,
                           String primitive, ResourceLocation releaseContent, int releaseUnits) {
    public ReactionSpec {
        if (releaseUnits < 1 || releaseUnits > 64 || releaseContent != null && (!add.isEmpty() || !"drying".equals(kind))) {
            throw new IllegalArgumentException("invalid explicit drying release");
        }
    }

    public ReactionSpec(ResourceLocation id, ResourceLocation base, ResourceLocation product,
                        Map<String, Double> add, ResourceLocation atmosphere, String kind, String primitive) {
        this(id, base, product, add, atmosphere, kind, primitive, null, 1);
    }
    public ReactionSpec(ResourceLocation id, ResourceLocation base, ResourceLocation product,
                        Map<String, Double> add, ResourceLocation atmosphere, String kind) {
        this(id, base, product, add, atmosphere, kind, "STATE");
    }

    public static DataResult<ReactionSpec> decode(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            return DataResult.error(() -> "reaction must be a json object");
        }
        JsonObject object = element.getAsJsonObject();
        if (!object.has("id") || !object.has("base") || !object.has("product")) {
            return DataResult.error(() -> "reaction requires id, base and product");
        }
        ResourceLocation id = ResourceLocation.tryParse(object.get("id").getAsString());
        ResourceLocation base = ResourceLocation.tryParse(object.get("base").getAsString());
        ResourceLocation product = ResourceLocation.tryParse(object.get("product").getAsString());
        if (id == null || base == null || product == null) {
            return DataResult.error(() -> "reaction ids must be resource locations");
        }
        Map<String, Double> add = new LinkedHashMap<>();
        if (object.has("add") && object.get("add").isJsonObject()) {
            for (Map.Entry<String, JsonElement> entry : object.getAsJsonObject("add").entrySet()) {
                add.put(entry.getKey(), entry.getValue().getAsDouble());
            }
        }
        ResourceLocation atmosphere = object.has("atmosphere")
                ? ResourceLocation.tryParse(object.get("atmosphere").getAsString()) : null;
        String kind = object.has("kind") ? object.get("kind").getAsString() : "reaction";
        String primitive = object.has("primitive") ? object.get("primitive").getAsString() : "STATE";
        try {
            var release = object.has("release_content") ? ResourceLocation.parse(object.get("release_content").getAsString()) : null;
            int units = object.has("release_units") ? object.get("release_units").getAsInt() : 1;
            return DataResult.success(new ReactionSpec(id, base, product, Map.copyOf(add), atmosphere,
                    kind, primitive, release, units));
        } catch (RuntimeException ex) {
            return DataResult.error(() -> "invalid release: " + ex.getMessage());
        }
    }
}
