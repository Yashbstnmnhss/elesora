package com.agsl.elesora.binding.form;

import com.agsl.elesora.binding.PredicateSpecs;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Map;
import java.util.function.Consumer;

public final class PropertyPredicate {
    private static final int MAX_DEPTH = 16;

    private PropertyPredicate() {
    }

    public static boolean validate(JsonElement element, Consumer<String> warn) {
        return validate(element, 0, warn);
    }

    public static boolean test(JsonElement element, Map<String, Double> properties) {
        if (element == null || properties == null) {
            return false;
        }
        return evaluate(element, properties, 0);
    }

    private static boolean validate(JsonElement element, int depth, Consumer<String> warn) {
        if (element == null || element.isJsonNull() || depth > MAX_DEPTH) {
            warn.accept("requires predicate must be a bounded object or array");
            return false;
        }
        if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) {
                if (!validate(child, depth + 1, warn)) {
                    return false;
                }
            }
            return true;
        }
        if (!element.isJsonObject()) {
            warn.accept("requires predicate must be an object or array");
            return false;
        }
        JsonObject object = element.getAsJsonObject();
        String condition = string(object, "condition");
        switch (condition) {
            case "all_of", "elesora:all_of", "minecraft:all_of",
                    "any_of", "elesora:any_of", "minecraft:any_of" -> {
                JsonElement terms = object.get("terms");
                if (terms == null || !terms.isJsonArray() || terms.getAsJsonArray().isEmpty()) {
                    warn.accept("requires " + condition + " needs a non-empty terms array");
                    return false;
                }
                for (JsonElement child : terms.getAsJsonArray()) {
                    if (!validate(child, depth + 1, warn)) {
                        return false;
                    }
                }
                return true;
            }
            case "not", "elesora:not", "minecraft:inverted", "inverted" -> {
                JsonElement term = object.has("term") ? object.get("term") : object.get("child");
                if (term == null) {
                    warn.accept("requires " + condition + " needs a term");
                    return false;
                }
                return validate(term, depth + 1, warn);
            }
            case "reference", "elesora:reference", "minecraft:reference" -> {
                String name = string(object, "name");
                if (name.isEmpty()) {
                    warn.accept("requires reference needs a name");
                    return false;
                }
                return true;
            }
            case "elesora:material_property" -> {
                String property = string(object, "property");
                if (property.isEmpty()) {
                    warn.accept("requires material_property needs property");
                    return false;
                }
                if (!object.has("min") && !object.has("max")) {
                    warn.accept("requires material_property needs min or max");
                    return false;
                }
                if (object.has("min") && !object.get("min").isJsonPrimitive()) {
                    warn.accept("requires material_property min must be numeric");
                    return false;
                }
                if (object.has("max") && !object.get("max").isJsonPrimitive()) {
                    warn.accept("requires material_property max must be numeric");
                    return false;
                }
                return true;
            }
            default -> {
                warn.accept("requires predicate condition is not material-derived: " + condition);
                return false;
            }
        }
    }

    private static boolean evaluate(JsonElement element, Map<String, Double> properties, int depth) {
        if (element == null || element.isJsonNull() || depth > MAX_DEPTH) {
            return false;
        }
        if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) {
                if (!evaluate(child, properties, depth + 1)) {
                    return false;
                }
            }
            return true;
        }
        if (!element.isJsonObject()) {
            return false;
        }
        JsonObject object = element.getAsJsonObject();
        String condition = string(object, "condition");
        return switch (condition) {
            case "all_of", "elesora:all_of", "minecraft:all_of" -> all(object, properties, depth);
            case "any_of", "elesora:any_of", "minecraft:any_of" -> any(object, properties, depth);
            case "not", "elesora:not", "minecraft:inverted", "inverted" -> {
                JsonElement term = object.has("term") ? object.get("term") : object.get("child");
                yield term != null && !evaluate(term, properties, depth + 1);
            }
            case "reference", "elesora:reference", "minecraft:reference" -> {
                JsonElement target = PredicateSpecs.get(string(object, "name"));
                yield target != null && evaluate(target, properties, depth + 1);
            }
            case "elesora:material_property" -> property(object, properties);
            default -> false;
        };
    }

    private static boolean all(JsonObject object, Map<String, Double> properties, int depth) {
        JsonElement terms = object.get("terms");
        if (terms == null || !terms.isJsonArray()) {
            return false;
        }
        for (JsonElement child : terms.getAsJsonArray()) {
            if (!evaluate(child, properties, depth + 1)) {
                return false;
            }
        }
        return true;
    }

    private static boolean any(JsonObject object, Map<String, Double> properties, int depth) {
        JsonElement terms = object.get("terms");
        if (terms == null || !terms.isJsonArray()) {
            return false;
        }
        for (JsonElement child : terms.getAsJsonArray()) {
            if (evaluate(child, properties, depth + 1)) {
                return true;
            }
        }
        return false;
    }

    private static boolean property(JsonObject object, Map<String, Double> properties) {
        String name = string(object, "property");
        Double value = properties.get(name);
        if (value == null || value.isNaN()) {
            return false;
        }
        if (object.has("min") && value < object.get("min").getAsDouble()) {
            return false;
        }
        return !object.has("max") || value <= object.get("max").getAsDouble();
    }

    private static String string(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value != null && value.isJsonPrimitive() ? value.getAsString() : "";
    }
}
