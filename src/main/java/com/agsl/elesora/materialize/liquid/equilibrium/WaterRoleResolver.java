package com.agsl.elesora.materialize.liquid.equilibrium;

import com.agsl.elesora.binding.CompositionData;
import com.agsl.elesora.materialize.liquid.FluidRules;
import com.agsl.elesora.substance.compound.CompoundMetrics;
import com.agsl.elesora.substance.compound.ElementCount;
import com.agsl.elesora.substance.element.Element;
import com.agsl.elesora.substance.element.ElementTable;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class WaterRoleResolver {
    private WaterRoleResolver() {
    }

    public record Candidate(String key, CompositionData species) {
        public static final Codec<Candidate> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("key").forGetter(Candidate::key),
                CompositionData.CODEC.fieldOf("species").forGetter(Candidate::species)
        ).apply(instance, Candidate::new));

        public Candidate {
            if (key == null || key.isBlank()) {
                throw new IllegalArgumentException("Water role candidate key is required");
            }
            if (species == null || species.empty()) {
                throw new IllegalArgumentException("Water role candidate species is required");
            }
        }
    }

    public record Resolution(Candidate primary, List<Candidate> additional) {
        public Resolution {
            if (primary == null) {
                throw new IllegalArgumentException("Primary water role is required");
            }
            additional = List.copyOf(additional == null ? List.of() : additional);
        }
    }

    public static Resolution resolve(ElementTable table, List<Candidate> candidates,
                                     FluidRules.WaterRole rules) {
        if (table == null || table.elements().isEmpty()) {
            throw new IllegalStateException("Water role resolver requires an element table");
        }
        if (rules == null) {
            throw new IllegalArgumentException("Water role rules are required");
        }
        if (candidates == null || candidates.isEmpty()) {
            throw new IllegalStateException("Water role resolver found no candidates");
        }
        Map<String, Candidate> unique = new LinkedHashMap<>();
        for (Candidate candidate : candidates) {
            if (candidate == null) {
                throw new IllegalArgumentException("Water role candidate must not be null");
            }
            Candidate previous = unique.putIfAbsent(candidate.key(), candidate);
            if (previous != null && !previous.species().equals(candidate.species())) {
                throw new IllegalArgumentException("Ambiguous water role candidate key " + candidate.key());
            }
        }
        List<Candidate> ordered = new ArrayList<>(unique.values());
        ordered.sort(Comparator.comparing(Candidate::key)
                .thenComparing(candidate -> candidate.species().canonicalKey()));
        List<Scored> scored = new ArrayList<>(ordered.size());
        for (Candidate candidate : ordered) {
            scored.add(new Scored(candidate, score(table, candidate.species(), rules)));
        }
        scored.sort(Comparator.comparingDouble(Scored::score).reversed()
                .thenComparing(scoredCandidate -> scoredCandidate.candidate().key())
                .thenComparing(scoredCandidate -> scoredCandidate.candidate().species().canonicalKey()));
        Scored primary = scored.getFirst();
        List<Candidate> additional = new ArrayList<>();
        int limit = Math.max(0, rules.maxAdditional());
        for (int index = 1; index < scored.size() && additional.size() < limit; index++) {
            Scored candidate = scored.get(index);
            if (candidate.score() >= rules.additionalThreshold()) {
                additional.add(candidate.candidate());
            }
        }
        return new Resolution(primary.candidate(), List.copyOf(additional));
    }

    public static double score(ElementTable table, CompositionData species, FluidRules.WaterRole rules) {
        if (species == null || species.empty()) {
            return Double.NEGATIVE_INFINITY;
        }
        CompoundMetrics metrics = CompoundMetrics.of(table, species.counts());
        double atoms = 0.0;
        double affinity = 0.0;
        double energy = 0.0;
        for (ElementCount count : species.counts()) {
            if (count.elementIndex() < 0 || count.elementIndex() >= table.elements().size()) {
                throw new IllegalArgumentException("Unknown element in water role candidate");
            }
            Element element = table.at(count.elementIndex());
            affinity += element.affinity() * count.count();
            energy += element.energy() * count.count();
            atoms += count.count();
        }
        if (atoms <= 0.0) {
            return Double.NEGATIVE_INFINITY;
        }
        double scale = Math.max(1.0e-9, rules.polarityScale());
        double polarity = Math.tanh(metrics.polarity() / scale);
        double meanEnergy = energy / atoms;
        return rules.polarityWeight() * polarity
                + rules.affinityWeight() * (affinity / atoms)
                - rules.cohesionWeight() * metrics.cohesion()
                - rules.energyWeight() * meanEnergy;
    }

    private record Scored(Candidate candidate, double score) {
    }
}
