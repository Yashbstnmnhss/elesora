package com.agsl.elesora.binding;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;

public record GeneratedSpec(String source, String type) {
    public static DataResult<GeneratedSpec> decode(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            return DataResult.error(() -> "generated must be a json object");
        }
        JsonObject object = element.getAsJsonObject();
        if (!object.has("source") || !object.has("type")) {
            return DataResult.error(() -> "generated requires source and type");
        }
        return DataResult.success(new GeneratedSpec(object.get("source").getAsString(),
                object.get("type").getAsString()));
    }
}
