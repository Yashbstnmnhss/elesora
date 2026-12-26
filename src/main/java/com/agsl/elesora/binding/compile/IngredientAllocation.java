package com.agsl.elesora.binding.compile;

import com.agsl.elesora.substance.compound.SpeciesIdentity;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.HashSet;
import java.util.TreeMap;

public final class IngredientAllocation {
    private static final int MAX_BITS = 256;
    private static final int MAX_INTERMEDIATE_BITS = MAX_BITS * 2 + 1;
    private static final int MAX_SOURCES = 81;
    private static final int MAX_SPECIES = 128;
    private static final int MAX_OUTPUTS = 1024;
    private static final Comparator<SpeciesIdentity> IDENTITY_ORDER = Comparator.comparing(SpeciesIdentity::key);

    private IngredientAllocation() {
    }

    public record Amount(BigInteger numerator, BigInteger denominator) {
        public Amount {
            if (numerator == null || denominator == null || numerator.signum() < 0
                    || denominator.signum() <= 0 || numerator.bitLength() > MAX_INTERMEDIATE_BITS
                    || denominator.bitLength() > MAX_INTERMEDIATE_BITS) {
                throw new IllegalArgumentException("Invalid ingredient quantity");
            }
            BigInteger divisor = numerator.gcd(denominator);
            numerator = numerator.divide(divisor);
            denominator = denominator.divide(divisor);
            if (numerator.bitLength() > MAX_BITS || denominator.bitLength() > MAX_BITS) {
                throw new IllegalArgumentException("Ingredient quantity exceeds storage budget");
            }
        }

        public static Amount of(long numerator, long denominator) {
            return new Amount(BigInteger.valueOf(numerator), BigInteger.valueOf(denominator));
        }

        public boolean positive() {
            return numerator.signum() > 0;
        }

        public Amount add(Amount other) {
            return new Amount(numerator.multiply(other.denominator).add(other.numerator.multiply(denominator)),
                    denominator.multiply(other.denominator));
        }

        public Amount subtract(Amount other) {
            return new Amount(numerator.multiply(other.denominator).subtract(other.numerator.multiply(denominator)),
                    denominator.multiply(other.denominator));
        }

        public Amount divide(int count) {
            if (count <= 0) {
                throw new IllegalArgumentException("Invalid output count");
            }
            return new Amount(numerator, denominator.multiply(BigInteger.valueOf(count)));
        }

        public Amount multiply(int count) {
            if (count < 0) {
                throw new IllegalArgumentException("Invalid quantity multiplier");
            }
            return new Amount(numerator.multiply(BigInteger.valueOf(count)), denominator);
        }

        public Amount multiply(Amount other) {
            if (other == null) {
                throw new IllegalArgumentException("Missing quantity multiplier");
            }
            return new Amount(numerator.multiply(other.numerator), denominator.multiply(other.denominator));
        }

        public Amount divide(Amount other) {
            if (other == null || !other.positive()) {
                throw new IllegalArgumentException("Invalid quantity divisor");
            }
            return new Amount(numerator.multiply(other.denominator), denominator.multiply(other.numerator));
        }
    }

    public record Source(int slot, boolean complete, Map<SpeciesIdentity, Amount> owned,
                         Map<SpeciesIdentity, Amount> returned, Amount consumedPool) {
        public Source(int slot, boolean complete, Map<SpeciesIdentity, Amount> owned, Map<SpeciesIdentity, Amount> returned) {
            this(slot, complete, owned, returned, Amount.of(0, 1));
        }
        public Source {
            owned = Map.copyOf(owned);
            returned = Map.copyOf(returned);
        }
    }

    public record Portion(int slot, Map<SpeciesIdentity, Amount> consumed,
                          Map<SpeciesIdentity, Amount> perOutput, Amount consumedPool) {
        public Portion(int slot, Map<SpeciesIdentity, Amount> consumed, Map<SpeciesIdentity, Amount> perOutput) {
            this(slot, consumed, perOutput, Amount.of(0, 1));
        }
        public Portion {
            consumed = immutable(consumed);
            perOutput = immutable(perOutput);
        }
    }

    public record Plan(int outputCount, List<Portion> portions, Map<SpeciesIdentity, Amount> perOutput) {
        public Plan {
            portions = List.copyOf(portions);
            perOutput = immutable(perOutput);
        }
    }

    public static Optional<Plan> plan(List<Source> sources, int outputCount) {
        if (sources == null || sources.isEmpty() || sources.size() > MAX_SOURCES
                || outputCount <= 0 || outputCount > MAX_OUTPUTS) {
            return Optional.empty();
        }
        try {
            List<Source> orderedSources = new ArrayList<>(sources);
            if (orderedSources.stream().anyMatch(source -> source == null || !source.complete()
                    || source.slot() < 0 || source.consumedPool() == null || !valid(source.owned()) || !valid(source.returned()))) {
                return Optional.empty();
            }
            orderedSources.sort(Comparator.comparingInt(Source::slot));
            Set<Integer> seen = new HashSet<>();
            List<Portion> portions = new ArrayList<>();
            Map<SpeciesIdentity, Amount> totals = ordered();
            for (Source source : orderedSources) {
                if (!seen.add(source.slot()) || source.owned().isEmpty() && !source.consumedPool().positive()) {
                    return Optional.empty();
                }
                Map<SpeciesIdentity, Amount> consumed = ordered();
                Map<SpeciesIdentity, Amount> perOutput = ordered();
                for (var remainder : source.returned().entrySet()) {
                    if (!source.owned().containsKey(remainder.getKey())) {
                        return Optional.empty();
                    }
                }
                Map<SpeciesIdentity, Amount> orderedOwned = ordered();
                orderedOwned.putAll(source.owned());
                for (var item : orderedOwned.entrySet()) {
                    Amount value = item.getValue();
                    Amount returned = source.returned().get(item.getKey());
                    Amount used = returned == null ? value : value.subtract(returned);
                    if (!used.positive()) {
                        continue;
                    }
                    Amount portion = used.divide(outputCount);
                    consumed.put(item.getKey(), used);
                    perOutput.put(item.getKey(), portion);
                    totals.merge(item.getKey(), portion, Amount::add);
                    if (totals.size() > MAX_SPECIES) {
                        return Optional.empty();
                    }
                }
                portions.add(new Portion(source.slot(), consumed, perOutput, source.consumedPool()));
            }
            return totals.isEmpty() && portions.stream().noneMatch(portion -> portion.consumedPool().positive()) ? Optional.empty()
                    : Optional.of(new Plan(outputCount, portions, totals));
        } catch (ArithmeticException | IllegalArgumentException error) {
            return Optional.empty();
        }
    }

    private static boolean valid(Map<SpeciesIdentity, Amount> values) {
        return values.size() <= MAX_SPECIES && values.entrySet().stream().allMatch(entry ->
                entry.getKey() != null && !entry.getKey().counts().isEmpty()
                        && entry.getKey().counts().stream().allMatch(atom -> atom.elementIndex() >= 0
                        && atom.variantId() >= 0 && atom.count() > 0)
                        && entry.getValue() != null && entry.getValue().positive());
    }

    private static Map<SpeciesIdentity, Amount> ordered() {
        return new TreeMap<>(IDENTITY_ORDER);
    }

    private static Map<SpeciesIdentity, Amount> immutable(Map<SpeciesIdentity, Amount> values) {
        Map<SpeciesIdentity, Amount> sorted = ordered();
        sorted.putAll(values);
        return Collections.unmodifiableMap(new LinkedHashMap<>(sorted));
    }
}
