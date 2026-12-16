package com.agsl.elesora.binding.domain.food;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

public final class FoodAudit {
    private FoodAudit() {
    }

    public record Report(int edible, int contents, int overrides, List<ResourceLocation> missing) {
        public String line() {
            return "binding food: " + edible + " edible, " + contents + " contents, "
                    + overrides + " overrides";
        }

        public boolean covered() {
            return missing.isEmpty();
        }
    }

    public static Report audit(Map<ResourceLocation, FoodObservable> observables,
                               Map<ResourceLocation, FoodOverrideSpec> overrides,
                               Collection<ResourceLocation> edibleItems) {
        Map<ResourceLocation, FoodObservable> foods = observables == null ? Map.of() : observables;
        Map<ResourceLocation, FoodOverrideSpec> specs = overrides == null ? Map.of() : overrides;
        int contents = 0;
        for (FoodObservable observable : foods.values()) {
            if (observable != null && observable.returnedContainer() != null) {
                contents++;
            }
        }
        List<ResourceLocation> missing = new ArrayList<>();
        if (edibleItems != null) {
            TreeSet<ResourceLocation> sorted =
                    new TreeSet<>(Comparator.comparing(ResourceLocation::toString));
            sorted.addAll(edibleItems);
            for (ResourceLocation id : sorted) {
                if (id != null && !foods.containsKey(id) && !specs.containsKey(id)) {
                    missing.add(id);
                }
            }
        }
        return new Report(foods.size(), contents, specs.size(), List.copyOf(missing));
    }

    public static Report audit(Map<ResourceLocation, FoodObservable> observables,
                               Map<ResourceLocation, FoodOverrideSpec> overrides) {
        return audit(observables, overrides, List.of());
    }
}
