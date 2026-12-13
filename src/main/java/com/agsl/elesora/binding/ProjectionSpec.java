package com.agsl.elesora.binding;

import java.util.LinkedHashMap;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;

import net.minecraft.resources.ResourceLocation;

public record ProjectionSpec(String id, String type, String tag, boolean shareBinding,
                             Map<String, Double> profile, JsonElement when) {
    public static DataResult<ProjectionSpec> decode(JsonElement element) {
        try {
            JsonObject object = element.getAsJsonObject();
            String id = object.get("id").getAsString();
            String type = object.has("type") ? object.get("type").getAsString() : "item_tag";
            String tag = object.has("tag") ? object.get("tag").getAsString() : "";
            boolean share = !object.has("share_binding") || object.get("share_binding").getAsBoolean();
            Map<String, Double> profile = new LinkedHashMap<>();
            if (object.has("profile") && object.get("profile").isJsonObject()) {
                for (Map.Entry<String, JsonElement> entry
                        : object.getAsJsonObject("profile").entrySet()) {
                    profile.put(entry.getKey(), entry.getValue().getAsDouble());
                }
            }
            return DataResult.success(new ProjectionSpec(id, type, tag, share,
                    Map.copyOf(profile), object.get("when")));
        } catch (RuntimeException error) {
            return DataResult.error(() -> "bad projection: " + error.getMessage());
        }
    }

    public ProjectionSpec(String id, String type, String tag, boolean shareBinding,
                          Map<String, Double> profile) {
        this(id, type, tag, shareBinding, profile, null);
    }

    public String tagId() {
        return tag.startsWith("#") ? tag.substring(1) : tag;
    }

    public boolean allows(ResourceLocation target) {
        return when == null || when.isJsonNull() || Predicates.test(when, target);
    }
}
