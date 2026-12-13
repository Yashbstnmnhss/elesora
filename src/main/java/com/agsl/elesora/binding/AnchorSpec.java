package com.agsl.elesora.binding;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;

import net.minecraft.resources.ResourceLocation;

public record AnchorSpec(String id, String mode, String origin, JsonElement require,
                         JsonElement when) {
    public static DataResult<AnchorSpec> decode(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            return DataResult.error(() -> "anchor must be a json object");
        }
        JsonObject object = element.getAsJsonObject();
        if (!object.has("id") || !object.has("require")) {
            return DataResult.error(() -> "anchor requires id and require");
        }
        String mode = object.has("mode") ? object.get("mode").getAsString() : "soft";
        String origin = object.has("origin") ? object.get("origin").getAsString() : "external";
        return DataResult.success(new AnchorSpec(object.get("id").getAsString(), mode, origin,
                object.get("require"), object.get("when")));
    }

    public AnchorSpec(String id, String mode, String origin, JsonElement require) {
        this(id, mode, origin, require, null);
    }

    public boolean hard() {
        return "hard".equals(mode);
    }

    public boolean allows(ResourceLocation target) {
        return when == null || when.isJsonNull() || Predicates.test(when, target);
    }
}
