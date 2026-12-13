package com.agsl.elesora.binding.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;

import com.agsl.elesora.binding.CompositionSolver;
import com.agsl.elesora.binding.PartLedger;
import com.agsl.elesora.binding.query.CompositionStore;
import com.agsl.elesora.substance.compound.ElementCount;

public final class Domains {
    public record Report(int domains, int members) {
    }

    private static volatile java.util.Set<ResourceLocation> exactMembers = java.util.Set.of();
    private static volatile java.util.Set<ResourceLocation> formMembers = java.util.Set.of();
    private static volatile java.util.Map<ResourceLocation, Double> resistances = java.util.Map.of();

    public static boolean isExactMember(ResourceLocation id) {
        return !exactMembers.contains(id);
    }

    public static boolean isFormMember(ResourceLocation id) {
        return formMembers.contains(id);
    }

    public static double resistanceOf(ResourceLocation id) {
        return resistances.getOrDefault(id, 0.0);
    }

    private Domains() {
    }

    public static Report apply() {
        int domains = 0;
        int applied = 0;
        java.util.Set<ResourceLocation> members = new java.util.LinkedHashSet<>();
        java.util.Set<ResourceLocation> form = new java.util.LinkedHashSet<>();
        for (DomainSpec spec : DomainHolder.all()) {
            if ("form".equalsIgnoreCase(spec.relation())
                    || "view".equalsIgnoreCase(spec.relation())) {
                domains++;
                boolean isForm = "form".equalsIgnoreCase(spec.relation());
                java.util.Map<ResourceLocation, Double> next =
                        new java.util.LinkedHashMap<>(resistances);
                java.util.List<ResourceLocation> extraParts = resolve(spec.parts());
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
                        java.util.List<ResourceLocation> parts = new java.util.ArrayList<>();
                        parts.add(spec.base());
                        parts.addAll(extraParts);
                        PartLedger.put(member, parts);
                        java.util.List<com.agsl.elesora.substance.compound.ElementCount> merged =
                                CompositionStore.get(spec.base());
                        for (ResourceLocation part : extraParts) {
                            merged = com.agsl.elesora.binding.compile.BindingSolver.merge(
                                    merged, CompositionStore.get(part));
                        }
                        if (merged != null && !merged.isEmpty()) {
                            CompositionSolver.force(member, merged);
                            CompositionStore.put(member, merged);
                        }
                    }
                }
                resistances = java.util.Collections.unmodifiableMap(next);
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
            if (base.isEmpty()) {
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
                List<ResourceLocation> finishParts = resolve(spec.parts());
                List<ElementCount> mergedBase = base;
                for (ResourceLocation part : finishParts) {
                    mergedBase = com.agsl.elesora.binding.compile.BindingSolver.merge(
                            mergedBase, CompositionStore.get(part));
                }
                if (!finishParts.isEmpty()) {
                    List<ResourceLocation> recorded = new ArrayList<>();
                    recorded.add(spec.base());
                    recorded.addAll(finishParts);
                    PartLedger.put(member, recorded);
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
                PartLedger.remove(member);
                members.add(member);
                applied++;
            }
        }
        exactMembers = java.util.Collections.unmodifiableSet(members);
        formMembers = java.util.Collections.unmodifiableSet(form);
        return new Report(domains, applied);
    }

    public static List<ElementCount> trace(List<ElementCount> base, List<ElementCount> current) {
        java.util.Set<Integer> baseElements = new java.util.HashSet<>();
        for (ElementCount count : base) {
            baseElements.add(count.elementIndex());
        }
        Integer marker = null;
        for (ElementCount count : current) {
            if (!baseElements.contains(count.elementIndex())) {
                marker = count.elementIndex();
                break;
            }
        }
        if (marker == null && !current.isEmpty()) {
            marker = current.getFirst().elementIndex();
        }
        Map<Integer, Integer> counts = new java.util.TreeMap<>();
        for (ElementCount count : base) {
            counts.merge(count.elementIndex(), count.count(), Integer::sum);
        }
        if (marker != null) {
            counts.merge(marker, 1, Integer::sum);
        }
        List<ElementCount> result = new java.util.ArrayList<>();
        for (Map.Entry<Integer, Integer> entry : counts.entrySet()) {
            result.add(new ElementCount(entry.getKey(), entry.getValue()));
        }
        return List.copyOf(result);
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
                String regex = java.util.regex.Pattern.quote(selector)
                        .replace("*", "\\E.*\\Q");
                java.util.regex.Pattern pattern = java.util.regex.Pattern.compile(regex);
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
}
