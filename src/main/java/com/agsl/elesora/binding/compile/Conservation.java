package com.agsl.elesora.binding.compile;

import com.agsl.elesora.binding.*;
import com.agsl.elesora.binding.domain.Domains;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.binding.source.SourceHolder;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.ElementVariantKey;
import com.agsl.elesora.substance.compound.SpeciesIdentity;
import com.agsl.elesora.substance.element.ElementTable;
import com.agsl.elesora.thermo.Phase;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

import java.util.*;
import java.util.function.Function;
import java.util.function.Predicate;

public final class Conservation {
    private static final int MAX_ATOMS = 8;
    private static final int MAX_SAMPLES = 8;

    private Conservation() {
    }

    public static Report solve(ElementTable table) {
        Map<ResourceLocation, List<ElementCount>> resolved = new LinkedHashMap<>();
        Set<ResourceLocation> nodes = new LinkedHashSet<>();
        for (ResourceLocation id : RecipeGraph.edges().keySet()) {
            if (BindingSolver.ignored(id) || CompositionSolver.forced(id) != null) {
                continue;
            }
            List<ElementCount> base = composition(id);
            resolved.put(id, List.copyOf(base));
            nodes.add(SubstanceGroups.canonical(id));
        }
        if (resolved.isEmpty()) {
            return new Report(RecipeGraph.outputCount(), 0, 0, 0, 0, 0, 0, 0, 0, List.of(), List.of());
        }
        for (ReactionSpec reaction : ReactionHolder.reactions()) {
            if (!resolved.containsKey(reaction.product())) {
                resolved.put(reaction.product(), List.copyOf(composition(reaction.product())));
            }
            nodes.add(SubstanceGroups.canonical(reaction.product()));
        }
        for (ResourceLocation source : SubstanceGroups.physicalSources()) {
            if (!resolved.containsKey(source)) {
                continue;
            }
            nodes.add(source);
            List<ElementCount> value = resolved.get(source);
            for (ResourceLocation member : SubstanceGroups.physicalMembersOf(source)) {
                if (resolved.containsKey(member)) {
                    resolved.put(member, value);
                }
            }
        }
        Map<ResourceLocation, String> before = new LinkedHashMap<>();
        for (Map.Entry<ResourceLocation, List<ElementCount>> entry : resolved.entrySet()) {
            before.put(entry.getKey(), formula(table, entry.getValue()));
        }
        Map<ResourceLocation, List<ResourceLocation>> adjacency = new LinkedHashMap<>();
        for (ResourceLocation id : nodes) {
            adjacency.put(id, neighbours(id, nodes));
        }
        List<List<ResourceLocation>> components = components(adjacency);
        ComponentHolder.set(components);
        List<String> samples = new ArrayList<>();
        List<String> unresolvedSamples = new ArrayList<>();
        Map<ResourceLocation, ResourceLocation> roots = new LinkedHashMap<>();
        Tally tally = new Tally();
        int unresolved = 0;
        int cyclic = 0;
        int pooled = 0;
        for (int pass = 0; pass < 2; pass++) {
            tally = new Tally();
            unresolved = 0;
            cyclic = 0;
            unresolvedSamples.clear();
            for (List<ResourceLocation> component : components) {
                Map<ResourceLocation, List<ElementCount>> produced = new LinkedHashMap<>();
                for (ResourceLocation id : component) {
                    List<ElementCount> base = resolved.get(id);
                    if (base == null) {
                        continue;
                    }
                    List<ElementCount> result = derive(table, id, base, resolved, tally);
                    if (result == null || result.isEmpty()) {
                        unresolved++;
                        if (unresolvedSamples.size() < 6) {
                            unresolvedSamples.add(unresolvedProbe(id, resolved));
                        }
                        continue;
                    }
                    produced.put(id, result);
                }
                if (produced.isEmpty()) {
                    continue;
                }
                List<ElementCount> assign = produced.size() == component.size() && unitCycle(component)
                        ? pool(produced.values())
                        : null;
                if (assign != null) {
                    cyclic++;
                }
                for (Map.Entry<ResourceLocation, List<ElementCount>> entry : produced.entrySet()) {
                    List<ElementCount> value = assign != null
                            ? assign
                            : entry.getValue();
                    assign(entry.getKey(), value, table, before, samples);
                    resolved.put(entry.getKey(), value);
                }
            }
            pooled = poolFamilies(table, resolved, before, samples);
            propagateForms(resolved);
        }
        expandGroups(resolved);
        resyncParts(resolved);
        repairSupport(resolved);

        // 打包类
        var packing = RecipeGraph.reversiblePacking();
        for (var id : BuiltInRegistries.ITEM.keySet().stream().sorted().toList()) {
            if (sourceCandidate(id, packing) && !BindingSolver.ignored(id)) {
                roots.put(id, id);
            }
        }
        for (var id : resolved.keySet()) {
            var root = traceRoot(id, resolved, packing);
            if (root != null)
                roots.put(id, root);
        }
        RootHolder.set(roots);

        Set<String> distinct = new HashSet<>();
        for (List<ElementCount> composition : resolved.values()) {
            distinct.add(formula(table, composition));
        }
        return new Report(RecipeGraph.outputCount(), resolved.size(), tally.repaired, tally.rebuilt,
                tally.dropped, unresolved, cyclic, pooled, distinct.size(), List.copyOf(samples),
                List.copyOf(unresolvedSamples));
    }

    private static String unresolvedProbe(ResourceLocation id,
            Map<ResourceLocation, List<ElementCount>> resolved) {
        List<RecipeGraph.Edge> edges = RecipeGraph.edgesOf(id);
        if (edges.isEmpty() || edges.getFirst().slots().isEmpty()) {
            return id.getPath() + " ?";
        }
        List<ResourceLocation> candidates = edges.getFirst().slots().getFirst().candidates();
        ResourceLocation first = candidates.isEmpty() ? null : candidates.getFirst();
        if (first == null) {
            return id.getPath() + " none";
        }
        return id.getPath() + " " + first.getPath()
                + "=" + CompositionStore.get(first).size()
                + (resolved.containsKey(first) ? "R" : "-")
                + (BindingSolver.ignored(first) ? "I" : "-");
    }

