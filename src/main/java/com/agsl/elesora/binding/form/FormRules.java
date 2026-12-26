package com.agsl.elesora.binding.form;

import com.agsl.elesora.binding.Predicates;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Consumer;

public final class FormRules {
    public enum Placement {
        ITEM,
        BLOCK
    }

    public record Rule(ResourceLocation id, Placement placement, JsonElement when,
                       JsonElement requires, boolean calibrationAnchor) {
        public Rule(ResourceLocation id, Placement placement, JsonElement when, JsonElement requires) {
            this(id, placement, when, requires, false);
        }
    }

    public static final FormRules EMPTY = new FormRules(List.of());

    private final List<Rule> rules;

    private FormRules(List<Rule> rules) {
        this.rules = List.copyOf(rules);
    }

    public List<Rule> rules() {
        return rules;
    }

    public int size() {
        return rules.size();
    }

    public Rule byId(ResourceLocation id) {
        if (id == null) {
            return null;
        }
        for (Rule rule : rules) {
            if (rule.id().equals(id)) {
                return rule;
            }
        }
        return null;
    }

    public Rule match(ResourceLocation target) {
        if (target == null) {
            return null;
        }
        for (Rule rule : rules) {
            if (Predicates.test(rule.when(), target)) {
                return rule;
            }
        }
        return null;
    }

    public List<Rule> matches(ResourceLocation target) {
        if (target == null) {
            return List.of();
        }
        List<Rule> matched = new ArrayList<>();
        for (Rule rule : rules) {
            if (Predicates.test(rule.when(), target)) {
                matched.add(rule);
            }
        }
        return List.copyOf(matched);
    }

    public static FormRules load(JsonElement element, Consumer<String> warn) {
        if (element == null || !element.isJsonObject()) {
            warn.accept("forms: expected object");
            return EMPTY;
        }
        JsonObject root = element.getAsJsonObject();
        JsonElement entries = root.get("forms");
        if (entries == null || !entries.isJsonArray()) {
            warn.accept("forms: missing forms array");
            return EMPTY;
        }
        List<Rule> result = new ArrayList<>();
        Set<ResourceLocation> seen = new LinkedHashSet<>();
        JsonArray array = entries.getAsJsonArray();
        for (int index = 0; index < array.size(); index++) {
            JsonElement item = array.get(index);
            if (item == null || !item.isJsonObject()) {
                warn.accept("forms[" + index + "]: entry must be an object");
                continue;
            }
            JsonObject object = item.getAsJsonObject();
            String rawId = string(object, "id");
            ResourceLocation id = rawId.isEmpty() ? null : ResourceLocation.tryParse(rawId);
            if (id == null) {
                warn.accept("forms[" + index + "]: missing or invalid id");
                continue;
            }
            if (!seen.add(id)) {
                warn.accept("forms: duplicate form id " + id);
                continue;
            }
            String rawPlacement = string(object, "placement");
            Placement placement = placement(rawPlacement);
            if (placement == null) {
                warn.accept("forms: " + id + " has unknown placement '" + rawPlacement + "'");
                continue;
            }
            JsonElement when = object.get("when");
            if (when == null || (!when.isJsonObject() && !when.isJsonArray())) {
                warn.accept("forms: " + id + " requires an object or array when predicate");
                continue;
            }
            JsonElement requires = object.get("requires");
            JsonElement required = null;
            if (requires != null) {
                if (!requires.isJsonObject() && !requires.isJsonArray()) {
                    warn.accept("forms: " + id + " requires predicate must be object or array");
                    continue;
                }
                List<String> problems = new ArrayList<>();
                if (!PropertyPredicate.validate(requires, problems::add)) {
                    warn.accept("forms: " + id + " invalid requires predicate: " + problems);
                    continue;
                }
                required = requires.deepCopy();
            }
            boolean calibrationAnchor = object.has("calibration_anchor") && object.get("calibration_anchor").isJsonPrimitive()
                    && object.getAsJsonPrimitive("calibration_anchor").isBoolean()
                    && object.get("calibration_anchor").getAsBoolean();
            result.add(new Rule(id, placement, when.deepCopy(), required, calibrationAnchor));
        }
        return new FormRules(result);
    }

    private static String string(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value != null && value.isJsonPrimitive() ? value.getAsString() : "";
    }

    private static Placement placement(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "item" -> Placement.ITEM;
            case "block" -> Placement.BLOCK;
            default -> null;
        };
    }
}
