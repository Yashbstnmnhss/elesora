package com.agsl.elesora.binding.firework;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

public record FireworkRules(
        List<Shape> shapes,
        List<String> trailTags,
        List<String> twinkleTags,
        String dyeTag,
        String gunpowderTag
) {
    public static final Set<String> GENERATORS = Set.of(
            "small_ball", "large_ball", "star", "creeper", "burst", "sphere", "ring");
    public static final FireworkRules EMPTY = new FireworkRules(
            List.of(), List.of(), List.of(), "", "");

    public record Shape(
            ResourceLocation id,
            String generator,
            boolean preset,
            Map<String, FireworkSpec.Range> when,
            FireworkSpec.Mapping rays,
            FireworkSpec.Mapping layers
    ) {
    }

    public static FireworkRules load(List<FireworkSpec> specs, Consumer<String> warn) {
        List<Shape> shapes = new ArrayList<>();
        Set<String> trail = new LinkedHashSet<>();
        Set<String> twinkle = new LinkedHashSet<>();
        String dye = "";
        String gunpowder = "";
        for (FireworkSpec spec : specs) {
            if (spec.kind() == FireworkSpec.Kind.SHAPE) {
                String generator = spec.generator().toLowerCase(Locale.ROOT);
                if (!GENERATORS.contains(generator)) {
                    warn.accept("firework: unknown generator '" + spec.generator() + "' in " + spec.id());
                    continue;
                }
                shapes.add(new Shape(spec.id(), generator, spec.preset(), Map.copyOf(spec.when()),
                        spec.rays(), spec.layers()));
                continue;
            }
            if (!spec.trailTag().isEmpty()) {
                trail.add(spec.trailTag());
            }
            if (!spec.twinkleTag().isEmpty()) {
                twinkle.add(spec.twinkleTag());
            }
            if (spec.kind() == FireworkSpec.Kind.STAR && !spec.dyeTag().isEmpty()) {
                if (dye.isEmpty()) {
                    dye = spec.dyeTag();
                } else if (!dye.equals(spec.dyeTag())) {
                    warn.accept("firework: conflicting dye tag in " + spec.id());
                }
            }
            if (!spec.gunpowderTag().isEmpty()) {
                if (gunpowder.isEmpty()) {
                    gunpowder = spec.gunpowderTag();
                } else if (!gunpowder.equals(spec.gunpowderTag())) {
                    warn.accept("firework: conflicting gunpowder tag in " + spec.id());
                }
            }
        }
        shapes.sort(Comparator.comparingInt((Shape shape) -> -shape.when().size())
                .thenComparing(shape -> shape.id().toString()));
        return new FireworkRules(List.copyOf(shapes), List.copyOf(trail), List.copyOf(twinkle),
                dye, gunpowder);
    }

    public List<ResourceLocation> observableTags() {
        Set<ResourceLocation> tags = new LinkedHashSet<>();
        collect(tags, trailTags);
        collect(tags, twinkleTags);
        if (!dyeTag.isEmpty()) {
            addTag(tags, dyeTag);
        }
        if (!gunpowderTag.isEmpty()) {
            addTag(tags, gunpowderTag);
        }
        return List.copyOf(tags);
    }

    private static void collect(Set<ResourceLocation> tags, List<String> values) {
        for (String value : values) {
            addTag(tags, value);
        }
    }

    private static void addTag(Set<ResourceLocation> tags, String value) {
        ResourceLocation id = ResourceLocation.tryParse(value.startsWith("#") ? value.substring(1) : value);
        if (id != null) {
            tags.add(id);
        }
    }
}
