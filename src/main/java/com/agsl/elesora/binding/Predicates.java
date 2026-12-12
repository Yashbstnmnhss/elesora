package com.agsl.elesora.binding;

import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;

import net.minecraft.advancements.critereon.ItemPredicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;

public final class Predicates {
    private static volatile Map<ResourceLocation, JsonElement> named = Map.of();

    private Predicates() {
    }

    public static void setNamed(Map<ResourceLocation, JsonElement> value) {
        named = value == null ? Map.of() : Map.copyOf(value);
    }

    public static int namedCount() {
        return named.size();
    }

    public static boolean test(JsonElement element, ResourceLocation context) {
        return test(element, context, 0);
    }

    private static boolean test(JsonElement element, ResourceLocation context, int depth) {
        if (element == null || element.isJsonNull() || context == null || depth > 16) {
            return false;
        }
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()) {
            return resolve(element.getAsString(), context, depth);
        }
        if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) {
                if (test(child, context, depth)) {
                    return true;
                }
            }
            return false;
        }
        if (!element.isJsonObject()) {
            return false;
        }
        JsonObject object = element.getAsJsonObject();
        String type = object.has("condition") ? object.get("condition").getAsString()
                : object.has("type") ? object.get("type").getAsString() : "";
        if (type.contains(":")) {
            type = type.substring(type.indexOf(':') + 1);
        }
        return switch (type) {
            case "item" -> itemPredicate(context, object);
            case "item_id" -> object.has("id") && context.toString().equals(object.get("id").getAsString());
            case "not", "inverted" -> !test(object.get("term"), context, depth + 1);
            case "all_of" -> all(object, context, depth);
            case "any_of" -> any(object, context, depth);
            case "reference", "ref" -> resolve(nameOf(object), context, depth);
            default -> false;
        };
    }

    private static String nameOf(JsonObject object) {
        if (object.has("name")) {
            return object.get("name").getAsString();
        }
        return object.has("id") ? object.get("id").getAsString() : "";
    }

    private static boolean resolve(String raw, ResourceLocation context, int depth) {
        ResourceLocation id = ResourceLocation.tryParse(raw.startsWith("#") ? raw.substring(1) : raw);
        JsonElement target = id == null ? null : named.get(id);
        return target != null && test(target, context, depth + 1);
    }

    private static boolean itemPredicate(ResourceLocation context, JsonObject object) {
        JsonElement spec = object.get("predicate");
        if (spec == null) {
            return false;
        }
        ItemPredicate predicate = ItemPredicate.CODEC.parse(JsonOps.INSTANCE, spec)
                .result().orElse(null);
        Item item = BuiltInRegistries.ITEM.get(context);
        return predicate != null && item != null && predicate.test(item.getDefaultInstance());
    }

    private static boolean all(JsonObject object, ResourceLocation context, int depth) {
        JsonElement terms = object.get("terms");
        if (terms == null || !terms.isJsonArray()) {
            return false;
        }
        for (JsonElement element : terms.getAsJsonArray()) {
            if (!test(element, context, depth + 1)) {
                return false;
            }
        }
        return true;
    }

    private static boolean any(JsonObject object, ResourceLocation context, int depth) {
        JsonElement terms = object.get("terms");
        if (terms == null || !terms.isJsonArray()) {
            return false;
        }
        for (JsonElement element : terms.getAsJsonArray()) {
            if (test(element, context, depth + 1)) {
                return true;
            }
        }
        return false;
    }
}
