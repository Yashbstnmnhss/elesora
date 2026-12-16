package com.agsl.elesora.presentation.lang;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Map;
import java.util.TreeMap;

public record NameOverrides(long version, Map<String, String> names) {
    public static final Codec<NameOverrides> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.LONG.fieldOf("version").forGetter(NameOverrides::version),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).fieldOf("names").forGetter(NameOverrides::names)
    ).apply(instance, NameOverrides::new));

    public static final NameOverrides EMPTY = new NameOverrides(0L, Map.of());

    public NameOverrides withVersion(long value) {
        return new NameOverrides(value, names);
    }

    public NameOverrides put(String key, String name) {
        Map<String, String> copy = new TreeMap<>(names);
        copy.put(key, name);
        return new NameOverrides(version, Map.copyOf(copy));
    }

    public NameOverrides remove(String key) {
        Map<String, String> copy = new TreeMap<>(names);
        copy.remove(key);
        return new NameOverrides(version, Map.copyOf(copy));
    }

    public String name(String key) {
        return names.get(key);
    }

    public boolean mismatch(long current) {
        return version != current;
    }
}
