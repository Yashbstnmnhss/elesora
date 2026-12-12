package com.agsl.elesora.binding;

import com.google.gson.JsonArray;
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
            case "constant" -> resolve(object.get("value"), context, salt, depth + 1);
            case "ref" -> resolveRef(object, context, salt);
            case "uniform" -> uniform(object, context, salt, depth);
            case "weighted_list" -> weighted(object, context, salt, depth);
            case "add" -> sum(object, context, salt, depth);
            case "mul" -> product(object, context, salt, depth);
            case "sub" -> resolve(object.get("left"), context, salt, depth + 1)
                    - resolve(object.get("right"), context, salt, depth + 1);
            case "div" -> divide(object, context, salt, depth);
            case "min" -> extremum(object, context, salt, depth, true);
            case "max" -> extremum(object, context, salt, depth, false);
            case "avg" -> average(object, context, salt, depth);
            case "clamp" -> clamp(resolve(object.get("input"), context, salt, depth + 1),
                    resolve(object.get("min"), context, salt, depth + 1),
                    resolve(object.get("max"), context, salt, depth + 1));
            case "round" -> Math.round(resolve(object.get("input"), context, salt, depth + 1));
            case "floor" -> Math.floor(resolve(object.get("input"), context, salt, depth + 1));
            case "ceil" -> Math.ceil(resolve(object.get("input"), context, salt, depth + 1));
            case "conditional" -> Predicates.test(object.get("condition"), context)
                    ? resolve(object.get("on_true"), context, salt, depth + 1)
                    : resolve(object.get("on_false"), context, salt, depth + 1);
            case "number_dispatcher" -> dispatch(object, context, salt, depth);
            default -> 0.0;
        };
    }

    private static double resolveRef(JsonObject object, ResourceLocation context, String salt) {
        if (!object.has("id")) {
            return 0.0;
        }
        ResourceLocation id = ResourceLocation.tryParse(object.get("id").getAsString());
        return id == null ? 0.0 : NumberProviders.value(id, context, salt);
    }

    private static double uniform(JsonObject object, ResourceLocation context, String salt, int depth) {
        double min = resolve(object.get("min"), context, salt, depth + 1);
        double max = resolve(object.get("max"), context, salt, depth + 1);
        if (max <= min) {
            return min;
        }
        long seed = seed(context, salt, "uniform" + min + ":" + max);
        double unit = Math.floorMod(seed, 1_000_003L) / 1_000_003.0;
        return min + unit * (max - min);
    }

    private static double weighted(JsonObject object, ResourceLocation context, String salt, int depth) {
        JsonArray distribution = array(object, "distribution");
        double total = 0.0;
        for (JsonElement element : distribution) {
            total += weight(element);
        }
        if (total <= 0.0) {
            return 0.0;
        }
        double pick = Math.floorMod(seed(context, salt, "weighted"), (long) Math.ceil(total));
        double cursor = 0.0;
        for (JsonElement element : distribution) {
            cursor += weight(element);
            if (pick < cursor) {
                JsonObject entry = element.getAsJsonObject();
                return resolve(entry.get("data"), context, salt, depth + 1);
            }
        }
        return 0.0;
    }

    private static double weight(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            return 0.0;
        }
        JsonElement weight = element.getAsJsonObject().get("weight");
        return weight == null ? 0.0 : weight.getAsDouble();
    }

    private static double sum(JsonObject object, ResourceLocation context, String salt, int depth) {
        double total = 0.0;
        for (JsonElement element : array(object, "inputs")) {
            total += resolve(element, context, salt, depth + 1);
        }
        return total;
    }

    private static double product(JsonObject object, ResourceLocation context, String salt, int depth) {
        JsonArray inputs = array(object, "inputs");
        if (inputs.size() == 0) {
            return 0.0;
        }
        double total = 1.0;
        for (JsonElement element : inputs) {
            total *= resolve(element, context, salt, depth + 1);
        }
        return total;
    }

    private static double divide(JsonObject object, ResourceLocation context, String salt, int depth) {
        double left = resolve(object.get("left"), context, salt, depth + 1);
        double right = resolve(object.get("right"), context, salt, depth + 1);
        return right == 0.0 ? 0.0 : left / right;
    }

    private static double extremum(JsonObject object, ResourceLocation context, String salt, int depth,
                                   boolean minimum) {
        JsonArray inputs = array(object, "inputs");
        if (inputs.size() == 0) {
            return 0.0;
        }
        double value = resolve(inputs.get(0), context, salt, depth + 1);
        for (int i = 1; i < inputs.size(); i++) {
            double next = resolve(inputs.get(i), context, salt, depth + 1);
            value = minimum ? Math.min(value, next) : Math.max(value, next);
        }
        return value;
    }

    private static double average(JsonObject object, ResourceLocation context, String salt, int depth) {
        JsonArray inputs = array(object, "inputs");
        if (inputs.size() == 0) {
            return 0.0;
        }
        double total = 0.0;
        for (JsonElement element : inputs) {
            total += resolve(element, context, salt, depth + 1);
        }
        return total / inputs.size();
    }

    private static double dispatch(JsonObject object, ResourceLocation context, String salt, int depth) {
        for (JsonElement element : array(object, "cases")) {
            if (!element.isJsonObject()) {
                continue;
            }
            JsonObject entry = element.getAsJsonObject();
            if (Predicates.test(entry.get("condition"), context)) {
                return resolve(entry.get("value"), context, salt, depth + 1);
            }
        }
        return resolve(object.get("default"), context, salt, depth + 1);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private static JsonArray array(JsonObject object, String key) {
        JsonElement element = object.get(key);
        return element != null && element.isJsonArray() ? element.getAsJsonArray() : new JsonArray();
    }

    private static long seed(ResourceLocation context, String salt, String extra) {
        long hash = 1125899906842597L;
        hash = hash * 31 + (context == null ? 0 : context.toString().hashCode());
        hash = hash * 31 + (salt == null ? 0 : salt.hashCode());
        hash = hash * 31 + (extra == null ? 0 : extra.hashCode());
        return hash;
    }
}
