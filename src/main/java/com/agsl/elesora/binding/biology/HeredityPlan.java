package com.agsl.elesora.binding.biology;

import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;

public final class HeredityPlan {
    private HeredityPlan() {
    }

    public record Alleles(String first, String second) {
        public Alleles {
            if (first == null || first.isBlank() || second == null || second.isBlank()) {
                throw new IllegalArgumentException("Alleles must be non-empty");
            }
        }

        String at(int index) {
            return index == 0 ? first : second;
        }
    }

    public record Selection(int firstParent, int secondParent) {
        boolean valid() {
            return (firstParent == 0 || firstParent == 1) && (secondParent == 0 || secondParent == 1);
        }
    }

    public record Offspring(SortedMap<String, Alleles> loci) {
        public Offspring {
            loci = Collections.unmodifiableSortedMap(new TreeMap<>(loci));
        }
    }

    public static Optional<Offspring> recombine(Map<String, Alleles> first, Map<String, Alleles> second,
                                                 Map<String, Selection> choices) {
        if (first == null || second == null || choices == null || first.isEmpty()
                || !first.keySet().equals(second.keySet()) || !first.keySet().equals(choices.keySet())) {
            return Optional.empty();
        }
        var result = new TreeMap<String, Alleles>();
        for (var entry : first.entrySet()) {
            String locus = entry.getKey();
            Alleles left = entry.getValue();
            Alleles right = second.get(locus);
            Selection choice = choices.get(locus);
            if (locus == null || locus.isBlank() || left == null || right == null || choice == null || !choice.valid()) {
                return Optional.empty();
            }
            result.put(locus, new Alleles(left.at(choice.firstParent()), right.at(choice.secondParent())));
        }
        return Optional.of(new Offspring(result));
    }
}
