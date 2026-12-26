package com.agsl.elesora.binding.domain;

import com.agsl.elesora.Elesora;
import com.agsl.elesora.binding.BindingIdentity;
import com.agsl.elesora.binding.CompositionSolver;
import com.agsl.elesora.binding.PartLedger;
import com.agsl.elesora.binding.RecipeGraph;
import com.agsl.elesora.binding.form.FormProjection;
import com.agsl.elesora.binding.compile.BindingSolver;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.binding.trait.TraitPropagation;
import com.agsl.elesora.binding.trait.TraitSet;
import com.agsl.elesora.substance.compound.ElementCount;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

public final class Domains {
    private static volatile Map<ResourceLocation, List<ResourceLocation>> assemblies = Map.of();
    private static volatile Set<ResourceLocation> substrates = Set.of();
    private static volatile Map<ResourceLocation, TraitLink> traitLinks = Map.of();
    private static volatile Set<ResourceLocation> exactMembers = Set.of();
    private static volatile Set<ResourceLocation> formMembers = Set.of();
    private static volatile Map<ResourceLocation, Double> resistances = Map.of();

    private Domains() {
    }

    public static void clearCompiled() {
        assemblies = Map.of();
        substrates = Set.of();
        traitLinks = Map.of();
        exactMembers = Set.of();
        formMembers = Set.of();
        resistances = Map.of();
    }

    public static boolean exactBaseMembers(ResourceLocation id) {
        return id!=null && traitLinks.entrySet().stream().anyMatch(entry -> entry.getValue().exact()
                && id.equals(entry.getValue().base()) && !entry.getKey().equals(id));
    }

    public static ResourceLocation exactBase(ResourceLocation id) {
        var link = traitLinks.get(id);
        return link != null && link.exact() ? link.base() : null;
    }

