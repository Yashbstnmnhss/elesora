package com.agsl.elesora.binding;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.minecraft.resources.ResourceLocation;

public record BindingRules(Observables observables, List<ProjectionSpec> projections, List<AnchorSpec> anchors,
                           List<ContributionSpec> contributions,
                           Map<ResourceLocation, ItemBindingSpec> items,
                           List<VariantSpec> variants) {
    public BindingRules(Observables observables, List<ProjectionSpec> projections, List<AnchorSpec> anchors) {
        this(observables, projections, anchors, List.of(), Map.of(), List.of());
    }

    public BindingRules(Observables observables, List<ProjectionSpec> projections, List<AnchorSpec> anchors,
                        List<ContributionSpec> contributions) {
        this(observables, projections, anchors, contributions, Map.of(), List.of());
    }

    public BindingRules(Observables observables, List<ProjectionSpec> projections, List<AnchorSpec> anchors,
                        List<ContributionSpec> contributions, Map<ResourceLocation, ItemBindingSpec> items) {
        this(observables, projections, anchors, contributions, items, List.of());
    }

    public static final BindingRules EMPTY = new BindingRules(Observables.EMPTY, List.of(), List.of(),
            List.of(), Map.of(), List.of());

    private static final String[] NESTED_KEYS = {"require", "constraints", "all_of", "any_of", "not", "child"};

    public List<String> validate() {
        List<String> errors = new ArrayList<>();
        for (ProjectionSpec projection : projections) {
            if (!BindingPrimitives.PROJECTION_TYPES.contains(projection.type())) {
                errors.add("projection " + projection.id() + ": unknown type " + projection.type());
            }
            if ((projection.type().endsWith("_tag")) && projection.tag().isBlank()) {
                errors.add("projection " + projection.id() + ": tag is required for " + projection.type());
            }
            if (!projection.tag().isBlank() && !projection.tag().startsWith("#")) {
                errors.add("projection " + projection.id() + ": tag should start with #");
            }
        }
        for (AnchorSpec anchor : anchors) {
            if (!"hard".equals(anchor.mode()) && !"soft".equals(anchor.mode())) {
                errors.add("anchor " + anchor.id() + ": mode must be hard or soft");
            }
            walk(anchor.require(), anchor.id(), errors);
        }
        for (VariantSpec variant : variants) {
            if (variant.members().isEmpty()) {
                errors.add("variant " + variant.base() + ": members is empty");
            }
        }
        for (ContributionSpec contribution : contributions) {
            if (!BindingPrimitives.CONTRIBUTION_TYPES.contains(contribution.type())) {
                errors.add("contribution " + contribution.id() + ": unknown type " + contribution.type());
            }
            if (contribution.tag().isBlank() && contribution.blocks().isEmpty()
                    && contribution.state().isEmpty()) {
                errors.add("contribution " + contribution.id() + ": needs tag, blocks or state");
            }
            if (contribution.outputs().isEmpty()) {
                errors.add("contribution " + contribution.id() + ": outputs is empty");
            }
            if (!"reservoir".equals(contribution.mode()) && !"process".equals(contribution.mode())) {
                errors.add("contribution " + contribution.id() + ": mode must be reservoir or process");
            }
            if (contribution.process() && contribution.state().isEmpty() && !contribution.alwaysActive()) {
                errors.add("contribution " + contribution.id()
                        + ": process contribution must declare state or always_active");
            }
        }
        return List.copyOf(errors);
    }

    private static void walk(JsonElement element, String anchorId, List<String> errors) {
        if (element == null || element.isJsonNull()) {
            errors.add("anchor " + anchorId + ": empty constraint");
            return;
        }
        if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) {
                walk(child, anchorId, errors);
            }
            return;
        }
        if (!element.isJsonObject()) {
            errors.add("anchor " + anchorId + ": constraint must be an object or array");
            return;
        }
        JsonObject object = element.getAsJsonObject();
        if (!object.has("type")) {
            errors.add("anchor " + anchorId + ": constraint without type");
            return;
        }
        String type = object.get("type").getAsString();
        if (!BindingPrimitives.CONSTRAINT_TYPES.contains(type)) {
            errors.add("anchor " + anchorId + ": unknown constraint type " + type);
        }
        for (String key : NESTED_KEYS) {
            if (object.has(key)) {
                walk(object.get(key), anchorId, errors);
            }
        }
    }
}
