package com.agsl.elesora.binding.compile;

import com.agsl.elesora.binding.AlloyHolder;
import com.agsl.elesora.binding.CompositionSolver;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.binding.view.ContainerContentSpec;
import com.agsl.elesora.binding.view.ContainerView;
import com.agsl.elesora.substance.element.ElementTableHolder;
import com.agsl.elesora.binding.AlloySpec;
import com.agsl.elesora.binding.Coefficients;
import com.agsl.elesora.binding.domain.Domains;
import com.agsl.elesora.binding.conversion.ConversionHolder;
import com.agsl.elesora.binding.form.FormProjection;
import com.agsl.elesora.binding.SubstanceGroups;
import com.agsl.elesora.binding.RecipeGraph;
import net.minecraft.resources.ResourceLocation;

import java.util.*;

public final class MassLedger {
    private static volatile Map<ResourceLocation, Double> masses = Map.of();
    private static volatile Map<ResourceLocation, MassReferenceAudit.Reference> references = Map.of();

    private MassLedger() {
    }

    public static void clear() {
        masses = Map.of();
        references = Map.of();
    }

    public static void solve() {
        clear();
        Map<ResourceLocation, Double> memo = new LinkedHashMap<>();
        Set<ResourceLocation> visiting = new HashSet<>();
        Set<ResourceLocation> outputs = new TreeSet<>(RecipeGraph.edges().keySet());
        outputs.addAll(RecipeGraph.replicas().keySet());
        if (!BindingCompile.active()) {
            outputs.addAll(Domains.unitExactMembers());
            for (var source : SubstanceGroups.physicalSources()) {
                for (var member : SubstanceGroups.physicalMembersOf(source)) {
                    if (unitConversionBase(member) != null) {
                        outputs.add(member);
                    }
                }
            }
        }
        List<ResourceLocation> derived = new ArrayList<>(outputs);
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
                var replica = replicaMass(id,memo,new HashSet<>());
                if (replica != null) {
                    changed |= !Objects.equals(next.put(id,round(replica)),round(replica));
                    continue;
                }
                var soluble = solubleMass(id, memo, new HashSet<>());
                if (soluble != null) {
                    changed |= !Objects.equals(next.put(id, round(soluble)), round(soluble));
                    continue;
                }
                var pigment = pigmentMass(id, memo, new HashSet<>());
                if (pigment != null) {
                    changed |= !Objects.equals(next.put(id, round(pigment)), round(pigment));
                    continue;
                }
                var packed = packingMass(id, memo, new HashSet<>());
                if (packed != null) {
                    changed |= !Objects.equals(next.put(id, round(packed)), round(packed));
                    continue;
                }
                var thermal = thermalMass(id, memo, new HashSet<>());
                if (thermal != null) {
                    changed |= !Objects.equals(next.put(id, round(thermal)), round(thermal));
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
            Double replica = replicaMass(id,memo,visiting);
            if (replica != null) {
                memo.put(id,replica);
                return replica;
            }
            Double soluble = solubleMass(id, memo, visiting);
            if (soluble != null) {
                memo.put(id, soluble);
                return soluble;
            }
            Double pigment = pigmentMass(id, memo, visiting);
            if (pigment != null) {
                memo.put(id, pigment);
                return pigment;
            }
            Double packed = packingMass(id, memo, visiting);
            if (packed != null) {
                memo.put(id, packed);
                return packed;
            }
            Double thermal = thermalMass(id, memo, visiting);
            if (thermal != null) {
                memo.put(id, thermal);
                return thermal;
            }
            ResourceLocation base = sameFormBase(id);
            if (base != null) {
                double mass = resolve(base, memo, visiting);
                memo.put(id, mass);
                return mass;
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

    private static Double replicaMass(ResourceLocation id, Map<ResourceLocation, Double> memo,
                                      Set<ResourceLocation> visiting) {
        if (!ReplicaCompile.frozen(id) || !RecipeGraph.replicas().get(id).exactInputs()) return null;
        double total=0;
        for (var input : RecipeGraph.replicas().get(id).netInputs()) {
            double value=resolve(input,memo,visiting);
            if (!Double.isFinite(value) || value<=0) return null;
            total+=value;
        }
        return Double.isFinite(total) && total>0 ? total : null;
    }

    private static Double solubleMass(ResourceLocation id, Map<ResourceLocation, Double> memo,
                                      Set<ResourceLocation> visiting) {
        return BindingCompile.active() ? null : SolubleExtraction.massBound(ElementTableHolder.get(), id,
                source -> resolve(source, memo, visiting));
    }

    private static Double pigmentMass(ResourceLocation id, Map<ResourceLocation, Double> memo,
                                      Set<ResourceLocation> visiting) {
        return BindingCompile.active() ? null : PigmentCompile.massBound(ElementTableHolder.get(), id,
                source -> resolve(source, memo, visiting));
    }

    private static Double thermalMass(ResourceLocation id, Map<ResourceLocation, Double> memo,
                                      Set<ResourceLocation> visiting) {
        return BindingCompile.active() ? null : ThermalTransform.massBound(ElementTableHolder.get(), id,
                source -> resolve(source, memo, visiting));
    }

    private static Double packingMass(ResourceLocation id, Map<ResourceLocation, Double> memo,
                                      Set<ResourceLocation> visiting) {
        if (BindingCompile.active()) {
            return null;
        }
        var packing = ContainerContentSpec.packingOf(id);
        if (packing == null) {
            return null;
        }
        var table = ElementTableHolder.get();
        var counts = CompositionStore.get(packing.packed());
        if (table == null || counts.isEmpty()) {
            return null;
        }
        var carrier = ContainerView.of(packing.carrier());
        if (!carrier.present() || carrier.shellId() == null) {
            return null;
        }
        double unit = CompositionSolver.molarMass(table, counts);
        if (!Double.isFinite(unit) || unit <= 0.0) {
            return null;
        }
        if (id.equals(packing.packed())) {
            return unit * packing.units();
        }
        return unit + resolve(carrier.shellId(), memo, visiting);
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

    static ResourceLocation sameFormBase(ResourceLocation id) {
        if (BindingCompile.active()) {
            return null;
        }
        ResourceLocation conversion = unitConversionBase(id);
        if (conversion != null) {
            return conversion;
        }
        ResourceLocation base = Domains.exactBase(id);
        if (base == null) {
            return null;
        }
        var link = Domains.traitLink(id);
        if (link != null && link.quantityFromRecipe()) return null;
        if (link != null && link.preserveAssembly() && !CompositionStore.get(id).isEmpty()
                && CompositionStore.get(id).equals(CompositionStore.get(base))) {
            return base;
        }
        ResourceLocation form = FormProjection.of(id).form();
        return form != null && form.equals(FormProjection.of(base).form()) ? base : null;
    }

    static ResourceLocation unitConversionBase(ResourceLocation id) {
        var source = SubstanceGroups.physicalSource(id);
        if (source == null || source.equals(id) || !ConversionHolder.preservesUnit(source, id)) {
            return null;
        }
        var counts = CompositionStore.get(id);
        return !counts.isEmpty() && counts.equals(CompositionStore.get(source)) ? source : null;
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

    static void setReferences(Map<ResourceLocation, MassReferenceAudit.Reference> values) {
        references = Map.copyOf(values);
    }

    public static Map<ResourceLocation, MassReferenceAudit.Reference> references() {
        return references;
    }

    public static int size() {
        return masses.size();
    }
}
