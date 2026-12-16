package com.agsl.elesora.binding;

import com.agsl.elesora.Elesora;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

public final class Predicates {
    private static final int MAX_DEPTH = 16;
    private static final Map<String, Optional<LootItemCondition>> cache = new ConcurrentHashMap<>();
    private static volatile HolderLookup.Provider registries;
    private static volatile ServerLevel level;

    private Predicates() {
    }

    public static void setRegistries(HolderLookup.Provider value) {
        registries = value;
        cache.clear();
    }

    public static void setLevel(ServerLevel value) {
        level = value;
    }

    public static void clear() {
        cache.clear();
    }

    public static boolean test(JsonElement element, ResourceLocation target) {
        if (element == null || element.isJsonNull() || target == null) {
            return false;
        }
        JsonElement flattened = flatten(element, 0);
        if (flattened == null) {
            return false;
        }
        LootItemCondition condition = parse(flattened);
        if (condition == null) {
            return false;
        }
        Item item = BuiltInRegistries.ITEM.get(target);
        if (item == null) {
            return false;
        }
        LootContext context = context(item.getDefaultInstance(), target);
        return context != null && condition.test(context);
    }

    private static JsonElement flatten(JsonElement element, int depth) {
        if (element == null || element.isJsonNull()) {
            return null;
        }
        if (depth > MAX_DEPTH) {
            Elesora.LOGGER.warn("predicate nesting deeper than {}", MAX_DEPTH);
            return null;
        }
        if (element.isJsonArray()) {
            JsonArray terms = new JsonArray();
            for (JsonElement child : element.getAsJsonArray()) {
                JsonElement flat = flatten(child, depth + 1);
                if (flat == null) {
                    return null;
                }
                terms.add(flat);
            }
            JsonObject all = new JsonObject();
            all.addProperty("condition", "minecraft:all_of");
            all.add("terms", terms);
            return all;
        }
        if (!element.isJsonObject()) {
            Elesora.LOGGER.warn("predicate must be an object or array: {}", element);
            return null;
        }
        JsonObject object = element.getAsJsonObject();
        String condition = string(object, "condition");
        if (!BindingPrimitives.isSupportedCondition(condition)) {
            Elesora.LOGGER.warn("unsupported predicate condition '{}': {}",
                    condition, object);
            return null;
        }
        if (condition.endsWith(":reference")) {
            String name = string(object, "name");
            JsonElement referenced = name.isEmpty() ? null : PredicateSpecs.get(name);
            if (referenced == null) {
                Elesora.LOGGER.warn("predicate reference '{}' not found under data/elesora/preds", name);
                return null;
            }
            return flatten(referenced, depth + 1);
        }
        JsonObject copy = new JsonObject();
        for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            String key = entry.getKey();
            if (key.equals("terms") && entry.getValue().isJsonArray()) {
                JsonArray terms = new JsonArray();
                for (JsonElement child : entry.getValue().getAsJsonArray()) {
                    JsonElement flat = flatten(child, depth + 1);
                    if (flat == null) {
                        return null;
                    }
                    terms.add(flat);
                }
                copy.add(key, terms);
            } else if (key.equals("term") || key.equals("child")) {
                JsonElement flat = flatten(entry.getValue(), depth + 1);
                if (flat == null) {
                    return null;
                }
                copy.add(key, flat);
            } else {
                copy.add(key, entry.getValue());
            }
        }
        String mapped = switch (condition) {
            case "elesora:all_of", "all_of" -> "minecraft:all_of";
            case "elesora:any_of", "any_of" -> "minecraft:any_of";
            case "elesora:not", "not" -> "minecraft:inverted";
            default -> condition;
        };
        if (!mapped.isEmpty() && !mapped.equals(condition)) {
            copy.addProperty("condition", mapped);
        }
        return copy;
    }

    private static String string(JsonObject object, String key) {
        JsonElement value = object.get(key);
        return value != null && value.isJsonPrimitive() ? value.getAsString() : "";
    }

    private static LootItemCondition parse(JsonElement spec) {
        HolderLookup.Provider provider = registries;
        if (provider == null) {
            return null;
        }
        String key = spec.toString();
        Optional<LootItemCondition> cached = cache.get(key);
        if (cached == null) {
            var ops = RegistryOps.create(JsonOps.INSTANCE, provider);
            cached = LootItemCondition.DIRECT_CODEC.parse(ops, spec).result();
            if (cached.isEmpty()) {
                Elesora.LOGGER.warn("predicate rejected: {}", key);
                return null;
            }
            cache.put(key, cached);
        }
        return cached.orElse(null);
    }

    static int cachedPredicates() {
        return cache.size();
    }

    static boolean cachedParsed(JsonElement element) {
        JsonElement flat = flatten(element, 0);
        return flat != null && cache.containsKey(flat.toString());
    }

    private static LootContext context(ItemStack stack, ResourceLocation target) {
        ServerLevel serverLevel = level;
        if (serverLevel == null) {
            return null;
        }
        try {
            long seed = target.toString().hashCode() * 0x9E3779B97F4A7C15L;
            LootParams params = new LootParams.Builder(serverLevel)
                    .withParameter(LootContextParams.TOOL, stack)
                    .create(LootContextParamSets.EMPTY);
            return new LootContext.Builder(params)
                    .withOptionalRandomSource(RandomSource.create(seed))
                    .create(Optional.empty());
        } catch (Throwable error) {
            return null;
        }
    }
}
