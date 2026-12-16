package com.agsl.elesora.binding;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;
import net.minecraft.resources.ResourceLocation;

import java.util.Collections;

public record StorageSpec(ResourceLocation block, ResourceLocation ingot, int count) {
    public static final int DEFAULT_COUNT = 9;

    public static DataResult<StorageSpec> decode(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            return DataResult.error(() -> "storage must be a json object");
        }
        JsonObject object = element.getAsJsonObject();
        if (!object.has("block") || !object.has("ingot")) {
            return DataResult.error(() -> "storage requires block and ingot");
        }
        ResourceLocation block = ResourceLocation.tryParse(object.get("block").getAsString());
        ResourceLocation ingot = ResourceLocation.tryParse(object.get("ingot").getAsString());
        int count = object.has("count") ? object.get("count").getAsInt() : DEFAULT_COUNT;
        if (block == null || ingot == null) {
            return DataResult.error(() -> "storage ids must be resource locations");
        }
        if (count <= 1) {
            return DataResult.error(() -> "storage count must be greater than one");
        }
        return DataResult.success(new StorageSpec(block, ingot, count));
    }

    public MassFactors.Edge edge() {
        return new MassFactors.Edge(block, 1, Collections.nCopies(count, ingot), 1.0);
    }
}
