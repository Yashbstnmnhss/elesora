package com.agsl.elesora.binding.compile;

import com.agsl.elesora.binding.AlloyHolder;
import com.agsl.elesora.binding.AlloySpec;
import com.agsl.elesora.binding.Coefficients;
import com.agsl.elesora.binding.domain.Domains;
import com.agsl.elesora.binding.form.FormProjection;
import com.agsl.elesora.binding.SubstanceGroups;
import com.agsl.elesora.binding.RecipeGraph;
import net.minecraft.resources.ResourceLocation;

import java.util.*;

public final class MassLedger {
    private static volatile Map<ResourceLocation, Double> masses = Map.of();

    private MassLedger() {
    }

    public static void solve() {
        masses = Map.of();
        Map<ResourceLocation, Double> memo = new LinkedHashMap<>();
        Set<ResourceLocation> visiting = new HashSet<>();
        List<ResourceLocation> derived = new ArrayList<>(RecipeGraph.edges().keySet());
        derived.sort(ResourceLocation::compareTo);
        for (ResourceLocation id : derived) {
            if (BindingSolver.ignored(id)) {
                continue;
            }
            double mass = resolve(id, memo, visiting);
            if (mass > 0.0) {
                memo.put(id, round(mass));
            }
        }
        for (int pass = 0; pass < 3; pass++) {
            Map<ResourceLocation, Double> next = new LinkedHashMap<>(memo);
            boolean changed = false;
            for (ResourceLocation id : derived) {
                if (BindingSolver.ignored(id)) {
                    continue;
                }
                ResourceLocation base = sameFormBase(id);
                if (base != null) {
                    double value = round(massOf(base, memo));
                    changed |= !Objects.equals(next.put(id, value), value);
                    continue;
                }
                RecipeGraph.Edge edge = bestEdge(id, memo, new HashSet<>());
                if (edge == null) {
                    continue;
                }
                double total = 0.0;
                boolean complete = true;
                for (RecipeGraph.Slot slot : edge.slots()) {
                    double sum = 0.0;
                    int seen = 0;
                    for (ResourceLocation candidate : slot.candidates()) {
                        double value = massOf(candidate, memo);
                        if (value > 0.0) {
                            sum += value;
                            seen++;
                        }
                    }
                    if (seen == 0) {
                        complete = false;
                        break;
                    }
                    total += sum / seen;
                }
                if (!complete || total <= 0.0) {
                    continue;
                }
                double value = round(total / Math.max(1, edge.count()));
                Double current = next.get(id);
                if (current == null || Math.abs(current - value) > Coefficients.value("mass_convergence", id, 0.005)) {
                    next.put(id, value);
                    changed = true;
                }
            }
            memo = next;
            if (!changed) {
                break;
            }
        }
        masses = Map.copyOf(memo);
    }

    private static double massOf(ResourceLocation id, Map<ResourceLocation, Double> memo) {
        Double value = memo.get(id);
        if (value != null) {
            return value;
        }
        return volume(id);
    }

    private static double resolve(ResourceLocation id, Map<ResourceLocation, Double> memo,
                                  Set<ResourceLocation> visiting) {
        Double cached = memo.get(id);
        if (cached != null) {
            return cached;
        }
        if (!visiting.add(id)) {
            return volume(id);
        }
        try {
            ResourceLocation base = sameFormBase(id);
            if (base != null) {
                return resolve(base, memo, visiting);
            }
            if (!RecipeGraph.derived(id)) {
                return volume(id);
            }
            RecipeGraph.Edge edge = bestEdge(id, memo, visiting);
            if (edge == null) {
                return volume(id);
            }
            double total = 0.0;
            for (RecipeGraph.Slot slot : edge.slots()) {
                double sum = 0.0;
                int seen = 0;
                for (ResourceLocation candidate : slot.candidates()) {
                    double value = resolve(candidate, memo, visiting);
                    if (value > 0.0) {
                        sum += value;
                        seen++;
                    }
                }
                if (seen == 0) {
                    return volume(id);
                }
                total += sum / seen;
            }
            if (total <= 0.0) {
                return volume(id);
            }
            double mass = total / Math.max(1, edge.count());
            memo.put(id, mass);
            return mass;
        } finally {
            visiting.remove(id);
        }
    }

    private static RecipeGraph.Edge bestEdge(ResourceLocation id, Map<ResourceLocation, Double> memo,
                                             Set<ResourceLocation> visiting) {
        ResourceLocation source = SubstanceGroups.physicalSource(id);
        AlloySpec alloy = AlloyHolder.byResult(id);
        if (source != null || alloy != null) {
            for (RecipeGraph.Edge edge : RecipeGraph.edgesOf(id)) {
                if (edge.selfReferential() || edge.slots().isEmpty()) {
                    continue;
                }
                if (source != null && edge.slots().stream()
                        .allMatch(slot -> slot.candidates().equals(List.of(source)))) {
                    return edge;
                }
                if (alloy != null && edge.count() == 1 && edge.slots().size() == alloy.totalCount()) {
                    Map<String, Integer> inputs = new TreeMap<>();
                    for (RecipeGraph.Slot slot : edge.slots()) {
                        if (slot.candidates().size() == 1) {
                            inputs.merge(slot.candidates().getFirst().toString(), 1, Integer::sum);
                        }
                    }
                    if (inputs.equals(alloy.parts())) {
                        return edge;
                    }
                }
            }
        }
        List<RecipeGraph.Edge> candidates = RecipeGraph.primaryEdges(id);
        if (candidates.isEmpty()) {
            candidates = RecipeGraph.edgesOf(id);
        }
        RecipeGraph.Edge best = null;
        double bestPerUnit = Double.MAX_VALUE;
        for (RecipeGraph.Edge edge : candidates) {
            if (edge.selfReferential()) {
                continue;
            }
            double total = 0.0;
            boolean complete = true;
            for (RecipeGraph.Slot slot : edge.slots()) {
                double sum = 0.0;
                int seen = 0;
                for (ResourceLocation candidate : slot.candidates()) {
                    double value = resolve(candidate, memo, visiting);
                    if (value > 0.0) {
                        sum += value;
                        seen++;
                    }
                }
                if (seen == 0) {
                    complete = false;
                    break;
                }
                total += sum / seen;
            }
            if (!complete || total <= 0.0) {
                continue;
            }
            double perUnit = total / Math.max(1, edge.count());
            if (perUnit < bestPerUnit) {
                bestPerUnit = perUnit;
                best = edge;
            }
        }
        return best;
    }

    private static ResourceLocation sameFormBase(ResourceLocation id) {
        if (BindingCompile.active()) {
            return null;
        }
        ResourceLocation base = Domains.exactBase(id);
        if (base == null) {
            return null;
        }
        ResourceLocation form = FormProjection.of(id).form();
        return form != null && form.equals(FormProjection.of(base).form()) ? base : null;
    }

    private static double volume(ResourceLocation id) {
        return Math.max(Coefficients.value("mass_min", id, 0.01), BindingSolver.resolve(id).mass());
    }

    private static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    public static Double massOf(ResourceLocation id) {
        return masses.get(id);
    }

    public static int size() {
        return masses.size();
    }
}
