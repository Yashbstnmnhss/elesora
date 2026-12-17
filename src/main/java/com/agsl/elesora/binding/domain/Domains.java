package com.agsl.elesora.binding.domain;

import com.agsl.elesora.binding.CompositionSolver;
import com.agsl.elesora.binding.PartLedger;
import com.agsl.elesora.binding.compile.BindingSolver;
import com.agsl.elesora.binding.query.CompositionStore;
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
    private static volatile Map<ResourceLocation, ResourceLocation> exactBases = Map.of();
    private static volatile Set<ResourceLocation> exactMembers = Set.of();
    private static volatile Set<ResourceLocation> formMembers = Set.of();
    private static volatile Map<ResourceLocation, Double> resistances = Map.of();

    private Domains() {
    }

    public static ResourceLocation exactBase(ResourceLocation id) {
        return exactBases.get(id);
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

    public static List<ResourceLocation> assemblySlots(ResourceLocation id) {
        return assemblies.getOrDefault(id, List.of());
    }

    public static Report apply() {
        Map<ResourceLocation, List<ResourceLocation>> explicit = new LinkedHashMap<>();
        Map<ResourceLocation, ResourceLocation> bases = new LinkedHashMap<>();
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
                        List<ResourceLocation> parts = new ArrayList<>();
                        parts.add(spec.base());
                        parts.addAll(extraParts);
                        PartLedger.put(member, parts);
                        explicit.put(member, List.copyOf(parts));
                        List<ElementCount> merged =
                                CompositionStore.get(spec.base());
                        for (ResourceLocation part : extraParts) {
                            merged = BindingSolver.merge(
                                    merged, CompositionStore.get(part));
                        }
                        if (merged != null && !merged.isEmpty()) {
                            CompositionSolver.force(member, merged);
                            CompositionStore.put(member, merged);
                        }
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
                List<ElementCount> mergedBase = base;
                for (ResourceLocation part : finishParts) {
                    mergedBase = BindingSolver.merge(
                            mergedBase, CompositionStore.get(part));
                }
                if (!finishParts.isEmpty()) {
                    List<ResourceLocation> recorded = new ArrayList<>();
                    recorded.add(spec.base());
                    recorded.addAll(finishParts);
                    PartLedger.put(member, recorded);
                    explicit.put(member, List.copyOf(recorded));
                } else {
                    PartLedger.remove(member);
                    explicit.remove(member);
                }
                bases.remove(member);
                if ("exact".equalsIgnoreCase(spec.relation()) && finishParts.isEmpty()) {
                    bases.put(member, spec.base());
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
                members.add(member);
                applied++;
            }
        }
        assemblies = Map.copyOf(explicit);
        exactBases = Map.copyOf(bases);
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
