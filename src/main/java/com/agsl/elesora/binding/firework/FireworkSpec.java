package com.agsl.elesora.binding.firework;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

import java.util.Locale;
import java.util.Map;

public record FireworkSpec(
        ResourceLocation id,
        Kind kind,
        String generator,
        boolean preset,
        Map<String, Range> when,
        Mapping rays,
        Mapping layers,
        String trailTag,
        String twinkleTag,
        String dyeTag,
        String gunpowderTag
) {
    public enum Kind {
        SHAPE,
        STAR,
        ROCKET
    }

    public record Range(double min, double max) {
        public static final Codec<Range> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.DOUBLE.fieldOf("min").forGetter(Range::min),
                Codec.DOUBLE.fieldOf("max").forGetter(Range::max)
        ).apply(instance, Range::new));

        public boolean contains(double value) {
            return value >= min && value <= max;
        }
    }

    public record Mapping(String from, double scale, int min, int max) {
        public static final Mapping EMPTY = new Mapping("", 1.0, 1, Integer.MAX_VALUE);
        public static final Codec<Mapping> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.optionalFieldOf("from", "").forGetter(Mapping::from),
                Codec.DOUBLE.optionalFieldOf("scale", 1.0).forGetter(Mapping::scale),
                Codec.INT.optionalFieldOf("min", 1).forGetter(Mapping::min),
                Codec.INT.optionalFieldOf("max", Integer.MAX_VALUE).forGetter(Mapping::max)
        ).apply(instance, Mapping::new));
    }

    private static final Codec<Kind> KIND_CODEC = Codec.STRING.flatXmap(
            value -> {
                try {
                    return DataResult.success(Kind.valueOf(value.toUpperCase(Locale.ROOT)));
                } catch (IllegalArgumentException error) {
                    return DataResult.error(() -> "unknown firework kind '" + value + "'");
                }
            },
            kind -> DataResult.success(kind.name().toLowerCase(Locale.ROOT)));

    public static final Codec<FireworkSpec> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            ResourceLocation.CODEC.fieldOf("id").forGetter(FireworkSpec::id),
            KIND_CODEC.fieldOf("kind").forGetter(FireworkSpec::kind),
            Codec.STRING.optionalFieldOf("generator", "").forGetter(FireworkSpec::generator),
            Codec.BOOL.optionalFieldOf("preset", false).forGetter(FireworkSpec::preset),
            Codec.unboundedMap(Codec.STRING, Range.CODEC).optionalFieldOf("when", Map.of())
                    .forGetter(FireworkSpec::when),
            Mapping.CODEC.optionalFieldOf("rays", Mapping.EMPTY).forGetter(FireworkSpec::rays),
            Mapping.CODEC.optionalFieldOf("layers", Mapping.EMPTY).forGetter(FireworkSpec::layers),
            Codec.STRING.optionalFieldOf("trail_tag", "").forGetter(FireworkSpec::trailTag),
            Codec.STRING.optionalFieldOf("twinkle_tag", "").forGetter(FireworkSpec::twinkleTag),
            Codec.STRING.optionalFieldOf("dye_tag", "").forGetter(FireworkSpec::dyeTag),
            Codec.STRING.optionalFieldOf("gunpowder_tag", "").forGetter(FireworkSpec::gunpowderTag)
    ).apply(instance, FireworkSpec::new));

    public static DataResult<FireworkSpec> decode(JsonElement json) {
        return CODEC.parse(JsonOps.INSTANCE, json).flatMap(FireworkSpec::validate);
    }

    private static DataResult<FireworkSpec> validate(FireworkSpec spec) {
        if (spec.kind() == Kind.SHAPE && spec.generator().isEmpty()) {
            return DataResult.error(() -> "firework shape " + spec.id() + " needs a generator");
        }
        for (Map.Entry<String, Range> entry : spec.when().entrySet()) {
            if (entry.getValue().min() > entry.getValue().max()) {
                return DataResult.error(() -> "firework " + spec.id() + " has inverted range for "
                        + entry.getKey());
            }
        }
        return DataResult.success(spec);
    }
}
