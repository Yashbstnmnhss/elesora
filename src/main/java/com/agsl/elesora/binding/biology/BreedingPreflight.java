package com.agsl.elesora.binding.biology;

import java.util.Collections;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.UUID;

public final class BreedingPreflight {
    private BreedingPreflight() {
    }

    public enum Decision { READY, REPLAY, CONFLICT }

    public record Parent(UUID id, long generation, long revision, SortedMap<String, HeredityPlan.Alleles> loci) {
        public Parent {
            if (id == null || generation < 0 || revision < 0 || loci == null) {
                throw new IllegalArgumentException("Invalid parent snapshot");
            }
            loci = Collections.unmodifiableSortedMap(new TreeMap<>(loci));
        }
    }

    public record Ticket(BreedingEventPlan.Candidate candidate, Parent first, Parent second) {
    }

    public static Optional<Ticket> prepare(BreedingEventPlan.Candidate candidate, Parent first, Parent second,
                                            int maxLoci, int maxTextBytes) {
        if (candidate == null || candidate.context() == null || first == null || second == null
                || !first.id().equals(candidate.context().firstParent())
                || !second.id().equals(candidate.context().secondParent())
                || first.id().equals(second.id()) && !first.equals(second)
                || !first.loci().equals(candidate.firstSnapshot())
                || !second.loci().equals(candidate.secondSnapshot())) {
            return Optional.empty();
        }
        var checked = BreedingEventPlan.plan(candidate.context(), first.loci(), second.loci(), maxLoci, maxTextBytes);
        if (checked.isEmpty() || !checked.get().equals(candidate)) {
            return Optional.empty();
        }
        return Optional.of(new Ticket(candidate, first, second));
    }

    public static Decision evaluate(Ticket proposed, Parent currentFirst, Parent currentSecond, Ticket receipt,
                                    int maxLoci, int maxTextBytes) {
        if (proposed == null || prepare(proposed.candidate(), proposed.first(), proposed.second(),
                maxLoci, maxTextBytes).isEmpty()) {
            return Decision.CONFLICT;
        }
        if (receipt != null) {
            return receipt.equals(proposed) ? Decision.REPLAY : Decision.CONFLICT;
        }
        return proposed.first().equals(currentFirst) && proposed.second().equals(currentSecond)
                ? Decision.READY : Decision.CONFLICT;
    }
}
