package com.agsl.elesora.materialize.liquid.world;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.StringRepresentable;

public record FluidWorldMetadata(int schema, FluidWorldMode mode, long ruleHash) {
    public static final int CURRENT_SCHEMA = 1;
    public static final Codec<FluidWorldMode> MODE_CODEC = StringRepresentable.fromEnum(FluidWorldMode::values);
    public static final Codec<FluidWorldMetadata> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("schema").forGetter(FluidWorldMetadata::schema),
            MODE_CODEC.fieldOf("mode").forGetter(FluidWorldMetadata::mode),
            Codec.LONG.fieldOf("rule_hash").forGetter(FluidWorldMetadata::ruleHash)
    ).apply(instance, FluidWorldMetadata::new));

    public static FluidWorldMetadata initial(long ruleHash) {
        return new FluidWorldMetadata(CURRENT_SCHEMA, FluidWorldMode.FINITE, ruleHash);
    }

    public boolean current() {
        return schema == CURRENT_SCHEMA && mode == FluidWorldMode.FINITE;
    }

    public JsonElement toJson() {
        return CODEC.encodeStart(JsonOps.INSTANCE, this)
                .getOrThrow(message -> new IllegalArgumentException("Cannot encode fluid world metadata: " + message));
    }

    public static DataResult<FluidWorldMetadata> fromJson(JsonElement json) {
        return CODEC.parse(JsonOps.INSTANCE, json);
    }
}