    public static Set<ResourceLocation> unitExactMembers() {
        return traitLinks.entrySet().stream().filter(e -> e.getValue().preserveAssembly())
                .map(Map.Entry::getKey).collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    public static TraitLink traitLink(ResourceLocation id) {
        return traitLinks.get(id);
    }

    public record TraitLink(ResourceLocation base, Set<ResourceLocation> differences,
                            Set<ResourceLocation> required, boolean exact, boolean preserveAssembly, boolean quantityFromRecipe) {
        public TraitLink(ResourceLocation base, Set<ResourceLocation> differences, Set<ResourceLocation> required, boolean exact) {
            this(base, differences, required, exact, false, false);
        }

        public TraitLink {
            differences = Set.copyOf(differences);
            required = Set.copyOf(required);
        }
    }

    public static boolean isExactMember(ResourceLocation id) {
        return exactMembers.contains(id);
    }

    public static boolean isFormMember(ResourceLocation id) {
        return formMembers.contains(id);
    }

    public static double resistanceOf(ResourceLocation id) {
        return resistances.getOrDefault(id, 0.0);
    }

    public static boolean isSubstrate(ResourceLocation id) {
        return substrates.contains(id);
    }

    public static List<ResourceLocation> assemblySlots(ResourceLocation id) {
        return assemblies.getOrDefault(id, List.of());
    }

    static List<ResourceLocation> inferFinish(ResourceLocation output, ResourceLocation base,
                                               List<RecipeGraph.Edge> edges) {
        if (edges.size() != 1) {
            return List.of();
        }
        var edge = edges.getFirst();
        if (!output.equals(edge.output()) || edge.selfReferential() || edge.count() != 1
                || !"minecraft:crafting".equals(edge.type()) || edge.slots().size() != 2
                || edge.secondary() && !base.toString().equals(edge.witness())) {
            return List.of();
        }
        var slots = new ArrayList<>(edge.slots());
        if (!slots.remove(new RecipeGraph.Slot(List.of(base)))) {
            return List.of();
        }
        var ids = slots.getFirst().candidates();
        return ids.size() == 1 && !ids.contains(base) && !ids.contains(output) ? List.copyOf(ids) : List.of();
    }

    static ResourceLocation finishBase(ResourceLocation output, ResourceLocation declared,
                                       List<ResourceLocation> parts, List<RecipeGraph.Edge> edges) {
        Set<ResourceLocation> candidates = new LinkedHashSet<>();
        for (var edge : edges) {
            if (!output.equals(edge.output()) || edge.selfReferential()
                    || edge.count() != 1 || edge.slots().size() != parts.size() + 1) {
                continue;
            }
            List<RecipeGraph.Slot> remainder = new ArrayList<>(edge.slots());
            for (ResourceLocation part : parts) {
                if (!remainder.remove(new RecipeGraph.Slot(List.of(part)))) {
                    break;
                }
            }
            if (remainder.size() == 1) {
                var options = remainder.getFirst().candidates();
                if (options.size() != 1 || options.contains(output) || parts.contains(options.getFirst())) {
                    return null;
                }
                if (edge.secondary() && !options.getFirst().toString().equals(edge.witness())) {
                    return null;
                }
                candidates.add(options.getFirst());
            }
        }
        if (candidates.isEmpty()) {
            return declared;
        }
        return candidates.size() == 1 ? candidates.iterator().next() : null;
    }

    public static Report apply() {
        Map<ResourceLocation, List<ResourceLocation>> explicit = new LinkedHashMap<>();
        Map<ResourceLocation, TraitLink> links = new LinkedHashMap<>();
        int domains = 0;
        int applied = 0;
        Set<ResourceLocation> members = new LinkedHashSet<>();
        Set<ResourceLocation> form = new LinkedHashSet<>();
        for (DomainSpec spec : DomainHolder.all()) {
            if ("form".equalsIgnoreCase(spec.relation())
                    || "view".equalsIgnoreCase(spec.relation())) {
                domains++;
                boolean isForm = "form".equalsIgnoreCase(spec.relation());
                Map<ResourceLocation, Double> next =
                        new LinkedHashMap<>(resistances);
                List<ResourceLocation> extraParts = resolve(spec.parts());
                for (ResourceLocation member : resolve(spec.members())) {
                    if (!spec.allows(member)) {
                        continue;
                    }
                    applied++;
                    if (isForm) {
                        form.add(member);
                    }
                    if (spec.resistance() > 0.0) {
                        next.put(member, spec.resistance());
                    }
                    if (!isForm && spec.base() != null && !extraParts.isEmpty()) {
                        ResourceLocation baseId = finishBase(member, spec.base(), extraParts,
                                RecipeGraph.edgesOf(member));
                        var formId = FormProjection.of(member);
                        if (baseId == null || formId.status() != FormProjection.Status.OK
                                || !formId.equals(FormProjection.of(baseId))
                                || CompositionStore.get(baseId).isEmpty()
                                || extraParts.stream().anyMatch(id -> CompositionStore.get(id).isEmpty())) {
                            continue;
                        }
                        List<ResourceLocation> parts = new ArrayList<>();
                        parts.add(baseId);
                        parts.addAll(extraParts);
                        PartLedger.put(member, parts);
                        explicit.put(member, List.copyOf(parts));
                        List<ElementCount> merged =
                                CompositionStore.get(baseId);
                        for (ResourceLocation part : extraParts) {
                            merged = BindingSolver.merge(
                                    merged, CompositionStore.get(part));
                        }
                        if (merged != null && !merged.isEmpty()) {
                            CompositionSolver.force(member, merged);
                            CompositionStore.put(member, merged);
                            links.put(member, new TraitLink(baseId, spec.traitDifferences(), spec.requiredTraits(), false));
                        }
                    } else if (spec.base() != null && !member.equals(spec.base()) && extraParts.isEmpty()
                            && !CompositionStore.get(spec.base()).isEmpty()
                            && CompositionStore.get(spec.base()).equals(CompositionStore.get(member))) {
                        links.put(member, new TraitLink(spec.base(), spec.traitDifferences(), spec.requiredTraits(), false));
                    }
                }
                resistances = Collections.unmodifiableMap(next);
                continue;
            }
            if (!"exact".equalsIgnoreCase(spec.relation())
                    && !"finish".equalsIgnoreCase(spec.relation())
                    && !"trace".equalsIgnoreCase(spec.relation())) {
                continue;
            }
            if (spec.base() == null) {
                continue;
            }
            List<ElementCount> base = CompositionStore.get(spec.base());
            if (base.isEmpty()) {
                base = CompositionSolver.forced(spec.base());
            }
            if (base == null || base.isEmpty()) {
                continue;
            }
            domains++;
            members.add(spec.base());
            boolean trace = "trace".equalsIgnoreCase(spec.relation());
            for (ResourceLocation member : resolve(spec.members())) {
                if (!spec.allows(member)) {
                    continue;
                }
                if (member.equals(spec.base())) {
                    continue;
                }
                List<ResourceLocation> finishParts = trace ? List.of() : resolve(spec.parts());
                if ("finish".equalsIgnoreCase(spec.relation()) && spec.parts().isEmpty()) {
                    finishParts = inferFinish(member, spec.base(), RecipeGraph.edgesOf(member));
                    if (finishParts.isEmpty() || CompositionStore.get(finishParts.getFirst()).isEmpty()
                            || BuiltInRegistries.ITEM.get(spec.base()).hasCraftingRemainingItem()
                            || BuiltInRegistries.ITEM.get(finishParts.getFirst()).hasCraftingRemainingItem()) {
                        continue;
                    }
                }
                TraitSet exactTraits = null;
                if ("exact".equalsIgnoreCase(spec.relation()) && finishParts.isEmpty()) {
                    var baseTraits = CompositionStore.identityOf(spec.base())
                            .map(BindingIdentity::traits).orElse(TraitSet.EMPTY);
                    var memberTraits = CompositionStore.identityOf(member)
                            .map(BindingIdentity::traits).orElse(TraitSet.EMPTY);
                    var result = TraitPropagation.exact(baseTraits, memberTraits,
                            spec.traitDifferences(), spec.requiredTraits());
                    if (!result.issues().isEmpty()) {
                        Elesora.LOGGER.warn("Exact domain {} rejects {}: {}", spec.id(), member, result.issues());
                        continue;
                    }
                    exactTraits = result.traits();
                }
                List<ElementCount> mergedBase = base;
                for (ResourceLocation part : finishParts) {
                    mergedBase = BindingSolver.merge(
                            mergedBase, CompositionStore.get(part));
                }
                if (spec.preserveAssembly()) {
                    var slots = PartLedger.slotsOf(spec.base());
                    if (slots.size() < 2 || slots.stream().anyMatch(id -> CompositionStore.get(id).isEmpty())) {
                        continue;
                    }
                    PartLedger.put(member, slots);
                    explicit.remove(member);
                } else if (!finishParts.isEmpty()) {
                    List<ResourceLocation> recorded = new ArrayList<>();
                    recorded.add(spec.base());
                    recorded.addAll(finishParts);
                    PartLedger.put(member, recorded);
                    explicit.put(member, List.copyOf(recorded));
                } else {
                    PartLedger.remove(member);
                    explicit.remove(member);
                }
                links.remove(member);
                if ("exact".equalsIgnoreCase(spec.relation()) && finishParts.isEmpty()) {
                    links.put(member, new TraitLink(spec.base(), spec.traitDifferences(), spec.requiredTraits(), true, spec.preserveAssembly(), spec.quantityFromRecipe()));
                }
                List<ElementCount> value = List.copyOf(mergedBase);
                if (trace) {
                    List<ElementCount> current = CompositionSolver.forced(member);
                    if (current == null || current.isEmpty()) {
                        current = CompositionStore.get(member);
                    }
                    value = trace(base, current);
                }
                CompositionSolver.force(member, value);
                CompositionStore.put(member, value);
                if (exactTraits != null) {
                    var identity = CompositionStore.identityOf(member).orElseThrow();
                    if (!identity.traits().equals(exactTraits)) {
                        CompositionStore.putIdentity(member, new BindingIdentity(identity.species(), exactTraits));
                    }
                }
                members.add(member);
                applied++;
            }
        }
        Set<ResourceLocation> supported = new LinkedHashSet<>();
        for (var parts : explicit.values()) {
            if (parts.size() == 2) {
                supported.add(parts.getFirst());
            }
        }
        substrates = Set.copyOf(supported);
        assemblies = Map.copyOf(explicit);
        traitLinks = Map.copyOf(links);
        exactMembers = Collections.unmodifiableSet(members);
        formMembers = Collections.unmodifiableSet(form);
        return new Report(domains, applied);
    }

    public static List<ElementCount> trace(List<ElementCount> base, List<ElementCount> current) {
        Set<Integer> baseElements = new HashSet<>();
        for (ElementCount count : base) {
            baseElements.add(count.elementIndex());
        }
        ElementCount marker = null;
        for (ElementCount count : current) {
            if (!baseElements.contains(count.elementIndex())) {
                marker = count;
                break;
            }
        }
        if (marker == null && !current.isEmpty()) {
            marker = current.getFirst();
        }
        return BindingSolver.merge(base, marker == null ? List.of()
                : List.of(new ElementCount(marker.elementIndex(), marker.variantId(), 1)));
    }

    private static List<ResourceLocation> resolve(List<String> selectors) {
        List<ResourceLocation> result = new ArrayList<>();
        for (String selector : selectors) {
            if (selector.startsWith("#block:")) {
                ResourceLocation tagId = ResourceLocation.tryParse(selector.substring(7));
                if (tagId != null) {
                    BuiltInRegistries.BLOCK.getTag(TagKey.create(Registries.BLOCK, tagId))
                            .ifPresent(holders -> holders.forEach(holder -> {
                                ResourceLocation id = BuiltInRegistries.ITEM.getKey(holder.value().asItem());
                                if (!result.contains(id)) {
                                    result.add(id);
                                }
                            }));
                }
            } else if (selector.startsWith("#")) {
                ResourceLocation tagId = ResourceLocation.tryParse(selector.substring(1));
                if (tagId == null) {
                    continue;
                }
                BuiltInRegistries.ITEM.getTag(TagKey.create(Registries.ITEM, tagId))
                        .ifPresent(holders -> holders.forEach(holder -> {
                            ResourceLocation id = BuiltInRegistries.ITEM.getKey(holder.value());
                            if (!result.contains(id)) {
                                result.add(id);
                            }
                        }));
            } else if (selector.indexOf('*') >= 0) {
                String regex = Pattern.quote(selector)
                        .replace("*", "\\E.*\\Q");
                Pattern pattern = Pattern.compile(regex);
                for (ResourceLocation id : BuiltInRegistries.ITEM.keySet()) {
                    if (pattern.matcher(id.toString()).matches() && !result.contains(id)) {
                        result.add(id);
                    }
                }
            } else {
                ResourceLocation id = ResourceLocation.tryParse(selector);
                if (id != null && !result.contains(id)) {
                    result.add(id);
                }
            }
        }
        return result;
    }

    public record Report(int domains, int members) {
    }
}
