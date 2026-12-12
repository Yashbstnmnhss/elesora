package com.agsl.elesora.binding;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;

import net.minecraft.resources.ResourceLocation;

public record BlockPropertyOverride(ResourceLocation id, Double hardness, Double blast, Double friction,
                                    Boolean gravity, Boolean waterloggable, Double opacity,
                                    Double soundVolume, Double soundPitch) {
    public static DataResult<BlockPropertyOverride> decode(JsonElement element) {
        if (element == null || !element.isJsonObject()) {
            return DataResult.error(() -> "block property override must be a json object");
        }
        JsonObject object = element.getAsJsonObject();
        if (!object.has("id")) {
            return DataResult.error(() -> "block property override requires id");
        }
        ResourceLocation id = ResourceLocation.tryParse(object.get("id").getAsString());
        if (id == null) {
            return DataResult.error(() -> "block property override id is not a resource location");
        }
        return DataResult.success(new BlockPropertyOverride(id,
                optionalDouble(object, "hardness"),
                optionalDouble(object, "blast"),
                optionalDouble(object, "friction"),
                optionalBoolean(object, "gravity"),
                optionalBoolean(object, "waterloggable"),
                optionalDouble(object, "opacity"),
                optionalDouble(object, "sound_volume"),
                optionalDouble(object, "sound_pitch")));
    }

    public BlockProperties apply(BlockProperties base) {
        return new BlockProperties(
                hardness == null ? base.hardness() : hardness,
                blast == null ? base.blast() : blast,
                friction == null ? base.friction() : friction,
                gravity == null ? base.gravity() : gravity,
                waterloggable == null ? base.waterloggable() : waterloggable,
                opacity == null ? base.opacity() : opacity,
                soundVolume == null ? base.soundVolume() : soundVolume,
                soundPitch == null ? base.soundPitch() : soundPitch);
    }

    private static Double optionalDouble(JsonObject object, String key) {
        return object.has(key) ? object.get(key).getAsDouble() : null;
    }

    private static Boolean optionalBoolean(JsonObject object, String key) {
        return object.has(key) ? object.get(key).getAsBoolean() : null;
    }
}
