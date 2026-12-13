package com.agsl.elesora.binding;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

public final class SubstanceGroups {
    private static volatile BindingRules cached;
    private static volatile Map<ResourceLocation, ResourceLocation> physical = Map.of();
    private static volatile Map<ResourceLocation, ResourceLocation> chemical = Map.of();
    private static volatile Map<ResourceLocation, List<ResourceLocation>> physicalMembers = Map.of();
    private static volatile Set<ResourceLocation> declared = Set.of();

    private SubstanceGroups() {
    }

    private static void ensure() {
        BindingRules rules = BindingRulesHolder.get();
        if (rules == cached) {
            return;
        }
        synchronized (SubstanceGroups.class) {
            if (rules == cached) {
                return;
            }
            Map<ResourceLocation, ResourceLocation> physicalMap = new LinkedHashMap<>();
            Map<ResourceLocation, ResourceLocation> chemicalMap = new LinkedHashMap<>();
            Map<ResourceLocation, List<ResourceLocation>> membersMap = new LinkedHashMap<>();
            Set<ResourceLocation> declaredSet = new LinkedHashSet<>();
            for (VariantSpec spec : rules.variants()) {
                List<ResourceLocation> resolved = resolve(spec.members());
        if (spec.when() != null) {
            resolved = resolved.stream().filter(spec::allows).toList();
        }
                declaredSet.addAll(resolved);
                if (spec.physical()) {
                    List<ResourceLocation> combined = new ArrayList<>(
                            membersMap.getOrDefault(spec.base(), List.of()));
                    for (ResourceLocation id : resolved) {
                        physicalMap.put(id, spec.base());
                        if (!combined.contains(id)) {
                            combined.add(id);
                        }
                    }
                    membersMap.put(spec.base(), List.copyOf(combined));
                } else {
                    for (ResourceLocation id : resolved) {
                        chemicalMap.put(id, spec.base());
                    }
                }
            }
            physical = Collections.unmodifiableMap(physicalMap);
            chemical = Collections.unmodifiableMap(chemicalMap);
            physicalMembers = Collections.unmodifiableMap(membersMap);
            declared = Collections.unmodifiableSet(declaredSet);
            cached = rules;
        }
    }

    private static List<ResourceLocation> resolve(List<String> members) {
        List<ResourceLocation> result = new ArrayList<>();
        for (String member : members) {
            if (member.startsWith("#")) {
                ResourceLocation tagId = ResourceLocation.tryParse(member.substring(1));
                if (tagId == null) {
                    continue;
                }
                TagKey<Item> key = TagKey.create(Registries.ITEM, tagId);
                BuiltInRegistries.ITEM.getTag(key).ifPresent(holders -> holders.forEach(holder -> {
                    ResourceLocation id = BuiltInRegistries.ITEM.getKey(holder.value());
                    result.add(id);
                }));
            } else {
                ResourceLocation id = ResourceLocation.tryParse(member);
                if (id != null) {
                    result.add(id);
                }
            }
        }
        return List.copyOf(new LinkedHashSet<>(result));
    }

    public static ResourceLocation canonical(ResourceLocation id) {
        ensure();
        return physical.getOrDefault(id, id);
    }

    public static ResourceLocation physicalSource(ResourceLocation id) {
        ensure();
        return physical.get(id);
    }

    public static ResourceLocation chemicalBase(ResourceLocation id) {
        ensure();
        return chemical.get(id);
    }

    public static boolean declared(ResourceLocation id) {
        ensure();
        return declared.contains(id);
    }

    public static List<ResourceLocation> physicalMembersOf(ResourceLocation source) {
        ensure();
        return physicalMembers.getOrDefault(source, List.of());
    }

    public static Set<ResourceLocation> physicalSources() {
        ensure();
        return Collections.unmodifiableSet(new LinkedHashSet<>(physicalMembers.keySet()));
    }

    public static void clear() {
        cached = null;
        physical = Map.of();
        chemical = Map.of();
        physicalMembers = Map.of();
        declared = Set.of();
    }
}
