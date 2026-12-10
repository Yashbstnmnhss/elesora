package com.agsl.elesora.binding;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;

public record AnchorSpec(String id, String mode, JsonElement require) {
    public static DataResult<AnchorSpec> decode(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            return DataResult.error(() -> "anchor must be a json object");
        }
        JsonObject object = element.getAsJsonObject();
        if (!object.has("id") || !object.has("require")) {
            return DataResult.error(() -> "anchor requires id and require");
        }
        String mode = object.has("mode") ? object.get("mode").getAsString() : "soft";
        return DataResult.success(new AnchorSpec(object.get("id").getAsString(), mode, object.get("require")));
    }

    public boolean hard() {
        return "hard".equals(mode);
    }
}
