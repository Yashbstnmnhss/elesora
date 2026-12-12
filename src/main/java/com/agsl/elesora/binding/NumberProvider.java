package com.agsl.elesora.binding;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.resources.ResourceLocation;

public final class NumberProvider {
    private static final int MAX_DEPTH = 32;

    private final JsonElement raw;

    private NumberProvider(JsonElement raw) {
        this.raw = raw;
    }

    public static NumberProvider of(JsonElement raw) {
        return new NumberProvider(raw);
    }

    public JsonElement raw() {
        return raw;
    }

    public double resolve(ResourceLocation context, String salt) {
        return resolve(raw, context, salt, 0);
    }

    private static double resolve(JsonElement element, ResourceLocation context, String salt, int depth) {
        if (element == null || element.isJsonNull() || depth > MAX_DEPTH) {
            return 0.0;
        }
        if (element.isJsonPrimitive()) {
            var primitive = element.getAsJsonPrimitive();
            if (primitive.isNumber()) {
                return primitive.getAsDouble();
            }
            if (primitive.isString()) {
                ResourceLocation id = ResourceLocation.tryParse(primitive.getAsString());
                return id == null ? 0.0 : NumberProviders.value(id, context, salt);
            }
            return 0.0;
        }
        if (!element.isJsonObject()) {
            return 0.0;
        }
        JsonObject object = element.getAsJsonObject();
        String type = object.has("type") ? object.get("type").getAsString() : "constant";
        if (type.contains(":")) {
            type = type.substring(type.indexOf(':') + 1);
        }
        return switch (type) {
            case "constant" -> object.has("value")
                    ? resolve(object.get("value"), context, salt, depth + 1) : 0.0;
            case "ref" -> object.has("id")
                    ? resolve(object.get("id"), context, salt, depth + 1) : 0.0;
            default -> 0.0;
        };
    }
}
