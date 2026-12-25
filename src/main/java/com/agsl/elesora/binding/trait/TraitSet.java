package com.agsl.elesora.binding.trait;

import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;
import java.util.*;

import com.mojang.serialization.Codec;

import io.netty.buffer.ByteBuf;

public record TraitSet(
        Map<ResourceLocation, TraitValue> values) {
    public static final TraitSet EMPTY = new TraitSet(Map.of());

    public static final Codec<TraitSet> CODEC = Codec.unboundedMap(
            ResourceLocation.CODEC, TraitValue.CODEC)
            .xmap(TraitSet::new, TraitSet::values);
    public static final StreamCodec<ByteBuf, TraitSet> STREAM_CODEC = ByteBufCodecs.fromCodec(CODEC);

    public TraitSet {
        var sorted = new TreeMap<ResourceLocation, TraitValue>();
        values.forEach((key, value) -> sorted.put(key, Objects.requireNonNull(value)));
        values = Collections.unmodifiableMap(sorted);
    }

    public Optional<TraitSet> mergeCompatible(TraitSet other) {
        var merged = new TreeMap<>(values);

        for (var entry : other.values().entrySet()) {
            var previous = merged.putIfAbsent(
                    entry.getKey(), entry.getValue());

            if (previous != null
                    && !previous.equals(entry.getValue())) {
                return Optional.empty();
            }
        }
        return Optional.of(new TraitSet(merged));
    }

    public String key() {
        var result = new StringBuilder();

        values.forEach((key, value) -> result.append(key).append('=')
                .append(value.key()).append(';'));

        return result.toString();
    }
}