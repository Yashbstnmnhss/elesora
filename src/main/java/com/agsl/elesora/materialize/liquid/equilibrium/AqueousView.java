package com.agsl.elesora.materialize.liquid.equilibrium;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.FluidProperties;
import com.agsl.elesora.substance.element.ElementTable;

import java.util.Set;

public record AqueousView(double waterLikeFraction, double primaryWaterFraction,
                          double temperature, boolean aqueous, FluidProperties properties) {
    public static AqueousView of(ElementTable table, FluidContent content,
                                 Set<CompositionData> waterLikeSpecies,
                                 CompositionData primaryWater,
                                 FluidRules.Aqueous rules) {
        if (content == null || content.empty()) {
            return new AqueousView(0.0, 0.0, FluidRules.get().temperature(), false, FluidProperties.DEFAULT);
        }
        double total = content.totalMoles();
        double waterLike = 0.0;
        double primary = 0.0;
        if (total > 0.0) {
            for (var entry : content.amounts().entrySet()) {
                if (waterLikeSpecies != null && waterLikeSpecies.contains(entry.getKey())) {
                    waterLike += entry.getValue();
                }
                if (primaryWater != null && primaryWater.equals(entry.getKey())) {
                    primary += entry.getValue();
                }
            }
        }
        double waterLikeFraction = total <= 0.0 ? 0.0 : waterLike / total;
        double primaryFraction = total <= 0.0 ? 0.0 : primary / total;
        FluidRules.Aqueous current = rules == null ? FluidRules.Aqueous.DEFAULT : rules;
        boolean aqueous = waterLikeFraction >= current.minWaterLikeFraction()
                && content.temperature() <= current.maxTemperature();
        return new AqueousView(waterLikeFraction, primaryFraction, content.temperature(), aqueous,
                FluidProperties.of(table, content));
    }

    public static AqueousView of(ElementTable table, FluidContent content,
                                 CompositionData primaryWater, FluidRules.Aqueous rules) {
        return of(table, content, primaryWater == null ? Set.of() : Set.of(primaryWater),
                primaryWater, rules);
    }

    public boolean canIrrigate() {
        return aqueous;
    }

    public boolean canDrown() {
        return aqueous;
    }

    public boolean supportsBoating() {
        return aqueous;
    }

    public boolean extinguishesFire() {
        return aqueous;
    }

    public boolean hardensConcrete() {
        return aqueous;
    }

    public boolean spongeAbsorbable() {
        return aqueous;
    }

    public boolean waterloggedProjection() {
        return aqueous;
    }
}
