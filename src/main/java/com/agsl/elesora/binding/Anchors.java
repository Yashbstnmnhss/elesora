package com.agsl.elesora.binding;

import com.agsl.elesora.binding.query.Binding;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.resources.ResourceLocation;

public final class Anchors {
    private static final String[] NESTED = {"require", "constraints", "all_of", "any_of", "terms", "not", "term", "child"};

    private Anchors() {
    }

    public static boolean anchored(ResourceLocation id) {
        return anchorOf(id) != null;
    }

    public static String originOf(ResourceLocation id) {
        AnchorSpec spec = anchorOf(id);
        return spec == null ? null : spec.origin();
    }

    public static boolean hard(ResourceLocation id) {
        AnchorSpec spec = anchorOf(id);
        return spec != null && spec.hard();
    }

    private static AnchorSpec anchorOf(ResourceLocation id) {
        if (id == null) {
            return null;
        }
        String target = id.toString();
        for (AnchorSpec spec : BindingRulesHolder.get().anchors()) {
            if (matches(spec.require(), target)) {
                return spec;
            }
        }
        return null;
    }

    private static boolean matches(JsonElement element, String id) {
        if (element == null || element.isJsonNull()) {
            return false;
        }
        if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) {
                if (matches(child, id)) {
                    return true;
                }
            }
            return false;
        }
        if (!element.isJsonObject()) {
            return false;
        }
        JsonObject object = element.getAsJsonObject();
        String type = object.has("type") ? object.get("type").getAsString() : "";
        if (type.startsWith("elesora:")) {
            type = type.substring("elesora:".length());
        }
        if ("item_id".equals(type) && object.has("id")) {
            return id.equals(object.get("id").getAsString());
        }
        for (String key : NESTED) {
            if (object.has(key) && matches(object.get(key), id)) {
                return true;
            }
        }
        return false;
    }
}
