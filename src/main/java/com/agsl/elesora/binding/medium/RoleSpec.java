package com.agsl.elesora.binding.medium;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;

public record RoleSpec(String id, String tag, String property, String order) {
    public static DataResult<RoleSpec> decode(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            return DataResult.error(() -> "role must be a json object");
        }
        JsonObject object = element.getAsJsonObject();
        if (!object.has("id")) {
            return DataResult.error(() -> "role requires id");
        }
        String tag = object.has("tag") ? object.get("tag").getAsString() : null;
        String property = object.has("property") ? object.get("property").getAsString() : null;
        String order = object.has("order") ? object.get("order").getAsString() : "max";
        if (tag == null && property == null) {
            return DataResult.error(() -> "role requires tag or property");
        }
        if (property != null && !selectable(property)) {
            return DataResult.error(() -> "role property is not selectable: " + property);
        }
        if (!"max".equals(order) && !"min".equals(order)) {
            return DataResult.error(() -> "role order must be max or min");
        }
        return DataResult.success(new RoleSpec(object.get("id").getAsString(), tag, property, order));
    }

    private static boolean selectable(String property) {
        return switch (property) {
            case "valence", "affinity", "cohesion", "reactivity", "energy" -> true;
            default -> false;
        };
    }
}
