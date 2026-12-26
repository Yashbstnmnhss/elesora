package com.agsl.elesora.binding.biology;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.Set;

public record OrganSpec(ResourceLocation id, String elementTag, List<ResourceLocation> ids,
                        List<String> tags, List<String> modifiers, ResourceLocation environment, Map<String, Integer> labileRoles, boolean preserveCounts, boolean retainEnvironmentMaterial) {
    public OrganSpec(ResourceLocation id, String elementTag, List<ResourceLocation> ids,
                     List<String> tags, List<String> modifiers) {
        this(id, elementTag, ids, tags, modifiers, null, Map.of(), false, true);
    }
    public OrganSpec(ResourceLocation id, String elementTag, List<ResourceLocation> ids,
                     List<String> tags, List<String> modifiers, ResourceLocation environment,
                     Map<String,Integer> labileRoles) {
        this(id,elementTag,ids,tags,modifiers,environment,labileRoles,false,true);
    }
    public static DataResult<OrganSpec> decode(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            return DataResult.error(() -> "organ must be a json object");
        }
        JsonObject object = element.getAsJsonObject();
        if (!object.has("id")) {
            return DataResult.error(() -> "organ requires id");
        }
        ResourceLocation id = ResourceLocation.tryParse(object.get("id").getAsString());
        if (id == null) {
            return DataResult.error(() -> "organ has invalid id");
        }
        String elementTag = object.has("element_tag") ? object.get("element_tag").getAsString() : null;
        List<ResourceLocation> ids = ids(object);
        List<String> tags = tags(object, "tags");
        List<String> modifiers = tags(object, "modifiers");
        if (ids.isEmpty() && tags.isEmpty()) {
            return DataResult.error(() -> "organ requires ids or tags");
        }
        ResourceLocation environment = object.has("environment")
                ? ResourceLocation.tryParse(object.get("environment").getAsString()) : null;
        if (object.has("environment") && environment == null) {
            return DataResult.error(() -> "organ has invalid environment");
        }
        Map<String, Integer> labile = new TreeMap<>();
        if (object.has("labile_roles")) {
            try {
                for (var entry : object.getAsJsonObject("labile_roles").entrySet()) {
                    int count = entry.getValue().getAsInt();
                    if (count <= 0 || ResourceLocation.tryParse(entry.getKey()) == null) {
                        return DataResult.error(() -> "invalid labile organ role");
                    }
                    labile.put(entry.getKey(), count);
                }
            } catch (RuntimeException error) {
                return DataResult.error(() -> "invalid labile organ roles: " + error.getMessage());
            }
        }
        boolean preserveCounts = object.has("preserve_counts") && object.get("preserve_counts").getAsBoolean();
        boolean retainEnvironmentMaterial = !object.has("retain_environment_material") || object.get("retain_environment_material").getAsBoolean();
        return DataResult.success(new OrganSpec(id, elementTag, ids, tags, modifiers, environment, Map.copyOf(labile), preserveCounts, retainEnvironmentMaterial));
    }

    private static List<ResourceLocation> ids(JsonObject object) {
        Set<ResourceLocation> result = new LinkedHashSet<>();
        if (object.has("ids") && object.get("ids").isJsonArray()) {
            for (JsonElement entry : object.getAsJsonArray("ids")) {
                ResourceLocation id = ResourceLocation.tryParse(entry.getAsString());
                if (id != null) {
                    result.add(id);
                }
            }
        }
        return List.copyOf(result);
    }

    private static List<String> tags(JsonObject object, String key) {
        Set<String> result = new LinkedHashSet<>();
        if (object.has(key) && object.get(key).isJsonArray()) {
            for (JsonElement entry : object.getAsJsonArray(key)) {
                String value = entry.getAsString();
                if (!value.isBlank()) {
                    result.add(value.startsWith("#") ? value.substring(1) : value);
                }
            }
        }
        return List.copyOf(result);
    }

    public boolean matches(ResourceLocation item, Set<String> itemTags) {
        if (item != null && ids.contains(item)) {
            return true;
        }
        if (itemTags == null || itemTags.isEmpty()) {
            return false;
        }
        for (String tag : tags) {
            if (itemTags.contains(tag)) {
                return true;
            }
        }
        return false;
    }
}
