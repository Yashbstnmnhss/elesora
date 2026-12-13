package com.agsl.elesora.binding.medium;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;

public record MediumSpec(String id, String role, String item) {
    public static DataResult<MediumSpec> decode(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            return DataResult.error(() -> "medium must be a json object");
        }
        JsonObject object = element.getAsJsonObject();
        if (!object.has("id") || !object.has("role")) {
            return DataResult.error(() -> "medium requires id and role");
        }
        String item = object.has("item") ? object.get("item").getAsString() : null;
        return DataResult.success(new MediumSpec(object.get("id").getAsString(),
                object.get("role").getAsString(), item));
    }
}
