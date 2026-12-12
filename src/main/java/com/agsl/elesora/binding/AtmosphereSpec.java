package com.agsl.elesora.binding;

import java.util.LinkedHashMap;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;

import net.minecraft.resources.ResourceLocation;

public record AtmosphereSpec(ResourceLocation id, Map<String, Double> media,
                             double temperature, double humidity) {
    public static DataResult<AtmosphereSpec> decode(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            return DataResult.error(() -> "atmosphere must be a json object");
        }
        JsonObject object = element.getAsJsonObject();
        if (!object.has("id")) {
            return DataResult.error(() -> "atmosphere requires id");
        }
        ResourceLocation id = ResourceLocation.tryParse(object.get("id").getAsString());
        if (id == null) {
            return DataResult.error(() -> "atmosphere id is not a resource location");
        }
        Map<String, Double> media = new LinkedHashMap<>();
        if (object.has("media") && object.get("media").isJsonObject()) {
            for (Map.Entry<String, JsonElement> entry : object.getAsJsonObject("media").entrySet()) {
                media.put(entry.getKey(), entry.getValue().getAsDouble());
            }
        }
        double temperature = object.has("temperature") ? object.get("temperature").getAsDouble() : 0.8;
        double humidity = object.has("humidity") ? object.get("humidity").getAsDouble() : 0.5;
        return DataResult.success(new AtmosphereSpec(id, Map.copyOf(media), temperature, humidity));
    }
}
