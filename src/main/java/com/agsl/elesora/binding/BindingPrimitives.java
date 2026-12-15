package com.agsl.elesora.binding;

import java.util.LinkedHashSet;
import java.util.Set;

public final class BindingPrimitives {
    public static final Set<String> PROJECTION_TYPES = Set.of(
            "elesora:item_tag",
            "elesora:block_tag",
            "elesora:component",
            "elesora:recipe",
            "elesora:block_property",
            "elesora:world_fact"
    );

    public static final Set<String> CONSTRAINT_TYPES = Set.of(
            "elesora:lacks_tag",
            "elesora:ratio",
            "elesora:range",
            "elesora:phase_is",
            "elesora:target_tag",
            "elesora:item_id",
            "elesora:match_block",
            "elesora:all_of",
            "elesora:any_of",
            "elesora:not",
            "elesora:inverted",
            "minecraft:all_of",
            "minecraft:any_of",
            "minecraft:inverted",
            "minecraft:reference"
    );

    public static final Set<String> SCORING_TYPES = Set.of(
            "elesora:observable",
            "elesora:stability_prior",
            "elesora:abundance"
    );

    public static final Set<String> CONTRIBUTION_TYPES = Set.of(
            "elesora:heat",
            "elesora:light",
            "elesora:acoustic",
            "elesora:electrical"
    );

    private BindingPrimitives() {
    }

    public static Set<String> all() {
        Set<String> union = new LinkedHashSet<>();
        union.addAll(PROJECTION_TYPES);
        union.addAll(CONSTRAINT_TYPES);
        union.addAll(SCORING_TYPES);
        union.addAll(CONTRIBUTION_TYPES);
        return union;
    }
}
