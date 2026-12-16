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

    public static final Set<String> PREDICATE_EXTENSIONS = Set.of(
            "elesora:item_id",
            "elesora:target_tag",
            "elesora:lacks_tag",
            "elesora:block_item",
            "elesora:match_block"
    );

    public static final Set<String> PREDICATE_COMPOSITION = Set.of(
            "minecraft:all_of",
            "minecraft:any_of",
            "minecraft:inverted",
            "minecraft:reference",
            "elesora:all_of",
            "elesora:any_of",
            "elesora:not",
            "elesora:inverted",
            "elesora:reference",
            "all_of",
            "any_of",
            "not",
            "inverted"
    );

    public static final Set<String> NON_LOOT_CONDITION_TYPES = Set.of(
            "elesora:material_property"
    );

    public static final Set<String> CONSTRAINT_TYPES = Set.of(
            "elesora:lacks_tag",
            "elesora:target_tag",
            "elesora:item_id",
            "elesora:block_item",
            "elesora:match_block",
            "elesora:all_of",
            "elesora:any_of",
            "elesora:not",
            "elesora:inverted",
            "elesora:reference",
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

    public static boolean isSupportedCondition(String condition) {
        if (condition == null || condition.isBlank() || condition.startsWith("minecraft:")) {
            return true;
        }
        return PREDICATE_EXTENSIONS.contains(condition)
                || PREDICATE_COMPOSITION.contains(condition)
                || NON_LOOT_CONDITION_TYPES.contains(condition);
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
