package com.agsl.elesora.substance.serialization;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;

public final class RuleDefaults {
    private RuleDefaults() {
    }

    public static JsonElement read(String path) {
        InputStream stream = RuleDefaults.class.getClassLoader().getResourceAsStream(path);
        if (stream == null) {
            throw new IllegalStateException("Missing bundled rule resource: " + path);
        }
        try (InputStreamReader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader);
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read bundled rule resource: " + path, e);
        }
    }

    public static <T> T load(String path, Codec<T> codec) {
        return codec.parse(JsonOps.INSTANCE, read(path))
                .getOrThrow(message -> new IllegalStateException("Invalid bundled rule " + path + ": " + message));
    }

    public static <T> Codec<T> withDefaults(String path, Codec<T> codec) {
        JsonElement defaults = read(path);
        return new Codec<>() {
            @Override
            public <U> DataResult<Pair<T, U>> decode(DynamicOps<U> ops, U input) {
                if (input instanceof JsonElement element) {
                    JsonElement merged = merge(defaults, element);
                    @SuppressWarnings("unchecked")
                    U cast = (U) merged;
                    return codec.decode(ops, cast);
                }
                return codec.decode(ops, input);
            }

            @Override
            public <U> DataResult<U> encode(T input, DynamicOps<U> ops, U prefix) {
                return codec.encode(input, ops, prefix);
            }
        };
    }

    private static JsonElement merge(JsonElement base, JsonElement override) {
        if (base instanceof JsonObject baseObject && override instanceof JsonObject overrideObject) {
            JsonObject result = baseObject.deepCopy();
            for (Map.Entry<String, JsonElement> entry : overrideObject.entrySet()) {
                JsonElement existing = result.get(entry.getKey());
                if (existing != null
                        && ((existing.isJsonObject() && entry.getValue().isJsonObject())
                        || (existing.isJsonArray() && entry.getValue().isJsonArray()))) {
                    result.add(entry.getKey(), merge(existing, entry.getValue()));
                } else {
                    result.add(entry.getKey(), entry.getValue().deepCopy());
                }
            }
            return result;
        }
        if (base instanceof JsonArray baseArray && override instanceof JsonArray overrideArray) {
            JsonArray result = new JsonArray();
            for (int i = 0; i < overrideArray.size(); i++) {
                JsonElement item = overrideArray.get(i);
                if (i < baseArray.size() && baseArray.get(i).isJsonObject() && item.isJsonObject()) {
                    result.add(merge(baseArray.get(i), item));
                } else {
                    result.add(item.deepCopy());
                }
            }
            return result;
        }
        return override.deepCopy();
    }
}
