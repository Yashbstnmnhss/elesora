package com.agsl.elesora.binding.query;

import com.agsl.elesora.binding.BindingIdentity;
import com.agsl.elesora.binding.PartLedger;
import com.agsl.elesora.binding.RootHolder;
import com.agsl.elesora.binding.view.ArtifactView;
import com.agsl.elesora.binding.view.ContainerView;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;

public final class BindingView {
    public static final BindingView EMPTY = new BindingView(Long.MIN_VALUE, Map.of(), Map.of(), Map.of());

    private final long version;
    private final Map<ResourceLocation, BindingIdentity> identities;
    private final Map<ResourceLocation, List<ResourceLocation>> parts;
    private final Map<ResourceLocation, ResourceLocation> sources;

    private BindingView(long version,
            Map<ResourceLocation, BindingIdentity> identities,
            Map<ResourceLocation, List<ResourceLocation>> parts,
            Map<ResourceLocation, ResourceLocation> sources) {
        this.version = version;
        this.identities = immutableValues(identities);
        this.parts = immutableLists(parts);
        this.sources = immutableValues(sources);
    }

    public static BindingView capture(long version) {
        return new BindingView(
                version, CompositionStore.allIdentities(),
                PartLedger.slotsAll(), RootHolder.all());
    }

    public static BindingView capture() {
        return capture(CompositionStore.revision());
    }

    public Optional<BindingIdentity> bindingIdentity(ResourceLocation target) {
        return target == null ? Optional.empty()
                : Optional.ofNullable(identities.get(target));
    }

    public Optional<List<ElementCount>> identity(ResourceLocation target) {
        return bindingIdentity(target)
                .map(id -> id.species().counts());
    }

    public Map<ResourceLocation, BindingIdentity> allBindingIdentities() {
        return identities;
    }

    public Map<ResourceLocation, List<ElementCount>> allIdentities() {
        var result = new TreeMap<ResourceLocation, List<ElementCount>>();
        identities.forEach((id, identity) -> result.put(id, identity.species().counts()));
        return Collections.unmodifiableMap(result);
    }

    public static BindingView of(long version,
            Map<ResourceLocation, List<ElementCount>> identities,
            Map<ResourceLocation, List<ResourceLocation>> parts,
            Map<ResourceLocation, ResourceLocation> sources) {
        if (identities == null && parts == null && sources == null) {
            return EMPTY;
        }
        var full = new TreeMap<ResourceLocation, BindingIdentity>();

        if (identities != null) {
            identities.forEach((id, counts) -> {
                if (id != null && counts != null && !counts.isEmpty()) {
                    full.put(id, new BindingIdentity(
                            new SpeciesIdentity(counts, Optional.empty())));
                }
            });
        }

        return new BindingView(version, full, parts, sources);
    }

    public static Set<Integer> partsElements(ResourceLocation id) {
        Set<Integer> elements = new HashSet<>();
        List<ResourceLocation> parts = PartLedger.partsOf(id);
        for (ResourceLocation part : parts) {
            for (ElementCount count : CompositionStore.get(part)) {
                elements.add(count.elementIndex());
            }
        }
        return elements;
    }

    public static List<String> partsOf(ResourceLocation id,
            Function<ResourceLocation, String> formulaOf) {
        ContainerView.Content content = ContainerView.of(id);
        if (content.present()) {
            String formula = formulaOf.apply(content.shellId());
            return List.of(content.shell() + " " + formula, "content " + content.content());
        }
        List<ResourceLocation> chosen = PartLedger.partsOf(id);
        if (chosen.size() < 2) {
            return List.of();
        }
        boolean tool = ArtifactView.isArtifact(id)
                && chosen.stream().noneMatch(ArtifactView::isArtifact);
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < chosen.size(); i++) {
            ResourceLocation candidate = chosen.get(i);
            String formula = formulaOf.apply(candidate);
            if (formula.isEmpty()) {
                continue;
            }
            String label = tool ? (i == 0 ? "head" : i == chosen.size() - 1 ? "handle" : "binding")
                    : candidate.toString().length() + formula.length() + 1 <= 96
                            ? candidate.toString()
                            : candidate.getPath();
            parts.add(label + " " + formula);
        }
        return List.copyOf(parts);
    }

    public long version() {
        return version;
    }

    public boolean matches(long candidate) {
        return version == candidate;
    }

    public Optional<List<ResourceLocation>> parts(ResourceLocation target) {
        return Optional.ofNullable(parts.get(target));
    }

    public Optional<ResourceLocation> source(ResourceLocation target) {
        return Optional.ofNullable(sources.get(target));
    }

    public boolean known(ResourceLocation target) {
        return target != null && (identities.containsKey(target)
                || parts.containsKey(target) || sources.containsKey(target));
    }

    public Map<ResourceLocation, List<ResourceLocation>> allParts() {
        return parts;
    }

    public Map<ResourceLocation, ResourceLocation> allSources() {
        return sources;
    }

    public int size() {
        return identities.size();
    }

    public int partCount() {
        return parts.size();
    }

    public int sourceCount() {
        return sources.size();
    }

    private static <T> Map<ResourceLocation, List<T>> immutableLists(
            Map<ResourceLocation, List<T>> source) {
        if (source == null || source.isEmpty()) {
            return Map.of();
        }
        Map<ResourceLocation, List<T>> copy = new TreeMap<>();
        for (Map.Entry<ResourceLocation, List<T>> entry : source.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null || entry.getValue().isEmpty()) {
                continue;
            }
            copy.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        return Collections.unmodifiableMap(copy);
    }

    private static <T> Map<ResourceLocation, T> immutableValues(
            Map<ResourceLocation, T> source) {
        if (source == null || source.isEmpty()) {
            return Map.of();
        }
        Map<ResourceLocation, T> copy = new TreeMap<>();
        for (Map.Entry<ResourceLocation, T> entry : source.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) {
                continue;
            }
            copy.put(entry.getKey(), entry.getValue());
        }
        return Collections.unmodifiableMap(copy);
    }
}
