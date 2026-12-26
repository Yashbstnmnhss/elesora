package com.agsl.elesora.binding.compile;

import com.agsl.elesora.binding.CompositionSolver;
import com.agsl.elesora.binding.RecipeGraph;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.binding.view.ContainerContentSpec;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.ElementTable;
import java.util.function.ToDoubleFunction;
import net.minecraft.resources.ResourceLocation;

import java.util.*;

public final class SolubleExtraction {
    private static volatile Map<ResourceLocation, Solution> solutions = Map.of();

    public record Solution(ResourceLocation product, List<ElementCount> solute, int soluteUnits,
                           ResourceLocation solventReference, List<ElementCount> solvent,
                           List<ElementCount> aggregate, List<ResourceLocation> directSources) {
        public Solution {
            solute = List.copyOf(solute);
            solvent = List.copyOf(solvent);
            aggregate = List.copyOf(aggregate);
            directSources = List.copyOf(directSources);
        }
    }

    private SolubleExtraction() {}

    public static void clear() {
        solutions = Map.of();
    }

    public static List<ElementCount> content(ResourceLocation id) {
        var solution = solutions.get(id);
        return solution == null ? List.of() : solution.aggregate();
    }

    public static Solution solution(ResourceLocation id) {
        return solutions.get(id);
    }

    public static Solution packedSolution(ResourceLocation item) {
        for (var spec : ContainerContentSpec.Holder.all()) {
            if (spec.packing() != null && spec.packing().packed().equals(item)) {
                return solutions.get(spec.id());
            }
        }
        return null;
    }

    public static List<String> prepare(ElementTable table, boolean freezeProduct) {
        var next = new TreeMap<ResourceLocation, Solution>();
        var unresolved = new ArrayList<String>();
        for (var spec : ContainerContentSpec.Holder.all()) {
            var output = spec.extractionProduct();
            if (output == null) {
                continue;
            }
            var carrier = spec.packing().carrier();
            var direct = directSources(RecipeGraph.edgesOf(output), carrier);
            if (direct.isEmpty()) {
                unresolved.add(output + ": no independent extraction source");
                continue;
            }
            var common = MineralLineage.commonCounts(direct.stream().map(CompositionStore::get).toList());
            if (common.isEmpty()) {
                unresolved.add(output + ": independent sources share no exact species atoms");
                continue;
            }
            var targets = BindingSolver.targetsOf(output);
            if (targets.isEmpty()) {
                targets = spec.profile();
            }
            var solids = new ArrayList<>(CompositionSolver.rankedSolid(table, targets, counts -> MineralLineage.contains(common, counts), 32));
            var actual = MineralLineage.retained(common, common,
                    counts -> com.agsl.elesora.substance.compound.CompoundGenerator.validComposition(table, counts)
                            && CompositionSolver.phaseOf(table, counts) == com.agsl.elesora.thermo.Phase.SOLID,
                    counts -> -counts.stream().mapToInt(ElementCount::count).sum());
            if (!actual.isEmpty() && !solids.contains(actual)) {
                solids.addFirst(actual);
            }
            var solvent = spec.solventReference() == null ? Optional.<List<ElementCount>>empty()
                    : ContainerContentSpec.declaredComposition(table, spec.solventReference());
            int units = carrierYield(RecipeGraph.edgesOf(output), carrier);
            boolean carrierPhase = solvent.filter(counts -> phaseFeasible(table, counts, spec.phase())).isPresent();
            boolean matched = false;
            for (var solid : solids) {
                if (!freezeProduct && !CompositionStore.get(output).equals(solid)) {
                    continue;
                }
                if (!carrierPhase || units <= 0 || units > 64) {
                    continue;
                }
                var aggregate = ContainerContentSpec.combine(ContainerContentSpec.scale(solid, units), solvent.get());
                next.put(spec.id(), new Solution(output, solid, units, spec.solventReference(), solvent.get(), aggregate, direct));
                if (freezeProduct) {
                    CompositionSolver.force(output, solid);
                    CompositionStore.put(output, solid);
                }
                matched = true;
                break;
            }
            if (!matched) {
                unresolved.add(output + ": no common solid extract in the carrier phase; solids=" + solids.size()
                        + ", source=" + common + ", yield=" + units + ", carrierFeasible=" + carrierPhase);
            }
        }
        solutions = Map.copyOf(next);
        return List.copyOf(unresolved);
    }

    private static boolean phaseFeasible(ElementTable table, List<ElementCount> counts, com.agsl.elesora.thermo.Phase phase) {
        if (CompositionSolver.phaseOf(table, counts) == phase) {
            return true;
        }
        if (phase != com.agsl.elesora.thermo.Phase.LIQUID) {
            return false;
        }
        double melt = CompositionSolver.meltingPoint(table, counts);
        double boil = CompositionSolver.boilingPoint(table, counts);
        return Double.isFinite(melt) && Double.isFinite(boil) && boil > melt
                && CompositionSolver.phaseAt(table, counts, (melt + boil) * 0.5) == phase;
    }

    static Double massBound(ElementTable table, ResourceLocation product, ToDoubleFunction<ResourceLocation> mass) {
        if (table == null) {
            return null;
        }
        var solution = solutions.values().stream().filter(value -> value.product().equals(product)).findFirst().orElse(null);
        if (solution == null || !CompositionStore.get(product).equals(solution.solute())) {
            return null;
        }
        double unitMass = CompositionSolver.molarMass(table, solution.solute());
        double bound = unitMass;
        for (var source : solution.directSources()) {
            var counts = CompositionStore.get(source);
            if (!MineralLineage.contains(counts, solution.solute())) {
                return null;
            }
            double sourceMass = CompositionSolver.molarMass(table, counts);
            double available = mass.applyAsDouble(source);
            if (!Double.isFinite(sourceMass) || sourceMass <= 0 || !Double.isFinite(available) || available <= 0) {
                return null;
            }
            bound = Math.min(bound, available * unitMass / sourceMass);
        }
        return Double.isFinite(bound) && bound > 0 ? bound : null;
    }

    static int carrierYield(List<RecipeGraph.Edge> edges, ResourceLocation carrier) {
        var counts = new TreeSet<Integer>();
        for (var edge : edges) {
            if (edge.slots().size() == 1 && edge.slots().getFirst().candidates().equals(List.of(carrier))) {
                counts.add(edge.count());
            }
        }
        return counts.size() == 1 ? counts.first() : 0;
    }

    static List<ResourceLocation> directSources(List<RecipeGraph.Edge> edges, ResourceLocation carrier) {
        var sources = new TreeSet<ResourceLocation>();
        boolean carrierSeen = false;
        for (var edge : edges) {
            if (edge.selfReferential() || edge.slots().size() != 1 || edge.slots().getFirst().candidates().isEmpty()) {
                return List.of();
            }
            for (var candidate : edge.slots().getFirst().candidates()) {
                if (candidate.equals(carrier)) {
                    carrierSeen = true;
                } else {
                    if (edge.count() != 1) {
                        return List.of();
                    }
                    sources.add(candidate);
                }
            }
        }
        return carrierSeen ? List.copyOf(sources) : List.of();
    }
}
