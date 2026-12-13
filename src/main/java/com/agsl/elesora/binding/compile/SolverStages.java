package com.agsl.elesora.binding.compile;

import com.mojang.serialization.Codec;

import java.util.List;

public final class SolverStages {
    public static final List<String> DEFAULT = List.of("direct", "tag", "bundle", "root",
            "feature", "property", "entity", "world");
    public static final Codec<List<String>> CODEC = Codec.STRING.listOf().fieldOf("order").codec();

    private static volatile List<String> order = DEFAULT;

    private SolverStages() {
    }

    public static void set(List<String> value) {
        order = value == null || value.isEmpty() ? DEFAULT : List.copyOf(value);
    }

    public static List<String> order() {
        return order;
    }

    public static boolean known(String stage) {
        return DEFAULT.contains(stage);
    }
}
