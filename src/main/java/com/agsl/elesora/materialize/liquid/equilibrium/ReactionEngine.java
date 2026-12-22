package com.agsl.elesora.materialize.liquid.equilibrium;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.core.FluidContent;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

public final class ReactionEngine {
    private ReactionEngine() {
    }

    public static double extentLimit(FluidContent content, ReactionTemplate template) {
        if (content == null || content.empty() || template == null) {
            return 0.0;
        }
        double limit = Double.POSITIVE_INFINITY;
        for (ReactionTemplate.Component component : template.reactants()) {
            double available = content.amounts().getOrDefault(component.species(), 0.0);
            if (component.coefficient() < 0) {
                limit = Math.min(limit, available / -(double) component.coefficient());
            } else {
                limit = Math.min(limit, available / (double) component.coefficient());
            }
        }
        return Double.isFinite(limit) && limit > 0.0 ? limit : 0.0;
    }

    public static Optional<FluidContent> apply(FluidContent content, ReactionTemplate template,
                                               double requestedExtent) {
        if (content == null || content.empty() || template == null
                || !Double.isFinite(requestedExtent) || requestedExtent <= 0.0) {
            return Optional.empty();
        }
        double limit = extentLimit(content, template);
        double extent = Math.min(limit, requestedExtent);
        if (!(extent > 0.0)) {
            return Optional.empty();
        }
        Map<CompositionData, Double> next = new LinkedHashMap<>(content.amounts());
        for (ReactionTemplate.Component component : template.reactants()) {
            double delta = -(double) component.coefficient() * extent;
            double remaining = next.getOrDefault(component.species(), 0.0) + delta;
            if (remaining < -1.0e-9) {
                return Optional.empty();
            }
            if (remaining <= 0.0) {
                next.remove(component.species());
            } else {
                next.put(component.species(), remaining);
            }
        }
        for (ReactionTemplate.Component component : template.products()) {
            double delta = (double) component.coefficient() * extent;
            next.merge(component.species(), delta, Double::sum);
        }
        return Optional.of(new FluidContent(next, content.temperature()));
    }
}
