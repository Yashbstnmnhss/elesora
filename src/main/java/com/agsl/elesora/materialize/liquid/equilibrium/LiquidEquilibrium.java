package com.agsl.elesora.materialize.liquid.equilibrium;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.materialize.liquid.core.FluidContent;
import com.agsl.elesora.materialize.liquid.core.VolumeModel;
import com.agsl.elesora.substance.compound.CompoundMetrics;
import com.agsl.elesora.substance.element.ElementTable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class LiquidEquilibrium {
    private LiquidEquilibrium() {
    }

    public record Result(boolean evaluated, List<PhaseAllocation> phases) {
        public Result {
            phases = List.copyOf(phases == null ? List.of() : phases);
        }

        public static Result unevaluated() {
            return new Result(false, List.of());
        }

        public Map<CompositionData, Double> totals() {
            Map<CompositionData, Double> totals = new LinkedHashMap<>();
            for (PhaseAllocation phase : phases) {
                for (Map.Entry<CompositionData, Double> entry : phase.amounts().entrySet()) {
                    totals.merge(entry.getKey(), entry.getValue(), Double::sum);
                }
            }
            return Collections.unmodifiableMap(totals);
        }
    }

    public static Result solve(ElementTable table, FluidContent content,
                               FluidRules.Interaction interaction) {
        if (table == null || content == null || content.empty()) {
            return new Result(true, List.of());
        }
        FluidRules.Interaction rules = interaction == null
                ? FluidRules.Interaction.DEFAULT : interaction;
        double criticalChi = Double.isFinite(rules.criticalChi())
                ? Math.max(0.0, rules.criticalChi()) : 2.0;
        List<CompositionData> species = new ArrayList<>(content.amounts().keySet());
        species.sort(Comparator.comparing(CompositionData::displayOrderKey));
        if (species.size() > 64) {
            return Result.unevaluated();
        }
        List<List<CompositionData>> groups = new ArrayList<>();
        for (CompositionData candidate : species) {
            boolean placed = false;
            for (List<CompositionData> group : groups) {
                boolean compatible = true;
                for (CompositionData member : group) {
                    double chi = InteractionModel.chi(table, member, candidate,
                            content.temperature(), rules);
                    if (!Double.isFinite(chi) || chi > criticalChi + 1.0e-9) {
                        compatible = false;
                        break;
                    }
                }
                if (compatible) {
                    group.add(candidate);
                    placed = true;
                    break;
                }
            }
            if (!placed) {
                groups.add(new ArrayList<>(List.of(candidate)));
            }
        }
        List<PhaseAllocation> phases = new ArrayList<>(groups.size());
        for (List<CompositionData> group : groups) {
            Map<CompositionData, Double> amounts = new LinkedHashMap<>();
            for (CompositionData member : group) {
                amounts.put(member, content.amounts().get(member));
            }
            FluidContent phaseContent = new FluidContent(amounts, content.temperature());
            double volume = VolumeModel.volume(table, phaseContent);
            double mass = 0.0;
            for (Map.Entry<CompositionData, Double> entry : phaseContent.amounts().entrySet()) {
                mass += entry.getValue() * CompoundMetrics.of(table, entry.getKey().counts()).mass();
            }
            double density = volume > 0.0 ? mass / volume : 0.0;
            phases.add(new PhaseAllocation(amounts, phaseContent.totalMoles(), volume, density));
        }
        phases.sort(Comparator.comparingDouble(PhaseAllocation::density).reversed()
                .thenComparing(Comparator.comparingDouble(PhaseAllocation::moles).reversed())
                .thenComparing(PhaseAllocation::signature));
        return new Result(true, phases);
    }

    public static Result solve(ElementTable table, FluidContent content) {
        return solve(table, content, FluidRules.get().v1().interaction());
    }
}
