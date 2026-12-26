package com.agsl.elesora.binding.query;

import com.agsl.elesora.binding.BindingIdentity;
import com.agsl.elesora.binding.BundleComponentStore;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.compound.SpeciesIdentity;

import net.minecraft.resources.ResourceLocation;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

public final class CompositionStore {
    private static final Map<ResourceLocation, BindingIdentity> COMPOSITIONS = new ConcurrentHashMap<>();
    private static final AtomicLong REVISION = new AtomicLong();

    private CompositionStore() {
    }

    public static void put(ResourceLocation id,
            List<ElementCount> composition) {
        if (id == null || composition == null || composition.isEmpty()) {
            return;
        }

        var species = new SpeciesIdentity(
                composition, Optional.empty());

        COMPOSITIONS.compute(id, (key, previous) -> {
            if (previous == null) {
                return new BindingIdentity(species);
            }

            var nextSpecies = previous.species().counts()
                    .equals(species.counts())
                            ? previous.species()
                            : species;

            return new BindingIdentity(
                    nextSpecies, previous.traits());
        });

        REVISION.incrementAndGet();
    }

    public static void putIdentity(ResourceLocation id,
            BindingIdentity identity) {
        if (id == null || identity == null
                || identity.species().counts().isEmpty()) {
            return;
        }

        COMPOSITIONS.put(id, identity);
        REVISION.incrementAndGet();
    }

    public static Optional<BindingIdentity> identityOf(
            ResourceLocation id) {
        return id == null ? Optional.empty()
                : Optional.ofNullable(COMPOSITIONS.get(id));
    }

    public static Map<ResourceLocation, BindingIdentity> allIdentities() {
        return Collections.unmodifiableMap(
                new TreeMap<>(COMPOSITIONS));
    }

    public static long revision() {
        return REVISION.get();
    }

    public static List<ElementCount> get(ResourceLocation id) {
        return identityOf(id)
                .map(value -> value.species().counts())
                .orElse(List.of());
    }

    public static Map<ResourceLocation, List<ElementCount>> all() {
        var result = new TreeMap<ResourceLocation, List<ElementCount>>();

        COMPOSITIONS.forEach((id, identity) -> result.put(id, identity.species().counts()));

        return Collections.unmodifiableMap(result);
    }

    public static void clear() {
        COMPOSITIONS.clear();
        BundleComponentStore.clear();
        REVISION.incrementAndGet();
    }
}
