package com.agsl.elesora.binding;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;

import java.util.Optional;

public record GeneratedSpec(int version, String source, String type) {
    public static final int VERSION = 1;

    public static DataResult<GeneratedSpec> decode(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            return DataResult.error(() -> "generated must be a json object");
        }
        JsonObject object = element.getAsJsonObject();
        if (!object.has("version") || !object.has("source") || !object.has("type")) {
            return DataResult.error(() -> "generated requires version, source and type");
        }
        int version;
        try {
            version = object.get("version").getAsInt();
        } catch (RuntimeException error) {
            return DataResult.error(() -> "generated version must be an integer");
        }
        return DataResult.success(new GeneratedSpec(version, object.get("source").getAsString(),
                object.get("type").getAsString()));
    }

    public Optional<String> mismatchWarning() {
        if (version == VERSION) {
            return Optional.empty();
        }
        return Optional.of("generated source " + source + " version " + version
                + " does not match expected " + VERSION);
    }
}