    private static void expandGroups(Map<ResourceLocation, List<ElementCount>> resolved) {
        for (ResourceLocation source : SubstanceGroups.physicalSources()) {
            List<ElementCount> value = resolved.get(source);
            if (value == null || value.isEmpty()) {
                value = composition(source);
            }
            if (value == null || value.isEmpty()) {
                continue;
            }
            for (ResourceLocation member : SubstanceGroups.physicalMembersOf(source)) {
                CompositionSolver.force(member, value);
                PartLedger.remove(member);
                resolved.put(member, value);
            }
        }
    }

    private static void assign(ResourceLocation id, List<ElementCount> composition, ElementTable table,
            Map<ResourceLocation, String> before, List<String> samples) {
        CompositionSolver.force(id, composition);
        if (samples.size() < MAX_SAMPLES) {
            String from = before.getOrDefault(id, "");
            String to = formula(table, composition);
            if (!from.isEmpty() && !from.equals(to)) {
                samples.add(id.getPath() + " " + from + "->" + to);
            }
        }
    }

    private static void propagateForms(Map<ResourceLocation, List<ElementCount>> resolved) {
        Map<String, List<ResourceLocation>> byClass = new LinkedHashMap<>();
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
            if (BindingSolver.ignored(id) || SubstanceGroups.declared(id)) {
                continue;
            }
            String blockClass = RecipeGraph.blockClass(BuiltInRegistries.ITEM.get(id));
            if (blockClass != null) {
                byClass.computeIfAbsent(blockClass, key -> new ArrayList<>()).add(id);
            }
        }
        for (List<ResourceLocation> group : byClass.values()) {
            List<ResourceLocation> derived = new ArrayList<>();
            for (ResourceLocation id : group) {
                List<ElementCount> composition = resolved.get(id);
                if (composition != null && !composition.isEmpty()
                        && !RecipeGraph.primaryEdges(id).isEmpty()
                        && !InheritedHolder.inherited(id)) {
                    derived.add(id);
                }
            }
            if (derived.size() != 1) {
                continue;
            }
            List<ElementCount> inherited = resolved.get(derived.getFirst());
            for (ResourceLocation id : group) {
                if (!RecipeGraph.primaryEdges(id).isEmpty()) {
                    continue;
                }
                List<ElementCount> composition = resolved.get(id);
                if (composition != null && !composition.isEmpty()) {
                    continue;
                }
                resolved.put(id, inherited);
                CompositionSolver.force(id, inherited);
                InheritedHolder.add(id);
            }
        }
    }

    private static void repairSupport(Map<ResourceLocation, List<ElementCount>> resolved) {
        for (ResourceLocation id : new ArrayList<>(resolved.keySet())) {
            Primitive.Kind kind = Primitive.of(id, 3).kind();
            if (kind != Primitive.Kind.COMPOSITE && kind != Primitive.Kind.CONTENT
                    && kind != Primitive.Kind.STATE) {
                continue;
            }
            List<ResourceLocation> parts = PartLedger.partsOf(id);
            if (parts.size() < 2) {
                continue;
            }
            List<ElementCount> composition = resolved.get(id);
            if (composition == null || composition.isEmpty()) {
                continue;
            }
            Map<ElementVariantKey, Integer> counts = new TreeMap<>();
            Set<ElementVariantKey> support = new HashSet<>();
            for (ElementCount count : composition) {
                counts.merge(ElementVariantKey.of(count), count.count(), Math::addExact);
                support.add(ElementVariantKey.of(count));
            }
            boolean changed = false;
            for (ResourceLocation part : parts) {
                ResourceLocation canonical = SubstanceGroups.canonical(part);
                List<ElementCount> partComposition = resolved.get(canonical);
                if (partComposition == null) {
                    partComposition = CompositionStore.get(canonical);
                }
                if (partComposition == null) {
                    continue;
                }
                for (ElementCount count : partComposition) {
                    if (support.add(ElementVariantKey.of(count))) {
                        counts.put(ElementVariantKey.of(count), 1);
                        changed = true;
                    }
                }
            }
            if (!changed) {
                continue;
            }
            List<ElementCount> repaired = new ArrayList<>();
            for (Map.Entry<ElementVariantKey, Integer> entry : counts.entrySet()) {
                repaired.add(entry.getKey().withCount(entry.getValue()));
            }
            List<ElementCount> value = List.copyOf(repaired);
            CompositionSolver.force(id, value);
            resolved.put(id, value);
        }
    }

    public static void resyncVariants() {
        for (ResourceLocation source : SubstanceGroups.physicalSources()) {
            List<ElementCount> value = CompositionStore.get(source);
            if (value.isEmpty()) {
                value = CompositionSolver.forced(source);
            }
            if (value == null || value.isEmpty()) {
                continue;
            }
            for (ResourceLocation member : SubstanceGroups.physicalMembersOf(source)) {
                CompositionSolver.force(member, value);
                CompositionStore.put(member, value);
            }
        }
    }

    public static int enforceSupport() {
        List<ResourceLocation> ids = new ArrayList<>(RecipeGraph.edges().keySet());
        ids.sort(ResourceLocation::compareTo);
        int total = 0;
        int adjusted;
        do {
            adjusted = clipUnsupported(ids);
            total += adjusted;
        } while (adjusted > 0);
        return total;
    }

    private static int clipUnsupported(List<ResourceLocation> ids) {
        int adjusted = 0;
        for (ResourceLocation id : ids) {
            List<ElementCount> product = CompositionStore.get(id);
            if (product.isEmpty()) {
                continue;
            }
            Set<Integer> inputSupport = inputSupport(id);
            if (inputSupport.isEmpty()) {
                continue;
            }
            List<ElementCount> clipped = new ArrayList<>();
            for (ElementCount count : product) {
                if (inputSupport.contains(count.elementIndex())) {
                    clipped.add(count);
                }
            }
            if (clipped.size() == product.size() || clipped.isEmpty()) {
                continue;
            }
            List<ElementCount> value = List.copyOf(clipped);
            CompositionSolver.force(id, value);
            CompositionStore.put(id, value);
            adjusted++;
        }
        return adjusted;
    }

    public static int pruneParts() {
        int pruned = 0;
        List<ResourceLocation> ids = new ArrayList<>(PartLedger.slotsAll().keySet());
        ids.sort(ResourceLocation::compareTo);
        for (ResourceLocation id : ids) {
            List<ElementCount> product = CompositionStore.get(id);
            if (product.isEmpty()) {
                continue;
            }
            Set<Integer> support = new HashSet<>();
            for (ElementCount count : product) {
                support.add(count.elementIndex());
            }
            List<ResourceLocation> parts = PartLedger.partsOf(id);
            List<ResourceLocation> kept = new ArrayList<>();
            for (ResourceLocation part : parts) {
                List<ElementCount> composition = CompositionStore.get(part);
                if (composition.isEmpty()) {
                    continue;
                }
                boolean inside = true;
                for (ElementCount count : composition) {
                    if (!support.contains(count.elementIndex())) {
                        inside = false;
                        break;
                    }
                }
                if (inside) {
                    kept.add(part);
                }
            }
            if (kept.size() == parts.size()) {
                continue;
            }
            if (kept.size() >= 2) {
                PartLedger.put(id, kept);
            } else {
                PartLedger.remove(id);
            }
            pruned++;
        }
        return pruned;
    }

    private static List<ResourceLocation> provenanceParents(ResourceLocation id,
            Map<ResourceLocation, List<ElementCount>> resolved,
            Map<ResourceLocation, ResourceLocation> packing) {
        var unpacked = packing.get(id);
        if (unpacked != null)
            return List.of(unpacked);

        var target = compositionOf(id, resolved);
        if (target.isEmpty())
            return List.of();
        var identity = new SpeciesIdentity(target, Optional.empty());
        Set<ResourceLocation> matches = new TreeSet<>();
        Set<ResourceLocation> singleInputs = new TreeSet<>();

        for (var edge : RecipeGraph.edgesOf(id)) {
            if (edge.selfReferential())
                continue;
            Set<ResourceLocation> inputs = new TreeSet<>();
            for (var slot : edge.slots()) {
                for (var candidate : slot.candidates()) {
                    if (candidate.equals(id))
                        continue;
                    inputs.add(candidate);
                    var composition = compositionOf(candidate, resolved);
                    if (!composition.isEmpty() && identity.equals(
                            new SpeciesIdentity(composition, Optional.empty()))) {
                        matches.add(candidate);
                    }
                }
            }
            if (inputs.size() == 1) {
                singleInputs.add(inputs.iterator().next());
            }
        }
        return List.copyOf(matches.isEmpty() ? singleInputs : matches);
    }

    private static ResourceLocation traceRoot(ResourceLocation id,
            Map<ResourceLocation, List<ElementCount>> resolved,
            Map<ResourceLocation, ResourceLocation> packing) {
        return traceRoot(id, candidate -> sourceCandidate(candidate, packing),
                candidate -> provenanceParents(candidate, resolved, packing));
    }

    static ResourceLocation traceRoot(ResourceLocation id, Predicate<ResourceLocation> isSource,
            Function<ResourceLocation, List<ResourceLocation>> parentsOf) {
        Set<ResourceLocation> visited = new HashSet<>();
        Set<ResourceLocation> sources = new TreeSet<>();
        Deque<ResourceLocation> pending = new ArrayDeque<>();
        pending.add(id);
        boolean unknown = false;

        while (!pending.isEmpty()) {
            var current = pending.removeFirst();
            if (!visited.add(current))
                continue;
            if (isSource.test(current)) {
                sources.add(current);
                continue;
            }
            var parents = parentsOf.apply(current);
            if (parents.isEmpty()) {
                unknown = true;
            } else {
                pending.addAll(parents);
            }
        }
        return !unknown && sources.size() == 1
                ? sources.iterator().next()
                : null;
    }

    static Set<Integer> inputSupport(ResourceLocation id) {
        Set<Integer> support = new HashSet<>();
        List<RecipeGraph.Edge> edges = RecipeGraph.primaryEdges(id);
        if (edges.isEmpty()) {
            edges = RecipeGraph.edgesOf(id);
        }
        for (RecipeGraph.Edge edge : edges) {
            if (edge.selfReferential()) {
                continue;
            }
            Set<Integer> edgeSupport = new HashSet<>();
            boolean complete = true;
            for (RecipeGraph.Slot slot : edge.slots()) {
                boolean seen = false;
                for (ResourceLocation candidate : slot.candidates()) {
                    if (candidate.equals(id)) {
                        continue;
                    }
                    List<ElementCount> composition = CompositionStore.get(candidate);
                    if (composition.isEmpty()) {
                        continue;
                    }
                    seen = true;
                    for (ElementCount count : composition) {
                        edgeSupport.add(count.elementIndex());
                    }
                }
                if (!seen) {
                    complete = false;
                    break;
                }
            }
            if (complete && !edgeSupport.isEmpty()) {
                support.addAll(edgeSupport);
            }
        }
        return support;
    }

    public static void resyncStoredParts() {
        resyncStoredParts(false);
    }

    public static void resyncStoredParts(boolean preserveDomains) {
        for (ResourceLocation id : RecipeGraph.edges().keySet()) {
            if (preserveDomains && Domains.exactBase(id) != null) {
                continue;
            }
            if (Primitive.of(id, 12).kind() != Primitive.Kind.COMPOSITE) {
                continue;
            }
            if (PartLedger.slotsOf(id).size() >= 2) {
                continue;
            }
            List<RecipeGraph.Edge> usable = RecipeGraph.primaryEdges(id);
            if (usable.isEmpty()) {
                usable = RecipeGraph.edgesOf(id);
            }
            for (RecipeGraph.Edge edge : usable) {
                if (edge.selfReferential() || edge.slots().size() < 2) {
                    continue;
                }
                List<ResourceLocation> slots = new ArrayList<>();
                for (RecipeGraph.Slot slot : edge.slots()) {
                    if (!slot.candidates().isEmpty()) {
                        slots.add(slot.candidates().getFirst());
                    }
                }
                if (slots.size() >= 2) {
                    PartLedger.put(id, slots);
                    break;
                }
            }
        }
        for (ResourceLocation id : PartLedger.slotsAll().keySet()) {
            if (preserveDomains && Domains.exactBase(id) != null) {
                continue;
            }
            Primitive.Kind kind = Primitive.of(id, 3).kind();
            if (kind != Primitive.Kind.COMPOSITE && kind != Primitive.Kind.CONTENT
                    && kind != Primitive.Kind.STATE) {
                continue;
            }
            List<ResourceLocation> slots = PartLedger.slotsOf(id);
            if (slots.size() < 2) {
                continue;
            }
            Map<ElementVariantKey, Integer> counts = new TreeMap<>();
            for (ResourceLocation slot : slots) {
                List<ElementCount> composition = CompositionStore.get(slot);
                if (composition.isEmpty()) {
                    composition = CompositionSolver.forced(slot);
                }
                if (composition == null) {
                    composition = List.of();
                }
                for (ElementCount count : composition) {
                    counts.merge(ElementVariantKey.of(count), count.count(), Math::addExact);
                }
            }
            if (counts.isEmpty()) {
                continue;
            }
            List<ElementCount> value = keepParts(counts, reduceVariants(counts));
            CompositionSolver.force(id, value);
            CompositionStore.put(id, value);
        }
    }

    private static List<ElementCount> keepParts(Map<ElementVariantKey, Integer> counts,
            List<ElementCount> value) {
        Set<ElementVariantKey> present = new HashSet<>();
        for (ElementCount count : value) {
            present.add(ElementVariantKey.of(count));
        }
        if (present.containsAll(counts.keySet())) {
            return value;
        }
        List<ElementCount> kept = new ArrayList<>();
        for (Map.Entry<ElementVariantKey, Integer> entry : counts.entrySet()) {
            kept.add(entry.getKey().withCount(1));
        }
        return List.copyOf(kept);
    }

    private static void resyncParts(Map<ResourceLocation, List<ElementCount>> resolved) {
        for (ResourceLocation id : new ArrayList<>(resolved.keySet())) {
            Primitive.Kind kind = Primitive.of(id, 3).kind();
            if (kind != Primitive.Kind.COMPOSITE && kind != Primitive.Kind.CONTENT
                    && kind != Primitive.Kind.STATE) {
                continue;
            }
            List<ResourceLocation> slots = PartLedger.slotsOf(id);
            if (slots.size() < 2) {
                continue;
            }
            Map<ElementVariantKey, Integer> counts = new TreeMap<>();
            for (ResourceLocation slot : slots) {
                for (ElementCount count : compositionOf(slot, resolved)) {
                    counts.merge(ElementVariantKey.of(count), count.count(), Math::addExact);
                }
            }
            if (counts.isEmpty()) {
                continue;
            }
            List<ElementCount> value = keepParts(counts, reduceVariants(counts));
            CompositionSolver.force(id, value);
            CompositionStore.put(id, value);
            resolved.put(id, value);
        }
    }

    private static boolean sourceCandidate(ResourceLocation id,
            Map<ResourceLocation, ResourceLocation> packing) {
        if (packing.containsKey(id))
            return false;
        if ("world".equals(SourceHolder.originOf(id)))
            return true;
        if (!LootSourceHolder.isWorldObtainable(id) && !LootSourceHolder.isEntityDrop(id))
            return false;

        var edges = RecipeGraph.edgesOf(id);
        return edges.isEmpty() || edges.stream().allMatch(edge -> edge.slots().size() == 1
                && edge.slots().getFirst().candidates().size() == 1
                && id.equals(packing.get(
                        edge.slots().getFirst().candidates().getFirst())));
    }

    private static int poolFamilies(ElementTable table, Map<ResourceLocation, List<ElementCount>> resolved,
            Map<ResourceLocation, String> before, List<String> samples) {
        Map<String, List<ResourceLocation>> families = new LinkedHashMap<>();
        for (ResourceLocation id : resolved.keySet()) {
            if (SubstanceGroups.declared(id)) {
                continue;
            }
            String family = BindingSolver.projectionFamilyOf(id);
            if (family != null) {
                families.computeIfAbsent(family, key -> new ArrayList<>()).add(id);
            }
        }
        int pooled = 0;
        for (List<ResourceLocation> members : families.values()) {
            if (members.size() < 2) {
                continue;
            }
            List<List<ElementCount>> values = new ArrayList<>();
            List<ResourceLocation> owners = new ArrayList<>();
            for (ResourceLocation id : members) {
                List<ElementCount> composition = resolved.get(id);
                if (composition != null && !composition.isEmpty()) {
                    values.add(composition);
                    owners.add(id);
                }
            }
            if (values.size() < 2) {
                continue;
            }
            for (List<Integer> cluster : clusters(values)) {
                List<List<ElementCount>> clusterValues = new ArrayList<>();
                List<ResourceLocation> clusterMembers = new ArrayList<>();
                for (int index : cluster) {
                    clusterValues.add(values.get(index));
                    clusterMembers.add(owners.get(index));
                }
                if (clusterValues.size() < 2) {
                    continue;
                }
                List<ElementCount> merged = pool(clusterValues);
                if (merged.isEmpty()) {
                    continue;
                }

                for (ResourceLocation id : clusterMembers) {
                    if (dropsParts(id, merged, resolved)) {
                        continue;
                    }
                    assign(id, merged, table, before, samples);
                    resolved.put(id, merged);
                }
                pooled++;
            }
        }
        return pooled;
    }

    private static boolean dropsParts(ResourceLocation id, List<ElementCount> candidate,
            Map<ResourceLocation, List<ElementCount>> resolved) {
        List<ResourceLocation> parts = PartLedger.partsOf(id);
        if (parts.size() < 2) {
            return false;
        }
        Set<Integer> support = new HashSet<>();
        for (ElementCount count : candidate) {
            support.add(count.elementIndex());
        }
        for (ResourceLocation part : parts) {
            for (ElementCount count : compositionOf(part, resolved)) {
                if (!support.contains(count.elementIndex())) {
                    return true;
                }
            }
        }
        return false;
    }

    private static List<ElementCount> derive(ElementTable table, ResourceLocation id, List<ElementCount> base,
            Map<ResourceLocation, List<ElementCount>> resolved, Tally tally) {
        AlloySpec alloy = AlloyHolder.byResult(id);
        if (alloy != null) {
            Map<ElementVariantKey, Integer> counts = new TreeMap<>();
            for (AlloySpec.Component component : alloy.components()) {
                List<ElementCount> input = compositionOf(component.item(), resolved);
                if (input.isEmpty()) {
                    return List.of();
                }
                for (ElementCount part : input) {
                    counts.merge(ElementVariantKey.of(part), Math.multiplyExact(part.count(), component.count()),
                            Math::addExact);
                }
            }
            return reduceVariants(counts);
        }
        ReactionSpec reaction = ReactionHolder.byProduct(id);
        if (reaction != null) {
            List<ElementCount> source = compositionOf(reaction.base(), resolved);
            if (!source.isEmpty()) {
                return ReactionDelta.apply(table, source, reaction);
            }
        }
        var thermal = ThermalTransform.derive(table, id, input -> compositionOf(input, resolved));
        if (thermal.isPresent()) {
            return thermal.get();
        }
        var woodenRod = HomogeneousExtraction.woodenRod(table, id, base, input -> compositionOf(input, resolved));
        if (!woodenRod.isEmpty()) {
            return woodenRod;
        }
        if (Primitive.mineralSource(id) && !base.isEmpty()) {
            return base;
        }
        Map<Integer, Double> best = Map.of();
        RecipeGraph.Edge bestEdge = null;
        double bestCoverage = -1.0;
        List<RecipeGraph.Edge> usable = RecipeGraph.primaryEdges(id);
        if (usable.isEmpty()) {
            usable = new ArrayList<>();
            for (RecipeGraph.Edge edge : RecipeGraph.edgesOf(id)) {
                if (!selfReferential(edge, id)) {
                    usable.add(edge);
                }
            }
        }
        List<RecipeGraph.Edge> external = new ArrayList<>();
        List<ResourceLocation> component = ComponentHolder.componentOf(id);
        for (RecipeGraph.Edge edge : usable) {
            if (!internalEdge(edge, component)) {
                external.add(edge);
            }
        }
        if (!external.isEmpty()) {
            usable = external;
        }
        double bestMass = -1.0;
        for (RecipeGraph.Edge edge : usable) {
            Map<Integer, Double> mixture = mixture(table, id, edge, resolved);
            if (mixture.isEmpty()) {
                continue;
            }
            double coverage = coverage(base, mixture);
            double mass = edgeMass(table, edge, resolved);
            boolean better = mass > bestMass * 1.05
                    || (mass >= bestMass * 0.95 && coverage > bestCoverage);
            if (better) {
                bestCoverage = coverage;
                bestMass = mass;
                best = mixture;
                bestEdge = edge;
            }
        }
        if (best.isEmpty()) {
            return List.of();
        }

        Map<Integer, Double> kept = new TreeMap<>();
        double total = 0.0;
        List<ElementCount> preserved = uniformKind(bestEdge, resolved);
        if (!preserved.isEmpty()) {
            return partsAware(id, bestEdge, resolved, preserved);
        }
        if (bestEdge.secondary()) {
            List<ElementCount> modified = modifiedForm(bestEdge, resolved, id);
            if (!modified.isEmpty()) {
                return partsAware(id, bestEdge, resolved, modified);
            }
        }
        boolean assembly = distinctKinds(bestEdge, resolved) >= 2
                || reshape(base, best);
        if (assembly) {
            for (Map.Entry<Integer, Double> entry : best.entrySet()) {
                if (entry.getValue() <= 0.0) {
                    continue;
                }
                kept.put(entry.getKey(), entry.getValue());
                total += entry.getValue();
            }
        } else {
            for (Map.Entry<Integer, Double> entry : best.entrySet()) {
                if (entry.getValue() <= 0.0) {
                    continue;
                }
                if (contains(base, entry.getKey())) {
                    kept.put(entry.getKey(), entry.getValue());
                    total += entry.getValue();
                } else {
                    tally.dropped += (int) Math.round(entry.getValue());
                }
            }
        }
        if (kept.isEmpty()) {
            tally.rebuilt++;
            List<Map.Entry<Integer, Double>> ranked = new ArrayList<>(best.entrySet());
            ranked.sort((first, second) -> {
                int byValue = Double.compare(second.getValue(), first.getValue());
                return byValue != 0 ? byValue : Integer.compare(first.getKey(), second.getKey());
            });
            for (int i = 0; i < Math.min(3, ranked.size()); i++) {
                kept.put(ranked.get(i).getKey(), ranked.get(i).getValue());
                total += ranked.get(i).getValue();
            }
        } else if (kept.size() < best.size()) {
            tally.repaired++;
        }
        if (kept.size() < 2 && best.size() >= 2) {
            List<Map.Entry<Integer, Double>> ranked = new ArrayList<>(best.entrySet());
            ranked.sort((first, second) -> Double.compare(second.getValue(), first.getValue()));
            for (Map.Entry<Integer, Double> entry : ranked) {
                if (kept.containsKey(entry.getKey())) {
                    continue;
                }
                double weight = Math.max(total * 0.25, entry.getValue());
                kept.put(entry.getKey(), weight);
                total += weight;
                break;
            }
        }
        if (total <= 0.0) {
            return List.of();
        }
        int kinds = distinctKinds(bestEdge, resolved);
        int budget;
        if (kinds >= 2) {
            int cap = Coefficients.count("composite_budget_cap", null, 12);
            double scale = Coefficients.value("composite_budget_scale", null, 3.0);
            budget = Math.min(cap, (int) Math.round(scale * kinds));
        } else {
            budget = maxAtoms();
        }
        Map<Integer, Integer> counts = new TreeMap<>();
        for (Map.Entry<Integer, Double> entry : kept.entrySet()) {
            counts.put(entry.getKey(), Math.max(1, (int) Math.round(budget * entry.getValue() / total)));
        }
        List<ElementCount> shaped = normalise(counts, budget);
        return recordParts(id, bestEdge, resolved, shaped);
    }

    private static List<ElementCount> partsAware(ResourceLocation id, RecipeGraph.Edge edge,
            Map<ResourceLocation, List<ElementCount>> resolved,
            List<ElementCount> shaped) {
        Primitive.Kind kind = Primitive.of(id, maxAtoms()).kind();
        if (kind == Primitive.Kind.COMPOSITE || kind == Primitive.Kind.CONTENT
                || kind == Primitive.Kind.STATE) {
            return recordParts(id, edge, resolved, shaped);
        }
        return shaped;
    }

    private static List<ElementCount> recordParts(ResourceLocation id, RecipeGraph.Edge edge,
            Map<ResourceLocation, List<ElementCount>> resolved,
            List<ElementCount> shaped) {
        if (edge == null || shaped.isEmpty()) {
            return shaped;
        }
        Set<Integer> support = new HashSet<>();
        for (ElementCount count : shaped) {
            support.add(count.elementIndex());
        }
        List<ResourceLocation> chosen = new ArrayList<>();
        for (RecipeGraph.Slot slot : edge.slots()) {
            ResourceLocation best = null;
            double bestScore = -1.0;
            for (ResourceLocation candidate : slot.candidates()) {
                List<ElementCount> composition = compositionOf(candidate, resolved);
                if (composition.isEmpty()) {
                    continue;
                }
                boolean inside = true;
                double overlap = 0.0;
                for (ElementCount count : composition) {
                    if (support.contains(count.elementIndex())) {
                        overlap += count.count();
                    } else {
                        inside = false;
                    }
                }
                double score = (inside ? 1_000_000.0 : 0.0) + overlap;
                if (score > bestScore) {
                    bestScore = score;
                    best = candidate;
                }
            }
            if (best != null) {
                chosen.add(best);
            }
        }
        if (chosen.size() <= 1) {
            return shaped;
        }
        Primitive.Kind kind = Primitive.of(id, maxAtoms()).kind();
        if (kind != Primitive.Kind.COMPOSITE && kind != Primitive.Kind.CONTENT
                && kind != Primitive.Kind.STATE) {
            return shaped;
        }
        PartLedger.put(id, chosen);
        Map<ElementVariantKey, Integer> counts = new TreeMap<>();
        for (ResourceLocation part : chosen) {
            for (ElementCount count : compositionOf(part, resolved)) {
                counts.merge(ElementVariantKey.of(count), count.count(), Math::addExact);
            }
        }
        if (counts.isEmpty()) {
            return shaped;
        }
        return reduceVariants(counts);
    }

    public static List<ElementCount> reduceCounts(Map<Integer, Integer> counts) {
        return reduce(counts);
    }

    private static List<ElementCount> reduce(Map<Integer, Integer> counts) {
        return reduceVariants(mainVariants(counts));
    }

    private static Map<ElementVariantKey, Integer> mainVariants(Map<Integer, Integer> counts) {
        Map<ElementVariantKey, Integer> keyed = new TreeMap<>();
        counts.forEach((index, count) -> keyed.put(new ElementVariantKey(index, ElementCount.MAIN_VARIANT), count));
        return keyed;
    }

    public static List<ElementCount> reduceVariants(Map<ElementVariantKey, Integer> counts) {
        int common = 0;
        for (int value : counts.values()) {
            common = gcd(common, value);
        }
        List<ElementCount> result = new ArrayList<>();
        for (Map.Entry<ElementVariantKey, Integer> entry : counts.entrySet()) {
            int count = common > 1 ? entry.getValue() / common : entry.getValue();
            if (count > 0) {
                result.add(entry.getKey().withCount(count));
            }
        }
        return List.copyOf(result);
    }

    private static int gcd(int left, int right) {
        int a = Math.abs(left);
        int b = Math.abs(right);
        while (b != 0) {
            int next = a % b;
            a = b;
            b = next;
        }
        return a;
    }

    private static Map<Integer, Double> mixture(ElementTable table, ResourceLocation output,
            RecipeGraph.Edge edge,
            Map<ResourceLocation, List<ElementCount>> resolved) {
        List<Map<Integer, Double>> fractions = new ArrayList<>();
        List<Double> weights = new ArrayList<>();
        List<List<ResourceLocation>> candidateSets = new ArrayList<>();
        for (RecipeGraph.Slot slot : edge.slots()) {
            Map<Integer, Double> slotFractions = new TreeMap<>();
            int seen = 0;
            double weight = 0.0;
            for (ResourceLocation candidate : slot.candidates()) {
                List<ElementCount> composition = compositionOf(candidate, resolved);
                if (composition.isEmpty()) {
                    continue;
                }
                int atoms = atoms(composition);
                if (atoms <= 0) {
                    continue;
                }
                double candidateWeight = weightOf(table, candidate, composition);
                for (ElementCount count : composition) {
                    slotFractions.merge(count.elementIndex(), candidateWeight * count.count() / atoms, Double::sum);
                }
                weight += candidateWeight;
                seen++;
            }
            if (seen == 0) {
                continue;
            }
            Map<Integer, Double> averaged = new TreeMap<>();
            for (Map.Entry<Integer, Double> entry : slotFractions.entrySet()) {
                averaged.put(entry.getKey(), entry.getValue() / seen);
            }
            fractions.add(averaged);
            weights.add(weight / seen);
            candidateSets.add(slot.candidates());
        }
        if (fractions.isEmpty()) {
            return Map.of();
        }
        double total = 0.0;
        for (double weight : weights) {
            total += weight;
        }
        String kind = kindOf(output);
        int dominant = 0;
        for (int i = 1; i < weights.size(); i++) {
            if (weights.get(i) > weights.get(dominant)) {
                dominant = i;
            }
        }
        boolean variant = false;
        if (kind != null) {
            for (ResourceLocation candidate : candidateSets.get(dominant)) {
                if (kind.equals(kindOf(candidate))) {
                    variant = true;
                    break;
                }
            }
        }
        Map<Integer, Double> mixture = new TreeMap<>();
        boolean[] keep = new boolean[fractions.size()];
        int kept = 0;
        for (int i = 0; i < fractions.size(); i++) {
            keep[i] = !(variant && fractions.size() > 1 && weights.get(i) < 0.2 * total);
            if (keep[i]) {
                kept++;
            }
        }
        if (kept == 0) {
            Arrays.fill(keep, true);
        }
        for (int i = 0; i < fractions.size(); i++) {
            if (!keep[i]) {
                continue;
            }
            for (Map.Entry<Integer, Double> entry : fractions.get(i).entrySet()) {
                mixture.merge(entry.getKey(), entry.getValue(), Double::sum);
            }
        }
        return mixture;
    }

    private static List<ElementCount> uniformKind(RecipeGraph.Edge edge,
            Map<ResourceLocation, List<ElementCount>> resolved) {
        if (edge == null) {
            return List.of();
        }
        String kind = null;
        ResourceLocation source = null;
        for (RecipeGraph.Slot slot : edge.slots()) {
            ResourceLocation pick = null;
            for (ResourceLocation candidate : slot.candidates()) {
                if (!compositionOf(candidate, resolved).isEmpty()) {
                    pick = candidate;
                    break;
                }
            }
            if (pick == null) {
                return List.of();
            }
            String candidateKind = kindOf(pick);
            if (candidateKind == null) {
                return List.of();
            }
            if (kind == null) {
                kind = candidateKind;
                source = pick;
            } else if (!kind.equals(candidateKind)) {
                return List.of();
            }
        }
        if (source == null) {
            return List.of();
        }
        return compositionOf(source, resolved);
    }

    private static List<ElementCount> modifiedForm(RecipeGraph.Edge edge,
            Map<ResourceLocation, List<ElementCount>> resolved,
            ResourceLocation output) {
        if (edge == null || edge.slots().size() < 2) {
            return List.of();
        }
        String kind = kindOf(output);
        if (kind == null) {
            return List.of();
        }
        int matches = 0;
        List<ElementCount> source = List.of();
        for (RecipeGraph.Slot slot : edge.slots()) {
            for (ResourceLocation candidate : slot.candidates()) {
                if (compositionOf(candidate, resolved).isEmpty()) {
                    continue;
                }
                if (kind.equals(kindOf(candidate))) {
                    matches++;
                    source = compositionOf(candidate, resolved);
                }
                break;
            }
        }
        return matches == 1 ? source : List.of();
    }

    private static boolean reshape(List<ElementCount> base, Map<Integer, Double> mixture) {
        if (base.isEmpty() || mixture.isEmpty()) {
            return false;
        }
        for (Map.Entry<Integer, Double> entry : mixture.entrySet()) {
            if (entry.getValue() <= 0.0) {
                continue;
            }
            boolean known = false;
            for (ElementCount count : base) {
                if (count.elementIndex() == entry.getKey()) {
                    known = true;
                    break;
                }
            }
            if (!known) {
                return true;
            }
        }
        return false;
    }

    private static int distinctKinds(RecipeGraph.Edge edge,
            Map<ResourceLocation, List<ElementCount>> resolved) {
        if (edge == null) {
            return 0;
        }
        Set<String> kinds = new HashSet<>();
        for (RecipeGraph.Slot slot : edge.slots()) {
            for (ResourceLocation candidate : slot.candidates()) {
                if (compositionOf(candidate, resolved).isEmpty()) {
                    continue;
                }
                String kind = kindOf(candidate);
                kinds.add(kind == null ? candidate.toString() : kind);
                break;
            }
        }
        return kinds.size();
    }

    private static double edgeMass(ElementTable table, RecipeGraph.Edge edge,
            Map<ResourceLocation, List<ElementCount>> resolved) {
        double total = 0.0;
        for (RecipeGraph.Slot slot : edge.slots()) {
            double best = 0.0;
            for (ResourceLocation candidate : slot.candidates()) {
                List<ElementCount> composition = compositionOf(candidate, resolved);
                if (composition.isEmpty()) {
                    continue;
                }
                best = Math.max(best, weightOf(table, candidate, composition));
            }
            total += best;
        }
        return total;
    }

    private static boolean selfReferential(RecipeGraph.Edge edge, ResourceLocation id) {
        for (RecipeGraph.Slot slot : edge.slots()) {
            if (slot.candidates().contains(id)) {
                return true;
            }
        }
        return false;
    }

    private static boolean internalEdge(RecipeGraph.Edge edge,
            List<ResourceLocation> component) {
        for (RecipeGraph.Slot slot : edge.slots()) {
            for (ResourceLocation candidate : slot.candidates()) {
                if (component.contains(SubstanceGroups.canonical(candidate))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static String kindOf(ResourceLocation id) {
        try {
            return MaterialIdentity.of(id);
        } catch (RuntimeException | LinkageError ignored) {
            return null;
        }
    }

    private static double weightOf(ElementTable table, ResourceLocation id, List<ElementCount> composition) {
        double unit = CompositionSolver.molarMass(table, composition);
        double volume = 1.0;
        double factor = 1.0;
        try {
            volume = Math.max(0.01, VolumeModel.volumeOf(id));
        } catch (RuntimeException ignored) {
        }
        try {
            factor = Math.max(0.01, MassFactorHolder.factorOf(id));
        } catch (RuntimeException ignored) {
        }
        return Math.max(0.01, unit * volume * factor);
    }

    private static List<ElementCount> compositionOf(ResourceLocation id,
            Map<ResourceLocation, List<ElementCount>> resolved) {
        ResourceLocation canonical = SubstanceGroups.canonical(id);
        List<ElementCount> composition = resolved.get(canonical);
        if (composition == null) {
            composition = composition(canonical);
        }
        return composition == null ? List.of() : composition;
    }

    private static List<ElementCount> composition(ResourceLocation id) {
        List<ElementCount> composition = CompositionStore.get(id);
        if (composition.isEmpty() && !BindingSolver.ignored(id)) {
            BindingSolver.resolve(id);
            composition = CompositionStore.get(id);
        }
        return composition;
    }

    private static boolean contains(List<ElementCount> composition, int element) {
        for (ElementCount count : composition) {
            if (count.elementIndex() == element) {
                return true;
            }
        }
        return false;
    }

    private static double coverage(List<ElementCount> base, Map<Integer, Double> mixture) {
        double total = 0.0;
        double covered = 0.0;
        for (ElementCount count : base) {
            total += count.count();
            if (mixture.getOrDefault(count.elementIndex(), 0.0) > 0.0) {
                covered += count.count();
            }
        }
        return total <= 0.0 ? 0.0 : covered / total;
    }

    private static boolean unitCycle(List<ResourceLocation> component) {
        if (component.size() < 2) {
            return false;
        }
        for (ResourceLocation id : component) {
            boolean internal = false;
            for (RecipeGraph.Edge edge : RecipeGraph.primaryEdges(id)) {
                if (!internalEdge(edge, component)) {
                    continue;
                }
                RecipeGraph.Slot first = edge.slots().getFirst();
                if (first.candidates().size() != 1 || !edge.slots().stream().allMatch(first::equals)) {
                    return false;
                }
                internal = true;
            }
            if (!internal) {
                return false;
            }
        }
        return true;
    }

    private static List<ResourceLocation> neighbours(ResourceLocation id, Set<ResourceLocation> nodes) {
        LinkedHashSet<ResourceLocation> result = new LinkedHashSet<>();
        List<RecipeGraph.Edge> edges = RecipeGraph.primaryEdges(id);
        if (edges.isEmpty()) {
            edges = RecipeGraph.edgesOf(id);
        }
        for (RecipeGraph.Edge edge : edges) {
            for (RecipeGraph.Slot slot : edge.slots()) {
                for (ResourceLocation candidate : slot.candidates()) {
                    ResourceLocation source = SubstanceGroups.canonical(candidate);
                    if (nodes.contains(source) && !source.equals(id)) {
                        result.add(source);
                    }
                }
            }
        }
        return List.copyOf(result);
    }

    public static List<List<ResourceLocation>> components(Map<ResourceLocation, List<ResourceLocation>> adjacency) {
        Map<ResourceLocation, Integer> index = new HashMap<>();
        Map<ResourceLocation, Integer> low = new HashMap<>();
        Deque<ResourceLocation> stack = new ArrayDeque<>();
        Set<ResourceLocation> onStack = new HashSet<>();
        List<List<ResourceLocation>> result = new ArrayList<>();
        int[] counter = { 0 };
        for (ResourceLocation node : adjacency.keySet()) {
            if (!index.containsKey(node)) {
                visit(node, adjacency, index, low, stack, onStack, result, counter);
            }
        }
        return result;
    }

    private static void visit(ResourceLocation node, Map<ResourceLocation, List<ResourceLocation>> adjacency,
            Map<ResourceLocation, Integer> index, Map<ResourceLocation, Integer> low,
            Deque<ResourceLocation> stack, Set<ResourceLocation> onStack,
            List<List<ResourceLocation>> result, int[] counter) {
        index.put(node, counter[0]);
        low.put(node, counter[0]);
        counter[0]++;
        stack.push(node);
        onStack.add(node);
        for (ResourceLocation next : adjacency.getOrDefault(node, List.of())) {
            if (!index.containsKey(next)) {
                visit(next, adjacency, index, low, stack, onStack, result, counter);
                low.put(node, Math.min(low.get(node), low.get(next)));
            } else if (onStack.contains(next)) {
                low.put(node, Math.min(low.get(node), index.get(next)));
            }
        }
        if (low.get(node).equals(index.get(node))) {
            List<ResourceLocation> component = new ArrayList<>();
            ResourceLocation top;
            do {
                top = stack.pop();
                onStack.remove(top);
                component.add(top);
            } while (!top.equals(node));
            result.add(component);
        }
    }

    private static List<List<Integer>> clusters(List<List<ElementCount>> values) {
        List<List<Integer>> result = new ArrayList<>();
        boolean[] used = new boolean[values.size()];
        for (int i = 0; i < values.size(); i++) {
            if (used[i]) {
                continue;
            }
            List<Integer> cluster = new ArrayList<>();
            cluster.add(i);
            used[i] = true;
            for (int j = i + 1; j < values.size(); j++) {
                if (used[j]) {
                    continue;
                }
                if (CompositionSolver.compositionDistance(values.get(i), values.get(j)) <= 0.25) {
                    cluster.add(j);
                    used[j] = true;
                }
            }
            result.add(cluster);
        }
        return result;
    }

    private static List<ElementCount> pool(Collection<List<ElementCount>> values) {
        Map<Integer, Double> fractions = new TreeMap<>();
        int budget = 0;
        for (List<ElementCount> value : values) {
            int atoms = atoms(value);
            if (atoms <= 0) {
                continue;
            }
            budget = Math.max(budget, atoms);
            for (ElementCount count : value) {
                fractions.merge(count.elementIndex(), (double) count.count() / atoms, Double::sum);
            }
        }
        if (fractions.isEmpty()) {
            return List.of();
        }
        double total = 0.0;
        for (double value : fractions.values()) {
            total += value;
        }
        budget = Math.max(minAtoms(), Math.min(maxAtoms(), budget));
        Map<Integer, Integer> counts = new TreeMap<>();
        for (Map.Entry<Integer, Double> entry : fractions.entrySet()) {
            counts.put(entry.getKey(), Math.max(1, (int) Math.round(budget * entry.getValue() / total)));
        }
        return normalise(counts);
    }

    public static List<ElementCount> normalise(Map<Integer, Integer> counts) {
        return normalise(counts, maxAtoms());
    }

    private static int maxAtoms() {
        return Coefficients.count("atoms_max", null, MAX_ATOMS);
    }

    private static int minAtoms() {
        return Coefficients.count("atoms_min", null, 2);
    }

    static List<ElementCount> normalise(Map<Integer, Integer> counts, int limit) {
        return normaliseVariants(mainVariants(counts), limit);
    }

    public static List<ElementCount> normalise(List<ElementCount> atoms) {
        Map<ElementVariantKey, Integer> counts = new TreeMap<>();
        for (ElementCount atom : atoms) {
            counts.merge(ElementVariantKey.of(atom), atom.count(), Math::addExact);
        }
        return normaliseVariants(counts, maxAtoms());
    }

    private static List<ElementCount> normaliseVariants(Map<ElementVariantKey, Integer> counts, int limit) {
        if (counts.isEmpty()) {
            return List.of();
        }
        limit = Math.max(limit, counts.size());
        Map<ElementVariantKey, Integer> scaled = new TreeMap<>(counts);
        long sum = 0;
        for (int value : scaled.values()) {
            sum += value;
        }
        if (sum > limit) {
            double factor = (double) limit / sum;
            for (Map.Entry<ElementVariantKey, Integer> entry : scaled.entrySet()) {
                entry.setValue(Math.max(1, (int) Math.round(entry.getValue() * factor)));
            }
            sum = 0;
            for (int value : scaled.values()) {
                sum += value;
            }
            while (sum > limit) {
                ElementVariantKey target = null;
                for (Map.Entry<ElementVariantKey, Integer> entry : scaled.entrySet()) {
                    if (entry.getValue() > 1 && (target == null || entry.getValue() > scaled.get(target))) {
                        target = entry.getKey();
                    }
                }
                if (target == null) {
                    break;
                }
                scaled.put(target, scaled.get(target) - 1);
                sum--;
            }
        }
        List<ElementCount> result = new ArrayList<>();
        for (Map.Entry<ElementVariantKey, Integer> entry : scaled.entrySet()) {
            if (entry.getValue() <= 0) {
                continue;
            }
            result.add(entry.getKey().withCount(entry.getValue()));
        }
        return List.copyOf(result);
    }

    private static int atoms(List<ElementCount> composition) {
        int total = 0;
        for (ElementCount count : composition) {
            total += count.count();
        }
        return total;
    }

    private static String formula(ElementTable table, List<ElementCount> composition) {
        return CompositionSolver.formula(table, composition);
    }

    public static int phaseClashes(ElementTable table) {
        int clashes = 0;
        for (ResourceLocation id : RecipeGraph.edges().keySet()) {
            List<ElementCount> composition = CompositionSolver.forced(id);
            if (composition == null || composition.isEmpty()) {
                continue;
            }
            Phase observed = BindingSolver.observedPhase(id);
            if (observed != null && CompositionSolver.phaseOf(table, composition) != observed) {
                clashes++;
            }
        }
        return clashes;
    }

    public record Report(int outputs, int derived, int repaired, int rebuilt, int droppedAtoms,
            int unresolved, int cyclic, int pooled, int distinct,
            List<String> samples, List<String> unresolvedSamples) {
    }

    private static final class Tally {
        private int repaired;
        private int rebuilt;
        private int dropped;
    }
}
