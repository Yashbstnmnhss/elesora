package com.agsl.elesora.binding.source;

import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;

import net.minecraft.resources.ResourceLocation;

public record SourceSpec(String id, String origin, List<ResourceLocation> items) {
    public static DataResult<SourceSpec> decode(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            return DataResult.error(() -> "source must be a json object");
        }
        JsonObject object = element.getAsJsonObject();
        if (!object.has("id") || !object.has("items")) {
            return DataResult.error(() -> "source requires id and items");
        }
        String origin = object.has("origin") ? object.get("origin").getAsString() : "external";
        List<ResourceLocation> items = new ArrayList<>();
        for (JsonElement entry : object.getAsJsonArray("items")) {
            ResourceLocation id = ResourceLocation.tryParse(entry.getAsString());
            if (id == null) {
                return DataResult.error(() -> "source item is not a resource location: " + entry);
            }
            items.add(id);
        }
        if (items.isEmpty()) {
            return DataResult.error(() -> "source items is empty");
        }
        return DataResult.success(new SourceSpec(object.get("id").getAsString(), origin, List.copyOf(items)));
    }
}
