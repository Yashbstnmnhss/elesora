package com.agsl.elesora.rules;

import com.agsl.elesora.binding.domain.food.FoodObservable;
import com.agsl.elesora.binding.domain.food.FoodOverrideSpec;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;

public final class RuleSlices {
    private final RulesSnapshot snapshot;
    private final ViewSpecs views;
    private final Map<ResourceLocation, FoodObservable> foodObservables;
    private final Map<ResourceLocation, FoodOverrideSpec> foodOverrides;

    public RuleSlices(Map<ResourceLocation, FoodObservable> foodObservables,
                      Map<ResourceLocation, FoodOverrideSpec> foodOverrides) {
        this(null, null, foodObservables, foodOverrides);
    }

    RuleSlices(RulesSnapshot snapshot, ViewSpecs views,
               Map<ResourceLocation, FoodObservable> foodObservables,
               Map<ResourceLocation, FoodOverrideSpec> foodOverrides) {
        this.snapshot = snapshot;
        this.views = views;
        this.foodObservables = foodObservables == null ? Map.of() : Map.copyOf(foodObservables);
        this.foodOverrides = foodOverrides == null ? Map.of() : Map.copyOf(foodOverrides);
    }

    public Map<ResourceLocation, FoodObservable> foodObservables() {
        return foodObservables;
    }

    public Map<ResourceLocation, FoodOverrideSpec> foodOverrides() {
        return foodOverrides;
    }

    RulesSnapshot snapshot() {
        return snapshot;
    }

    ViewSpecs views() {
        return views;
    }
}
